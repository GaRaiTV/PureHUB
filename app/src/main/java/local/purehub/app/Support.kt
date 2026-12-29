package local.purehub.app

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.Clock
import java.time.Instant
import java.util.Collections

internal val achievementsLabel get()=loc("Мои достижения","My achievements","Başarılarım")
private val reasonsLabel get()=loc("Мои причины","My reasons","Nedenlerim")
private val letterLabel get()=loc("Письмо себе","Letter to myself","Kendime mektup")
private val motivationLabel get()=loc("Мотивация","Motivation","Motivasyon")
private val progressLabel get()=loc("Мой прогресс","My progress","İlerlemem")
private val cancelLabel get()=loc("Отмена","Cancel","İptal")

internal fun Habit.quoteIndex(now:Instant)=Math.floorMod(at(now.epochSecond).toLocalDate().toEpochDay(),notes().size.toLong()).toInt()

@Composable
fun SupportHub(p:Prefs,scroll:ScrollState,select:(String)->Unit,open:(Extra,String)->Unit,
               current:Practice?,run:(Practice)->Unit) {
    val h=p.active.firstOrNull { it.id==p.selected } ?: p.active.firstOrNull()
    var duration by rememberSaveable { mutableIntStateOf(0) }
    var replace by rememberSaveable { mutableIntStateOf(-1) }
    fun launch(minutes:Int) {
        run(Practice(h?.id,minutes==0,if(minutes==0) PAUSE_MS else minutes*60000L,SystemClock.elapsedRealtime()))
    }
    fun start(minutes:Int) { if(current==null) launch(minutes) else replace=minutes }
    Column(Modifier.fillMaxSize().verticalScroll(tabScroll(scroll)).padding(bottom=DockSpace)) {
        Heading(loc("Помощь сейчас","Help right now","Şimdi destek"))
        if(h!=null) {
            HabitChooser(p.active,h,select)
            Spacer(Modifier.height(12.dp))
        }
        if(current!=null) {
            Panel {
                Option(Mark.Timer,loc("К практике","Back to practice","Egzersize dön"),
                    p.active.find { it.id==current.habitId }?.label,iconTint=accent,action={run(current)})
            }
            Spacer(Modifier.height(10.dp))
        }
        Panel {
            Option(Mark.Lotus,breatheLabel,iconTint=accent,action={start(0)})
            Rule()
            Option(Mark.Watch,waitLabel,iconTint=accent,action={duration=5})
            if(h!=null) {
                Rule()
                Option(Mark.Sun,motivationLabel,iconTint=accent,action={open(Extra.Motivation,h.id)})
                Rule()
                Option(Mark.Book,loc("Дневник","Journal","Günlük"),iconTint=accent,action={open(Extra.Note,h.id)})
            }
        }
        if(h!=null) {
            Section(loc("Личная опора","Personal support","Kişisel destek"))
            Panel {
                Option(Mark.Heart,reasonsLabel,action={open(Extra.Reasons,h.id)})
                Rule()
                Option(Mark.Mail,letterLabel,action={open(Extra.Letter,h.id)})
            }
            Spacer(Modifier.height(12.dp))
            Panel {
                Option(Mark.Chart,progressLabel,action={open(Extra.Progress,h.id)})
                Rule()
                Option(Mark.Cup,achievementsLabel,action={open(Extra.Achievements,h.id)})
            }
        }
        Spacer(Modifier.height(12.dp))
        Panel {
            Option(Mark.Timer,loc("Обратный отсчёт","Countdown","Geri sayım"),p.countdown?.title,action={open(Extra.Event,TIMER_ID)})
        }
    }
    if(duration!=0) AlertDialog(onDismissRequest={duration=0},title={Text(waitLabel)},
        text={Column {
            Text(loc("Выбери время в минутах","Choose the time in minutes","Dakika seç"),color=secondary)
            Segments(listOf(3,5,10,15),duration,{it.toString()}) { duration=it }
        }},
        confirmButton={TextButton(onClick={val n=duration;duration=0;start(n)}) {
            Text(loc("Начать · $duration мин","Start · $duration min","Başlat · $duration dk"))
        }},dismissButton={TextButton(onClick={duration=0}) {Text(cancelLabel)}})
    if(replace>=0) AlertDialog(onDismissRequest={replace=-1},
        title={Text(loc("Завершить прошлую практику?","End the previous practice?","Önceki egzersiz bitsin mi?"))},
        confirmButton={TextButton(onClick={launch(replace);replace=-1}) { Text(loc("Начать новую","Start new","Yeni başlat")) }},
        dismissButton={TextButton(onClick={replace=-1}) { Text(cancelLabel) }})
}

@Composable
fun SupportDetails(h:Habit,motivation:Boolean,clock:Clock,back:()->Unit,statistics:()->Unit) {
    TopBar(back=back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=DockSpace)) {
        Heading(if(motivation) motivationLabel else progressLabel)
        HabitTitle(h,color=secondary)
        Spacer(Modifier.height(18.dp))
        if(motivation) {
            val phrases=remember(h.id,language) { h.notes() }
            var index by rememberSaveable(h.id) { mutableIntStateOf(h.quoteIndex(clock.instant())) }
            Panel {
                Column(Modifier.padding(22.dp),verticalArrangement=Arrangement.spacedBy(22.dp)) {
                    Glyph(Mark.Sun,36.dp,h.tint)
                    Text(phrases[index%phrases.size],fontSize=24.sp,lineHeight=32.sp,fontWeight=FontWeight.Medium)
                }
            }
            Primary(loc("Следующая","Next","Sonraki")) { index=(index+1)%phrases.size }
        } else {
            val now=summaryTime(clock,listOf(h),awards=true)
            val progress=h.progress(now)
            val target=h.journal.target?.toLong()?.takeIf { it>h.fullDays(now) && it<=progress.total }
            StreakCard(h.streaks(now))
            Spacer(Modifier.height(14.dp))
            Panel {
                Option(if(target==null) Mark.Cup else Mark.Target,
                    target?.let { daysText(it) } ?: h.target(progress.next),
                    remaining(target?.minus(h.fullDays(now)) ?: progress.left),iconTint=h.tint)
                Rule()
                Option(Mark.Chart,loc("Открыть статистику","View statistics","İstatistikleri aç"),action=statistics)
            }
        }
    }
}

@Composable
fun PersonalPage(h:Habit,letter:Boolean,save:Save,back:()->Unit) {
    val original=h.support
    var edit by rememberSaveable(h.id,letter) { mutableStateOf(!letter || original.letter.isEmpty()) }
    var message by rememberSaveable(h.id) { mutableStateOf(original.letter) }
    var rows by rememberSaveable(h.id) { mutableStateOf<List<String>>(ArrayList(original.reasons)) }
    var delete by rememberSaveable { mutableIntStateOf(-1) }
    val clean=rows.map(String::trim).filter(String::isNotEmpty)
    val changed=if(letter) message.trim()!=original.letter else clean!=original.reasons
    val title=if(letter) letterLabel else reasonsLabel
    val remove=loc("Удалить","Delete","Sil")
    fun commit() {
        save { p -> p.editHabit(h.id) { item ->
            item.copy(support=if(letter) item.support.copy(letter=message.trim()) else item.support.copy(reasons=clean))
        } }
        back()
    }
    val up=guardedBack(changed,back)
    if(delete>=0) AlertDialog(onDismissRequest={delete=-1},
        title={Text(if(letter) loc("Удалить письмо?","Delete this letter?","Mektup silinsin mi?")
                  else loc("Удалить причину?","Delete this reason?","Neden silinsin mi?"))},
        confirmButton={TextButton(onClick={
            if(letter) { message="";commit() }
            else rows=ArrayList(rows).apply { removeAt(delete) }
            delete=-1
        }) {Text(remove)}},dismissButton={TextButton(onClick={delete=-1}) { Text(cancelLabel) }})
    TopBar(back=up)
    FormViewport(actions={
        if(edit) EditActions(changed && (if(letter) message.isNotBlank() else rows.none { it.isBlank() }),back,apply=::commit)
    }) { space ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=space+DockSpace),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Heading(title)
            HabitTitle(h,color=secondary)
            if(letter) {
                if(edit) {
                    OutlinedTextField(message,{ if(it.length<=4000) message=it },modifier=Modifier.fillMaxWidth(),
                        minLines=7,maxLines=14,label={Text(loc("Что важно себе напомнить?","What do you want to remember?","Kendine neyi hatırlatmak istersin?"))})
                    Text("${message.length} / 4000",fontSize=13.sp,color=secondary)
                } else {
                    Panel { Text(message,Modifier.padding(18.dp),fontSize=18.sp,lineHeight=26.sp) }
                    Primary(loc("Изменить","Edit","Düzenle")) { edit=true }
                }
                if(original.letter.isNotEmpty()) TextButton(onClick={delete=0}) { Text(remove,color=MaterialTheme.colorScheme.error) }
            } else {
                if(rows.isEmpty()) Text(loc("Запиши первую причину. Ради чего ты начал?",
                    "Add your first reason. What made you start?","İlk nedenini yaz. Neden başladın?"),color=secondary)
                rows.forEachIndexed { i,value ->
                    Panel {
                        Column(Modifier.padding(horizontal=12.dp,vertical=6.dp)) {
                            OutlinedTextField(value,{ if(it.length<=240) rows=ArrayList(rows).apply {set(i,it)} },
                                label={Text(loc("Причина","Reason","Neden")+" "+(i+1))},maxLines=5,modifier=Modifier.fillMaxWidth())
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                listOf(-1,1).forEach { delta ->
                                    val hint=if(delta<0) loc("Выше","Move up","Yukarı") else loc("Ниже","Move down","Aşağı")
                                    IconButton(enabled=i+delta in rows.indices,onClick={
                                        rows=ArrayList(rows).apply { Collections.swap(this,i,i+delta) }
                                    },modifier=Modifier.semantics { contentDescription=hint+" "+(i+1) }) {
                                        Box(Modifier.rotate(if(delta<0) 180f else 0f)) {Glyph(Mark.Down,18.dp)}
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick={delete=i}) {Text(remove,color=MaterialTheme.colorScheme.error)}
                            }
                        }
                    }
                }
                if(rows.size<30) TextButton(enabled=rows.none { it.isBlank() },onClick={rows=ArrayList(rows).apply { add("") }}) {
                    Glyph(Mark.Plus,18.dp)
                    Text(loc("Добавить причину","Add a reason","Neden ekle"),Modifier.padding(start=7.dp))
                }
            }
        }
    }
}
