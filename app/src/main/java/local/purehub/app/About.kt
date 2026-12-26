package local.purehub.app

import android.content.ActivityNotFoundException
import android.content.Intent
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
        Heading("О приложении")
        Column(Modifier.fillMaxWidth().padding(vertical=20.dp), horizontalAlignment=Alignment.CenterHorizontally) {
            Image(icon, null, Modifier.size(98.dp).clip(RoundedCornerShape(23.dp)))
            Spacer(Modifier.height(12.dp))
            Text("PureHUB", fontWeight=FontWeight.Bold, fontSize=25.sp)
            Text("Версия ${BuildConfig.VERSION_NAME}", color=secondary, fontSize=16.sp)
            Text("Сборка "+BuildConfig.VERSION_CODE, color=secondary, fontSize=14.sp)
        }
        Panel {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Calendar, 23.dp, accent)
                Text("Дата сборки", Modifier.weight(1f).padding(horizontal=12.dp), fontSize=17.sp)
                Text(BuildConfig.BUILD_DAY, color=secondary, fontSize=16.sp)
            }
            Rule()
            AboutLink(Mark.Code,"Исходный код на GitHub",REPOSITORY.removePrefix("https://")) {
                open(Intent(Intent.ACTION_VIEW,REPOSITORY.toUri()),REPOSITORY)
            }
            Rule()
            AboutLink(Mark.Mail,"Обратная связь",CONTACT) {
                if (!open(feedbackIntent().setPackage("com.google.android.gm"),CONTACT)) {
                    blocked = null
                    open(feedbackIntent(), CONTACT)
                }
            }
        }
    }
    blocked?.let { address ->
        AlertDialog(onDismissRequest={ blocked=null }, title={ Text("Не удалось открыть ссылку") },
            text={ androidx.compose.foundation.text.selection.SelectionContainer { Text(address) } },
            confirmButton={ TextButton(onClick={ blocked=null }) { Text("Закрыть") } })
    }
}
