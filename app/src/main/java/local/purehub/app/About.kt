package local.purehub.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.ClipData
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap

const val REPOSITORY = "https://github.com/GaRaiTV/PureHUB"
const val CONTACT = "tr.ardaturan@gmail.com"

fun feedbackIntent() = Intent(Intent.ACTION_SENDTO,
    ("mailto:$CONTACT?subject=" + Uri.encode("PureHUB " + BuildConfig.VERSION_NAME)).toUri())

@Composable
private fun AboutLink(mark: Mark, label: String, address: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button, onClick=onClick).padding(16.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Glyph(mark, 23.dp, accent)
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Text(label, fontSize=17.sp, fontWeight=FontWeight.Medium)
            Text(address, color=secondary, fontSize=14.sp, lineHeight=19.sp)
        }
        Glyph(Mark.Right, 17.dp, secondary)
    }
}

@Composable
fun About() {
    val ctx = LocalContext.current
    var blocked by remember { mutableStateOf<String?>(null) }
    val icon = remember(ctx) { checkNotNull(ctx.getDrawable(R.mipmap.purehub)).toBitmap(320,320).asImageBitmap() }
    fun open(intent: Intent, fallback: String): Boolean {
        try { ctx.startActivity(intent); return true }
        catch (_: ActivityNotFoundException) { blocked = fallback }
        catch (_: SecurityException) { blocked = fallback }
        return false
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=DockSpace)) {
        Heading(loc("О приложении","About","Uygulama hakkında"))
        Column(Modifier.fillMaxWidth().padding(vertical=20.dp), horizontalAlignment=Alignment.CenterHorizontally) {
            Image(icon, null, Modifier.size(98.dp).clip(RoundedCornerShape(23.dp)))
            Spacer(Modifier.height(12.dp))
            Text("PureHUB", fontWeight=FontWeight.Bold, fontSize=25.sp)
            Text(loc("Версия ${BuildConfig.VERSION_NAME}","Version ${BuildConfig.VERSION_NAME}","Sürüm ${BuildConfig.VERSION_NAME}"), color=secondary, fontSize=16.sp)
            Text(loc("Сборка ","Build ","Derleme ")+BuildConfig.VERSION_CODE, color=secondary, fontSize=14.sp)
        }
        Panel {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Calendar, 23.dp, accent)
                Text(loc("Дата сборки","Build date","Derleme tarihi"), Modifier.weight(1f).padding(horizontal=12.dp), fontSize=17.sp)
                Text(BuildConfig.BUILD_DAY, color=secondary, fontSize=16.sp)
            }
            Rule()
            AboutLink(Mark.Code,loc("Исходный код на GitHub","Source on GitHub","GitHub kaynak kodu"),REPOSITORY.removePrefix("https://")) {
                open(Intent(Intent.ACTION_VIEW,REPOSITORY.toUri()),REPOSITORY)
            }
            Rule()
            AboutLink(Mark.Mail,loc("Обратная связь","Feedback","Geri bildirim"),CONTACT) {
                if (!open(feedbackIntent().setPackage("com.google.android.gm"),CONTACT)) {
                    blocked = null
                    open(feedbackIntent(), CONTACT)
                }
            }
        }
    }
    blocked?.let { address ->
        AlertDialog(onDismissRequest={ blocked=null }, title={ Text(loc("Не удалось открыть ссылку","Could not open link","Bağlantı açılamadı")) },
            text={ androidx.compose.foundation.text.selection.SelectionContainer { Text(address) } },
            confirmButton={ TextButton(onClick={ blocked=null }) { Text(loc("Закрыть","Close","Kapat")) } })
    }
}

const val TIP_NETWORK = "BNB Smart Chain"
const val TIP_ADDRESS = "0x8af434C1d2483b71D53b63a5190B350fc3690F85"

@Composable
fun SupportOption() {
    val context=LocalContext.current
    var show by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var showEmail by remember { mutableStateOf(false) }
    Option(Mark.Tea,loc("Поддержать автора","Support the creator","Geliştiriciyi destekle"),loc("На чай","Buy me a tea","Çay ısmarla"),action={copied=false; showEmail=false; show=true})
    if(show) AlertDialog(onDismissRequest={show=false},title={Text(loc("На чай","Buy me a tea","Çay ısmarla"))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(loc("Спасибо за поддержку PureHUB! Это добровольный перевод. Все функции доступны бесплатно.","Thanks for supporting PureHUB! Tips are optional. All features are free.","PureHUB desteğin için teşekkürler! Katkı tamamen isteğe bağlıdır. Tüm özellikler ücretsizdir."))
                Spacer(Modifier.height(12.dp))
                Text(loc("Сеть","Network","Ağ"),fontSize=14.sp,color=secondary)
                Text(TIP_NETWORK,fontWeight=FontWeight.Bold,fontSize=18.sp)
                Spacer(Modifier.height(12.dp))
                Text(loc("Адрес кошелька","Wallet address","Cüzdan adresi"),fontSize=14.sp,color=secondary)
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(TIP_ADDRESS,Modifier.padding(vertical=9.dp),fontFamily=androidx.compose.ui.text.font.FontFamily.Monospace,fontSize=15.sp)
                }
                Text(loc("Перед переводом уточни у автора, какую монету он принимает.","Check which asset the creator accepts before sending.","Göndermeden önce geliştiriciye hangi kripto parayı kabul ettiğini sor."),color=secondary)
                if(showEmail) androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(CONTACT,Modifier.padding(vertical=8.dp),color=accent)
                } else TextButton(onClick={
                    try { context.startActivity(feedbackIntent()) }
                    catch (_:ActivityNotFoundException) { showEmail=true }
                    catch (_:SecurityException) { showEmail=true }
                }) { Text(loc("Написать автору","Email the creator","Geliştiriciye yaz")) }
            }
        },confirmButton={TextButton(onClick={
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("PureHUB",TIP_ADDRESS))
            copied=true
        }) { Text(if(copied) loc("Скопировано","Copied","Kopyalandı") else loc("Копировать адрес","Copy address","Adresi kopyala")) }},
        dismissButton={TextButton(onClick={show=false}) { Text(loc("Закрыть","Close","Kapat")) }})
}
