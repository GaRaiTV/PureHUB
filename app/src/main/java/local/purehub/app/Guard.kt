@file:Suppress("DEPRECATION")
package local.purehub.app
import androidx.core.content.edit

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.hardware.fingerprint.FingerprintManager
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*

val Context.devicePrefs get()=getSharedPreferences("purehub-device",Context.MODE_PRIVATE)

// A successful check lives only in this process. Neither saved instance state nor
// a backup can restore it. A lock also invalidates callbacks from an older check.
internal class UnlockSession {
    var unlocked by mutableStateOf(false)
        private set
    var epoch=0L
        private set

    fun revoke() {
        epoch++
        unlocked=false
    }
    fun grant(request:Long):Boolean {
        if(request!=epoch) return false
        unlocked=true
        return true
    }
    fun observe(context:Context) {
        val manager=context.getSystemService(KeyguardManager::class.java)
        val receiver=object:BroadcastReceiver() {
            override fun onReceive(context:Context,intent:Intent) {
                // Turning the screen off may precede a delayed device lock. USER_PRESENT
                // catches a lock dismissed before the activity next resumes.
                if(manager.isDeviceLocked || intent.action==Intent.ACTION_USER_PRESENT) revoke()
            }
        }
        ContextCompat.registerReceiver(context,receiver,IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        },ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}

class AppGuard(private val host:MainActivity) {
    private val keyguard get()=host.getSystemService(KeyguardManager::class.java)
    private val session get()=(host.application as HubApp).session
    var enabled by mutableStateOf(false)
        private set
    val locked get()=enabled && !session.unlocked
    var message by mutableStateOf("")
        private set
    private var intentMode:Boolean?=null
    private var requestEpoch:Long?=null
    private var signal:CancellationSignal?=null
    private val verify=host.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val pending=requestEpoch
        requestEpoch=null
        if(result.resultCode==android.app.Activity.RESULT_OK && pending!=null) verified(intentMode,pending)
        else message=loc("Проверка отменена.","Authentication cancelled.","Doğrulama iptal edildi.")
        intentMode=null
    }
    private fun secure() {
        if(enabled) host.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else host.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if(Build.VERSION.SDK_INT>=33) host.setRecentsScreenshotEnabled(!enabled)
    }
    fun start() {
        enabled=host.devicePrefs.getBoolean("lock",false)
        if(keyguard.isDeviceLocked) session.revoke()
        secure()
    }
    fun background() {
        val old=signal
        signal=null
        old?.cancel()
        if(keyguard.isDeviceLocked) session.revoke()
    }
    private fun verified(change:Boolean?,epoch:Long) {
        if(keyguard.isDeviceLocked) { session.revoke(); return }
        if(!session.grant(epoch)) return
        if(change!=null) {
            host.devicePrefs.edit { putBoolean("lock",change) }
            enabled=change
            if(!change) session.revoke()
            secure()
        }
        message=""
    }
    private fun credential(change:Boolean?) {
        val old=signal
        signal=null
        old?.cancel()
        val intent=keyguard.createConfirmDeviceCredentialIntent("PureHUB",loc("Подтверди вход","Confirm your identity","Kimliğini doğrula"))
        if(intent==null) { message=loc("Настрой блокировку экрана в Android.","Set up a screen lock in Android.","Android’de ekran kilidi ayarla."); return }
        intentMode=change
        requestEpoch=session.epoch
        runCatching { verify.launch(intent) }.onFailure {
            requestEpoch=null
            message=loc("Проверка недоступна.","Authentication unavailable.","Doğrulama kullanılamıyor.")
        }
    }
    fun request(change:Boolean?=null,code:Boolean=false) {
        message=""
        if(!keyguard.isDeviceSecure) { message=loc("Настрой блокировку экрана в Android.","Set up a screen lock in Android.","Android’de ekran kilidi ayarla.");return }
        if(code) { credential(change);return }
        val epoch=session.epoch
        val old=signal
        signal=null
        old?.cancel()
        val token=CancellationSignal()
        signal=token
        try {
            if(Build.VERSION.SDK_INT>=28) {
                val builder=BiometricPrompt.Builder(host).setTitle("PureHUB").setSubtitle(loc("Подтверди вход","Confirm your identity","Kimliğini doğrula"))
                when {
                    Build.VERSION.SDK_INT>=30 -> builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    Build.VERSION.SDK_INT>=29 -> builder.setDeviceCredentialAllowed(true)
                    else -> builder.setNegativeButton(loc("Код устройства","Device passcode","Cihaz şifresi"),host.mainExecutor) { _,_ -> if(signal==token) credential(change) }
                }
                builder.build().authenticate(token,host.mainExecutor,object:BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {
                        if(signal==token) { signal=null;verified(change,epoch) }
                    }
                    override fun onAuthenticationError(errorCode:Int,errString:CharSequence) {
                        if(signal!=token) return
                        if(errorCode==BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                            errorCode==BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT) credential(change)
                        else message=errString.toString()
                    }
                })
            } else {
                val reader=host.getSystemService(FingerprintManager::class.java)
                if(reader==null || !reader.isHardwareDetected || !reader.hasEnrolledFingerprints()) { credential(change);return }
                message=loc("Приложи палец к сканеру.","Touch the fingerprint sensor.","Parmağını sensöre dokundur.")
                reader.authenticate(null,token,0,object:FingerprintManager.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result:FingerprintManager.AuthenticationResult) {
                        if(signal==token) {signal=null;verified(change,epoch)}
                    }
                    override fun onAuthenticationError(code:Int,text:CharSequence) {
                        if(signal==token) message=text.toString()
                    }
                    override fun onAuthenticationFailed() { if(signal==token) message=loc("Попробуй ещё раз.","Try again.","Tekrar dene.") }
                },null)
            }
        } catch(_:RuntimeException) { credential(change) }
    }
}

@Composable
fun ProtectionOption() {
    val host=androidx.activity.compose.LocalActivity.current as MainActivity
    val guard=host.guard
    Option(Mark.Lock,loc("Защита входа","App lock","Uygulama kilidi"),checked=guard.enabled,toggle={guard.request(it)})
    if(guard.message.isNotBlank()) {
        Text(guard.message,Modifier.padding(12.dp),color=secondary)
        TextButton(onClick={guard.request(!guard.enabled,true)}) { Text(loc("Код устройства","Device passcode","Cihaz şifresi")) }
    }
    Text(loc("После входа PureHUB открыт до блокировки телефона или завершения процесса. Виджеты, уведомления и копии остаются видимыми.",
        "PureHUB stays open until the phone locks or the app process ends. Widgets, notifications and backups remain visible.",
        "Telefon kilitlenene veya uygulama işlemi sonlanana kadar PureHUB açık kalır. Widget’lar, bildirimler ve yedekler görünür kalır."),
        Modifier.padding(start=14.dp,end=14.dp,bottom=14.dp),fontSize=14.sp,color=secondary)
}

@Composable
fun Unlock(guard:AppGuard) {
    val context=LocalContext.current
    Column(Modifier.fillMaxSize().padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.Center) {
        Glyph(Mark.Lock,62.dp,accent)
        Heading("PureHUB")
        if(guard.message.isNotBlank()) Text(guard.message,color=secondary)
        Primary(loc("Разблокировать","Unlock","Kilidi aç")) { guard.request() }
        TextButton(onClick={guard.request(code=true)}) { Text(loc("Код устройства","Device passcode","Cihaz şifresi")) }
        if(!context.getSystemService(KeyguardManager::class.java).isDeviceSecure)
            TextButton(onClick={context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))}) { Text(loc("Настройки Android","Android settings","Android ayarları")) }
    }
}
