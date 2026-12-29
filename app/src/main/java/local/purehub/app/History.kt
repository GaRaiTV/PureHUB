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
fun History(p: Prefs, save: Save, close: () -> Unit, settings: () -> Unit, open: (String,Boolean)->Unit) {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(p.unread) { if (p.unread) save { it.copy(unread=false) } }
    val fmt=remember { DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm",appLocale) }
    Column(Modifier.fillMaxSize()) {
        TopBar(back=close)
        Heading(loc("История уведомлений","Notification history","Bildirim geçmişi"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick=settings) { Text(loc("Настроить уведомления","Notification settings","Bildirim ayarları")) }
            if (p.history.isNotEmpty()) TextButton(onClick={confirm=true}) { Text(loc("Очистить","Clear","Temizle")) }
        }
        if (p.history.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top=56.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Glyph(Mark.Bell,52.dp,secondary)
                Spacer(Modifier.height(16.dp))
                Text(loc("Здесь пока пусто","Nothing here yet","Henüz kayıt yok"),fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                Text(loc("Сюда попадут новые сводки, напоминания, награды и сообщения таймера PureHUB.","New summaries, reminders, awards and timer messages will appear here.","Yeni özetler, hatırlatmalar, ödüller ve zamanlayıcı mesajları burada görünür."),
                    color=secondary,modifier=Modifier.padding(16.dp),
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),
            contentPadding=PaddingValues(top=10.dp,bottom=LocalDockOverlay.current+10.dp)) {
            items(p.history) { n ->
                val id=n.id?.takeIf { target -> if(target==TIMER_ID) p.countdown!=null else p.active.any { it.id==target } }
                Panel(onClick=if(id!=null) ({open(id,!n.reminder)}) else null) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Glyph(if(n.reminder) Mark.Bell else when(n.id){null -> Mark.Sun; TIMER_ID -> Mark.Timer; else -> Mark.Cup},23.dp,accent)
                            Spacer(Modifier.width(10.dp))
                            Text(n.title,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                            if(id!=null) Glyph(Mark.Right,16.dp,secondary)
                        }
                        val body=n.body.removePrefix(loc("Новая награда! ","New award! ","Yeni ödül! "))
                        Column(Modifier.padding(vertical=7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            val lines=if(n.id==null) body.lines() else listOf(body)
                            lines.forEach { line ->
                                val habit=p.habits.firstOrNull {
                                    if(n.id==null) line.startsWith(it.label+" — ") else it.id==n.id
                                }
                                if(habit==null) Text(line)
                                else Row(verticalAlignment=Alignment.CenterVertically) {
                                    HabitSymbol(habit,19.dp)
                                    Text(line)
                                }
                            }
                        }
                        Text(Instant.ofEpochSecond(n.time).atZone(ZoneId.systemDefault()).format(fmt),
                            color=secondary,fontSize=13.sp)
                    }
                }
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false}, title={Text(loc("Очистить историю?","Clear history?","Geçmiş temizlensin mi?"))},
        text={Text(loc("Счётчики и награды сохранятся.","Counters and awards will be kept.","Sayaçlar ve ödüller korunacak."))},
        confirmButton={TextButton(onClick={ save { it.copy(history=emptyList(),unread=false) };confirm=false }) { Text(loc("Очистить","Clear","Temizle")) }},
        dismissButton={TextButton(onClick={confirm=false}) { Text(loc("Отмена","Cancel","İptal")) }})
}
