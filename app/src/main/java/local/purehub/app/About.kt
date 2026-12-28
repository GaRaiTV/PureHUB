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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.Crossfade
import kotlinx.coroutines.delay
import androidx.core.graphics.drawable.toBitmap

const val REPOSITORY = "https://github.com/GaRaiTV/PureHUB"
const val CONTACT = "purehub.app@gmail.com"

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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=LocalDockOverlay.current+12.dp)) {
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

private val tipWarning:String get()=loc(
    "Используй только сеть BNB Smart Chain (BEP-20). Проверь сеть и адрес в кошельке перед отправкой.",
    "Use BNB Smart Chain (BEP-20) only. Check the network and address in your wallet before sending.",
    "Yalnızca BNB Smart Chain (BEP-20) ağını kullan. Göndermeden önce cüzdanda ağı ve adresi kontrol et.")

fun tipIntent()=Intent(Intent.ACTION_SEND).apply {
    type="text/plain"
    putExtra(Intent.EXTRA_TEXT,"PureHUB · $TIP_NETWORK (BEP-20)\n$TIP_ADDRESS\n\n$tipWarning")
}

@Composable
fun SupportScreen(close:()->Unit) {
    val context=LocalContext.current
    val tap=pulse()
    var copied by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    val share=loc("Поделиться реквизитами","Share details","Bilgileri paylaş")
    LaunchedEffect(copied) { if(copied) { delay(2200);copied=false } }
    TopBar(back=close)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=LocalDockOverlay.current+14.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth()) {
            Heading(loc("На чай","Buy me a tea","Çay ısmarla"))
            Text(loc("Спасибо, что помогаешь развивать PureHUB. Поддержка добровольная. Все функции бесплатны.",
                "Thanks for helping PureHUB grow. Tips are optional. All features are free.",
                "PureHUB’ı geliştirmeye yardımcı olduğun için teşekkürler. Destek isteğe bağlıdır. Tüm özellikler ücretsizdir."),
                Modifier.padding(start=6.dp,end=6.dp,bottom=16.dp),color=secondary,fontSize=16.sp,lineHeight=22.sp)
        }
        Panel {
            Column(Modifier.fillMaxWidth().padding(15.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Glyph(Mark.Tea,24.dp,accent)
                    Spacer(Modifier.width(9.dp))
                    Text(TIP_NETWORK,fontWeight=FontWeight.SemiBold,fontSize=19.sp)
                }
                Spacer(Modifier.height(12.dp))
                // The embedded, offline QR holds exactly TIP_ADDRESS, with a four-module quiet zone.
                Image(ImageBitmap.imageResource(R.drawable.tip_bsc),
                    loc("QR-код адреса кошелька","Wallet address QR code","Cüzdan adresi QR kodu"),
                    Modifier.size(196.dp).clip(RoundedCornerShape(13.dp)).background(Color.White),
                    filterQuality=FilterQuality.None)
                Text(loc("Адрес кошелька","Wallet address","Cüzdan adresi"),
                    Modifier.padding(top=12.dp),color=secondary,fontSize=14.sp)
                Text(TIP_ADDRESS,Modifier.widthIn(max=242.dp).padding(top=4.dp,bottom=12.dp),
                    textAlign=TextAlign.Center,fontFamily=FontFamily.Monospace,fontSize=15.sp,lineHeight=21.sp)
                Button(onClick={
                    tap()
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("PureHUB",TIP_ADDRESS))
                    copied=true
                },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Crossfade(copied,label="Copy confirmation") { done ->
                        Text(if(done) loc("Скопировано","Copied","Kopyalandı") else loc("Копировать адрес","Copy address","Adresi kopyala"),
                            fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    }
                }
                TextButton(onClick={
                    tap()
                    try { context.startActivity(Intent.createChooser(tipIntent(),share)) }
                    catch (_:ActivityNotFoundException) { unavailable=true }
                    catch (_:SecurityException) { unavailable=true }
                },modifier=Modifier.fillMaxWidth()) {
                    Glyph(Mark.Share,19.dp,accent)
                    Spacer(Modifier.width(8.dp))
                    Text(share,fontSize=16.sp,textAlign=TextAlign.Center)
                }
                if(unavailable) Text(loc("Нет приложения для отправки. Скопируй адрес.",
                    "No sharing app available. Copy the address instead.",
                    "Paylaşım uygulaması bulunamadı. Adresi kopyala."),color=secondary)
            }
        }
        Text(tipWarning,Modifier.padding(horizontal=6.dp,vertical=14.dp),fontSize=15.sp,lineHeight=21.sp,color=secondary)
        TextButton(onClick=close) { Text(loc("Закрыть","Close","Kapat")) }
    }
}
