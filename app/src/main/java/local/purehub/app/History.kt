package local.purehub.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
fun History(p: Prefs, save: Save, close: () -> Unit, settings: () -> Unit, open: (String)->Unit) {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(p.unread) { if (p.unread) save { it.copy(unread=false) } }
    val fmt=remember { DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm",ru) }
    Column(Modifier.fillMaxSize()) {
        TopBar(back=close)
        Heading("История уведомлений")
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick=settings) { Text("Настроить уведомления") }
            if (p.history.isNotEmpty()) TextButton(onClick={confirm=true}) { Text("Очистить") }
        }
        if (p.history.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top=56.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Glyph(Mark.Bell,52.dp,secondary)
                Spacer(Modifier.height(16.dp))
                Text("Здесь пока пусто",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                Text("Сюда попадут новые сводки, награды и сообщения таймера PureHUB.",
                    color=secondary,modifier=Modifier.padding(16.dp),
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
            contentPadding=PaddingValues(vertical=10.dp)) {
            items(p.history) { n ->
                val id=n.id?.takeIf { target -> if(target==TIMER_ID) p.countdown!=null else p.active.any { it.id==target } }
                Panel(onClick=if(id!=null) ({open(id)}) else null) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Glyph(when(n.id){null -> Mark.Sun; TIMER_ID -> Mark.Timer; else -> Mark.Cup},23.dp,accent)
                            Spacer(Modifier.width(10.dp))
                            Text(n.title,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                            if(id!=null) Glyph(Mark.Right,16.dp,secondary)
                        }
                        Text(n.body.removePrefix("Новая награда! "),modifier=Modifier.padding(vertical=7.dp))
                        Text(Instant.ofEpochSecond(n.time).atZone(ZoneId.systemDefault()).format(fmt),
                            color=secondary,fontSize=13.sp)
                    }
                }
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false}, title={Text("Очистить историю?")},
        text={Text("Счётчики и награды сохранятся.")},
        confirmButton={TextButton(onClick={ save { it.copy(history=emptyList(),unread=false) };confirm=false }) { Text("Очистить") }},
        dismissButton={TextButton(onClick={confirm=false}) { Text("Отмена") }})
}
