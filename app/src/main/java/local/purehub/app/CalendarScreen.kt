package local.purehub.app

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

private val stamp get()=DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm",appLocale)
private val monthFmt get()=DateTimeFormatter.ofPattern("LLLL yyyy",appLocale)
private val successColor @Composable get()=if(ink.luminance()>.5f) Color(0xff56df9b) else Color(0xff087a44)
private val moodColor @Composable get()=if(ink.luminance()>.5f) Color(0xffd4aaff) else Color(0xff8540cd)
private val resetColor @Composable get()=if(ink.luminance()>.5f) Color(0xffff8c85) else Color(0xffbc3838)
private val DayKind.title get()=when(this) {
    DayKind.Success -> loc("Успешный день","Successful day","Başarılı gün")
    DayKind.Restart -> loc("Срыв","Reset","Sıfırlama")
    DayKind.Pending -> loc("Сегодня","Today","Bugün")
    DayKind.Blank -> loc("Вне серии","Outside streak","Seri dışında")
}

@Composable
fun CalendarScreen(h:Habit, choices:List<Habit>, select:(String)->Unit, clock:Clock, save:Save,
                   share:()->Unit, editDay:(LocalDate)->Unit, reset:()->Unit,
                   openStats:Boolean=false,consumed:()->Unit={}) {
    val now=summaryTime(clock,choices)
    val today=h.at(now.epochSecond).toLocalDate()
    val data=remember(h,today) { MonthLog(h,today) }
    var selectedMonth by rememberSaveable(h.id) { mutableStateOf(YearMonth.from(today).toString()) }
    val start=YearMonth.from(data.first)
    val end=YearMonth.from(today)
    val month=YearMonth.parse(selectedMonth).coerceIn(start.withMonth(1),end.withMonth(12))
    var yearView by rememberSaveable(h.id) { mutableStateOf(false) }
    var undo by rememberSaveable(h.id) { mutableStateOf(false) }
    val runs=h.journal.runs
    val streaks=remember(h,h.fullDays(now)) { h.streaks(now) }
    val context=LocalContext.current
    val style=pickerStyle()
    val listState=rememberLazyListState()
    val statsScroll=rememberScrollState()
    var showStats by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openStats) { if(openStats) {showStats=true;statsScroll.scrollTo(0);consumed()} }
    Column(Modifier.fillMaxSize()) {
        HabitChooser(choices,h,select)
        Segments(listOf(false,true),showStats,{
            if(it) loc("Статистика","Statistics","İstatistikler") else loc("Календарь","Calendar","Takvim")
        }) { showStats=it }
        Spacer(Modifier.height(9.dp))
        if(showStats) {
            Statistics(h,now,tabScroll(statsScroll),data,share,choices,save)
            return@Column
        }
        val reduced=LocalAppearance.current.reducedEffects
        OnReselect {
            if(reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
        LazyColumn(Modifier.fillMaxSize(),state=listState,verticalArrangement=Arrangement.spacedBy(10.dp),
        contentPadding=PaddingValues(top=4.dp,bottom=DockSpace)) {
        item {
            Segments(listOf(false,true),yearView,{ if(it) loc("Год","Year","Yıl") else loc("Месяц","Month","Ay") }) { yearView=it }
        }
        item {
            if(yearView) YearOverview(month,data) { next,year ->
                selectedMonth=next.toString()
                yearView=year
            } else Panel {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(enabled=month>start || month>end,onClick={selectedMonth=month.minusMonths(1).toString()},
                        modifier=Modifier.semantics { contentDescription=loc("Предыдущий месяц","Previous month","Önceki ay") }) {
                        Box(Modifier.rotate(180f)) { Glyph(Mark.Right,20.dp) }
                    }
                    Row(Modifier.weight(1f).clip(CircleShape).clickable {
                        DatePickerDialog(context,style,{ _,y,m,_ ->
                            selectedMonth=YearMonth.of(y,m+1).coerceIn(start,end).toString()
                        },month.year,month.monthValue-1,1).show()
                    }.padding(vertical=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                        Text(month.format(monthFmt).replaceFirstChar { it.uppercase(appLocale) },
                            fontSize=18.sp,lineHeight=22.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                        Glyph(Mark.Down,17.dp)
                    }
                    IconButton(enabled=month<end || month<start,onClick={selectedMonth=month.plusMonths(1).toString()},
                        modifier=Modifier.semantics { contentDescription=loc("Следующий месяц","Next month","Sonraki ay") }) { Glyph(Mark.Right,20.dp) }
                }
                if(month!=end) {
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        TextButton(onClick={selectedMonth=end.toString()}) {
                            Text(loc("Сегодня","Today","Bugün"))
                        }
                    }
                }
                CalendarGrid(month,data,h.journal,editDay)
                val keys=listOf(loc("Успех","Success","Başarı") to successColor,
                    loc("Срыв","Reset","Sıfırlama") to resetColor,loc("Заметка","Note","Not") to accent)+
                    if(h.journal.moods.isEmpty()) emptyList() else listOf(loc("Настроение","Mood","Ruh hali") to moodColor)
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical=8.dp)) {
                    val compact=maxWidth/LocalDensity.current.fontScale < (keys.size*85).dp
                    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        keys.chunked(if(compact) 2 else keys.size).forEach { group ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                                group.forEach { (name,color) -> Key(name,color) }
                            }
                        }
                    }
                }
            }
        }
        item {
            if(!yearView) Text(loc("Нажми на дату, чтобы отметить настроение или оставить заметку.","Tap a date to log your mood or add a note.","Ruh halini veya notunu eklemek için güne dokun."),fontSize=14.sp,color=secondary,
                modifier=Modifier.padding(horizontal=7.dp))
        }
        item { PeriodSummary(data,month) }
        item { ResetButton(reset) }
        item {
            Text(loc("История серий","Streak history","Seri geçmişi"),fontWeight=FontWeight.Bold,fontSize=21.sp,
                modifier=Modifier.padding(start=5.dp,top=4.dp))
            Text(loc("Серии считаются по полным суткам. В календаре отмечены прошедшие даты по времени ${h.zone}.","Streaks count full 24-hour periods. The calendar marks elapsed dates in ${h.zone}.","Seriler tam 24 saat üzerinden hesaplanır. Takvim geçmiş günleri ${h.zone} saat diliminde gösterir."),
                color=secondary,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(6.dp))
        }
        item {
            Panel {
                Column(Modifier.padding(15.dp)) {
                    Text(loc("Текущая серия · ${daysText(streaks.current)}","Current streak · ${daysText(streaks.current)}","Güncel seri · ${daysText(streaks.current)}"),fontWeight=FontWeight.SemiBold,fontSize=17.sp)
                    Text(loc("С ","Since ","Başlangıç · ")+h.start.format(stamp),fontSize=14.sp,color=secondary)
                }
            }
        }
        items(runs.asReversed(),key={it.end}) { run ->
            Panel {
                Column(Modifier.padding(15.dp)) {
                    Text(loc("Срыв · ","Reset · ","Sıfırlama · ")+h.at(run.end).format(stamp),fontSize=15.sp,color=resetColor)
                    Text(daysText(run.days),fontWeight=FontWeight.Bold,fontSize=22.sp)
                    Text(loc("С ","Since ","Başlangıç · ")+h.at(run.begin).format(stamp),fontSize=14.sp,color=secondary)
                    if(run.target!=null && run.days>=run.target)
                        Text(loc("Цель выполнена · ${daysText(run.target.toLong())}","Goal achieved · ${daysText(run.target.toLong())}","Hedefe ulaşıldı · ${daysText(run.target.toLong())}"),color=successColor)
                    if(run.reason.isNotBlank()) Text(run.reason,Modifier.padding(top=6.dp),fontWeight=FontWeight.Medium)
                    if(run.comment.isNotBlank()) Text(run.comment,Modifier.padding(top=4.dp),color=secondary)
                    if(run==runs.last()) TextButton(onClick={undo=true}) { Text(loc("Отменить последний срыв","Undo last reset","Son sıfırlamayı geri al")) }
                }
            }
        }
    }
    }
    if(undo && runs.isNotEmpty()) AlertDialog(onDismissRequest={undo=false},
        title={Text(loc("Отменить последний срыв?","Undo last reset?","Son sıfırlama geri alınsın mı?"))},
        text={Text(loc("Запись о срыве, причина и комментарий будут удалены. Отсчёт продолжится с ${h.at(runs.last().begin).format(stamp)}. Заметки сохранятся.","The reset, reason and comment will be removed. Your streak will resume from ${h.at(runs.last().begin).format(stamp)}. Notes will be kept.","Sıfırlama, nedeni ve yorum silinecek. Seri ${h.at(runs.last().begin).format(stamp)} tarihinden devam edecek. Notlar korunacak."))},
        confirmButton={TextButton(onClick={
            save { p -> p.editHabit(h.id) { if(it.journal.runs.lastOrNull()==runs.last()) it.undoLastRestart() else it } }
            undo=false
        }) { Text(loc("Восстановить серию","Restore streak","Seriyi geri yükle")) }},
        dismissButton={TextButton(onClick={undo=false}) { Text(loc("Оставить","Keep","Kalsın")) }})
}

@Composable
fun StreakCard(s:Streaks) {
    val wide=LocalDensity.current.fontScale<=1.2f
    Panel {
        val fields=listOf(loc("Серия","Streak","Seri") to s.current,loc("Рекорд","Best","Rekor") to s.best,loc("Всего дней","Total days","Toplam gün") to s.total,loc("Срывов","Resets","Sıfırlama") to s.restarts.toLong())
        fields.chunked(if(wide) 4 else 2).forEach { group ->
            Row(Modifier.fillMaxWidth().padding(vertical=13.dp,horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                group.forEach { (name,n) ->
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                            Fitted(n.toString(),maxWidth-4.dp,38.dp,25.sp,FontWeight.Bold,if(name==loc("Рекорд","Best","Rekor")) accent else ink)
                        }
                        Text(name,fontSize=13.sp,lineHeight=16.sp,color=secondary,textAlign=TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(label:String,color:Color) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(color,CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(label,fontSize=12.sp,lineHeight=15.sp,color=secondary)
    }
}

@Composable
private fun CalendarGrid(month:YearMonth,data:MonthLog,journal:Journal,open:(LocalDate)->Unit) {
    val offset=month.atDay(1).dayOfWeek.value-1
    val length=month.lengthOfMonth()
    val cells=remember(month,data) { (1..length).map { day -> month.atDay(day).let { it to data.kind(it) } } }
    Column(Modifier.fillMaxWidth().padding(horizontal=7.dp)) {
        Row {
            listOf(loc("Пн","Mo","Pt"),loc("Вт","Tu","Sa"),loc("Ср","We","Ça"),loc("Чт","Th","Pe"),loc("Пт","Fr","Cu"),loc("Сб","Sa","Ct"),loc("Вс","Su","Pa")).forEach {
                Text(it,Modifier.weight(1f).padding(vertical=6.dp),color=secondary,textAlign=TextAlign.Center,fontSize=13.sp)
            }
        }
        repeat((length+offset+6)/7) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { d ->
                    val n=week*7+d-offset+1
                    if(n !in 1..length) Spacer(Modifier.weight(1f)) else {
                        val (day,kind)=cells[n-1]
                        val hasNote=day.toString() in journal.notes
                        val mood=journal.moods[day.toString()]
                        val valid=day>=data.first && day<=data.today
                        val color=when(kind) {
                            DayKind.Success -> successColor
                            DayKind.Restart -> resetColor
                            DayKind.Pending -> accent
                            else -> if(valid) ink else secondary.copy(.5f)
                        }
                        val bg=if(kind==DayKind.Success || kind==DayKind.Restart) color.copy(.16f) else Color.Transparent
                        val fill=key(day) {
                            if(LocalAppearance.current.reducedEffects) bg
                            else androidx.compose.animation.animateColorAsState(bg,
                                androidx.compose.animation.core.tween(430),label="Day fill").value
                        }
                        Box(Modifier.weight(1f).height(48.dp).clip(CircleShape).clickable(valid,role=Role.Button) { open(day) }
                            .semantics { contentDescription=day.readable()+", "+kind.title+(if(hasNote) loc(", заметка",", note",", not") else "")+(mood?.let { ", "+it.label } ?: "") },
                            contentAlignment=Alignment.Center) {
                            BoxWithConstraints(Modifier.padding(2.dp).size(39.dp).clip(CircleShape).background(fill)
                                .then(if(day==data.today) Modifier.border(1.6.dp,accent,CircleShape) else Modifier),
                                contentAlignment=Alignment.Center) {
                                if(kind==DayKind.Restart) Box(Modifier.align(Alignment.TopCenter).padding(top=3.dp)
                                    .size(10.dp,2.dp).background(resetColor,CircleShape))
                                Fitted(n.toString(),maxWidth-4.dp,25.dp,16.sp,FontWeight.SemiBold,color)
                                Row(Modifier.align(Alignment.BottomCenter).padding(bottom=3.dp),
                                    horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                                    if(hasNote) Box(Modifier.size(5.dp).background(accent,CircleShape))
                                    if(mood!=null) Box(Modifier.size(5.dp).background(moodColor,CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodSummary(data:MonthLog,month:YearMonth) {
    val year=Year.of(month.year)
    val m=remember(month,data) { data.count(month.atDay(1),month.lengthOfMonth()) }
    val y=remember(year,data) { data.count(year.atDay(1),year.length()) }
    Panel {
        Row(Modifier.fillMaxWidth().padding(13.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf(loc("За месяц","This month","Bu ay") to m,loc("За ${year.value} год","Year ${year.value}","${year.value} yılı") to y).forEach { (title,numbers) ->
                Column(Modifier.weight(1f)) {
                    Text(title,fontSize=16.sp,fontWeight=FontWeight.Bold)
                    Text("${numbers.successes} "+plural(numbers.successes.toLong(),loc("успешный день","successful day","başarılı gün"),loc("успешных дня","successful days","başarılı gün"),loc("успешных дней","successful days","başarılı gün")),
                        fontSize=14.sp,lineHeight=20.sp,color=successColor)
                    Text("${numbers.restarts} "+plural(numbers.restarts.toLong(),loc("срыв","reset","sıfırlama"),loc("срыва","resets","sıfırlama"),loc("срывов","resets","sıfırlama")),fontSize=14.sp,color=secondary)
                }
            }
        }
    }
}

@Composable
fun NotePage(h:Habit,day:LocalDate,clock:Clock,save:Save,cancel:()->Unit) {
    val kind = MonthLog(h,h.at(clock.instant().epochSecond).toLocalDate()).kind(day)
    DayEditor(h,day,kind,cancel) { text,mood ->
        save { p -> p.editHabit(h.id) { it.copy(journal=it.journal.withNote(day,text).withMood(day,mood)) } }
        cancel()
    }
}

@Composable
private fun DayEditor(h:Habit,day:LocalDate,kind:DayKind,cancel:()->Unit,save:(String,Mood?)->Unit) {
    val old=h.journal.notes[day.toString()]
    var note by rememberSaveable(day) { mutableStateOf(old.orEmpty()) }
    val original=h.journal.moods[day.toString()]
    var mood by rememberSaveable(day) { mutableStateOf(original) }
    val changed=note.trim()!=old.orEmpty() || mood!=original
    val back=guardedBack(changed,cancel)
    Column(Modifier.fillMaxSize()) {
        TopBar(back=back)
        FormViewport(actions={ EditActions(changed,cancel) { save(note,mood) } }) { space ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=space+10.dp)) {
                Heading(day.readable())
                HabitTitle(h,color=secondary)
                Spacer(Modifier.height(6.dp))
                Text(kind.title,fontWeight=FontWeight.Bold,
                    color=when(kind) { DayKind.Success->successColor; DayKind.Restart->resetColor; else->secondary })
                if(kind==DayKind.Restart) {
                    h.journal.runs.filter { h.at(it.end).toLocalDate()==day }.forEach { run ->
                        Text(h.at(run.end).format(DateTimeFormatter.ofPattern("HH:mm"))+
                            " · ${daysText(run.days)}"+if (run.reason.isEmpty()) "" else " · "+run.reason)
                        if(run.comment.isNotBlank()) Text(run.comment,color=secondary)
                    }
                }
                Section(loc("Настроение","Mood","Ruh hali")+(mood?.let { " · "+it.label } ?: ""))
                Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                    Mood.entries.forEach { item ->
                        val picked=mood==item
                        Box(Modifier.weight(1f).heightIn(min=48.dp).clip(CircleShape)
                            .background(if(picked) moodColor.copy(.18f) else Color.Transparent)
                            .clickable(role=Role.Checkbox) { mood=if(picked) null else item }
                            .semantics { contentDescription=item.label; selected=picked },contentAlignment=Alignment.Center) {
                            Text(item.face,fontSize=24.sp)
                        }
                    }
                }
                var prompts by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick={prompts=!prompts}) {
                    Text(loc("Подсказки для записи","Writing prompts","Yazma ipuçları"))
                    Glyph(Mark.Down,18.dp)
                }
                if(prompts) Text(loc("Что я чувствую?\nЧто вызвало желание?\nЧто помогло?",
                    "How do I feel?\nWhat triggered the urge?\nWhat helped?",
                    "Ne hissediyorum?\nİsteği ne tetikledi?\nNe yardımcı oldu?"),color=secondary)
                OutlinedTextField(note,{ if(it.length<=NOTE_LIMIT) note=it },modifier=Modifier.fillMaxWidth(),minLines=5,maxLines=10,
                    label={ Text(loc("Заметка к дню","Note for this day","Günün notu")) })
                Text("${note.length} / $NOTE_LIMIT",Modifier.align(Alignment.End),fontSize=12.sp,color=secondary)
                if(old!=null) TextButton(onClick={note=""}) { Text(loc("Очистить текст","Clear text","Metni temizle")) }
            }
        }
    }
}

@Composable
fun ResetButton(open:()->Unit) {
    val warm=if(ink.luminance()>.5f) Color(0xffffb176) else Color(0xffa44709)
    val tap=pulse()
    Box(Modifier.fillMaxWidth().clip(CircleShape).background(warm.copy(alpha=.095f))
        .border(1.dp,warm.copy(alpha=.20f),CircleShape)
        .clickable(role=Role.Button) { tap();open() }.heightIn(min=48.dp).padding(9.dp),
        contentAlignment=Alignment.Center) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
            Glyph(Mark.Refresh,19.dp,warm)
            Spacer(Modifier.width(8.dp))
            Text(restartTitle,fontSize=16.sp,
                color=warm,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
        }
    }
}

@Composable
fun RestartEditor(h:Habit,clock:Clock,cancel:()->Unit,confirm:(Instant,String,String)->Unit) {
    val context=LocalContext.current
    val style=pickerStyle()
    val now=liveTime(clock,true)
    val today=h.at(now.epochSecond)
    var day by rememberSaveable { mutableLongStateOf(today.toLocalDate().toEpochDay()) }
    var minute by rememberSaveable { mutableIntStateOf(today.toLocalTime().toSecondOfDay()/60) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    var comment by rememberSaveable { mutableStateOf("") }
    val date=LocalDate.ofEpochDay(day)
    val local=date.atTime(minute/60,minute%60)
    val chosen=ZonedDateTime.ofLocal(local,today.zone,today.offset)
    val event=if(custom) chosen.toInstant() else now
    val error=when {
        custom && local!=chosen.toLocalDateTime() -> loc("Выбери другое время. В этот момент переводили часы.","Pick a different time. The clocks changed then.","Başka saat seç. O anda saatler değişti.")
        event>now -> loc("Время срыва в будущем.","The reset is in the future.","Sıfırlama zamanı gelecekte.")
        event.epochSecond<=requireNotNull(h.epoch) -> loc("Выбери время после начала текущей серии.","Choose a time after the start of this streak.","Bu serinin başlangıcından sonraki bir zamanı seç.")
        else -> null
    }
    val back=guardedBack(reason.isNotBlank() || comment.isNotBlank() || custom,cancel)
    Column(Modifier.fillMaxSize()) {
        TopBar(back=back)
        FormViewport(actions={ EditActions(error==null,cancel,loc("Начать заново","Start again","Yeniden başla")) { confirm(event,reason,comment) } }) { space ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=space+10.dp)) {
                Heading(loc("Начать новую серию?","Start a new streak?","Yeni seri başlatılsın mı?"))
                HabitTitle(h,weight=FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if(error==null) Text(loc("Сохраним ${daysText(h.fullDays(event))} в истории. С выбранного момента начнётся новая серия.","We’ll keep ${daysText(h.fullDays(event))} in your history. A new streak will start at the time you select.","Geçmişe ${daysText(h.fullDays(event))} kaydedilecek. Yeni seri seçtiğin anda başlayacak."),
                    fontSize=15.sp,lineHeight=20.sp)
                if(!custom) TextButton(onClick={ custom=true }) { Text(loc("Сейчас · Изменить дату и время","Now · Change date and time","Şimdi · Tarih ve saati değiştir")) }
                else {
                    TextButton(onClick={
                        DatePickerDialog(context,style,{_,y,m,d->day=LocalDate.of(y,m+1,d).toEpochDay()},
                            date.year,date.monthValue-1,date.dayOfMonth).show()
                    }) { Text(date.readable()) }
                    TextButton(onClick={timeDialog(context,style,minute) { minute=it }}) { Text(minute.clockText()+" · "+h.zone) }
                    TextButton(onClick={custom=false}) { Text(loc("Указать текущее время","Use current time","Şimdiki saati kullan")) }
                }
                if(error!=null) Text(error,color=MaterialTheme.colorScheme.error)
                OutlinedTextField(reason,{if(it.length<=REASON_LIMIT) reason=it},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=4,
                    label={Text(loc("Причина, если хочешь","Reason (optional)","Neden (isteğe bağlı)"))})
                Text("${reason.length} / $REASON_LIMIT",Modifier.align(Alignment.End),fontSize=12.sp,color=secondary)
                OutlinedTextField(comment,{if(it.length<=NOTE_LIMIT) comment=it},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5,
                    label={Text(loc("Комментарий (необязательно)","Comment (optional)","Yorum (isteğe bağlı)"))})
                Text("${comment.length} / $NOTE_LIMIT",Modifier.align(Alignment.End),fontSize=12.sp,color=secondary)
            }
        }
    }
}

internal fun MonthLog.yearCells(year:Int)=(1..12).map { m ->
    val month=YearMonth.of(year,m)
    (1..month.lengthOfMonth()).map { d -> month.atDay(d).let { it to kind(it) } }
}

@Composable
private fun YearOverview(selected:YearMonth,data:MonthLog,choose:(YearMonth,Boolean)->Unit) {
    val year=selected.year
    val months=remember(data,year) { data.yearCells(year) }
    val monthNames=remember(language) { DateTimeFormatter.ofPattern("LLL",appLocale) }
    val green=successColor
    val red=resetColor
    val blue=accent
    val blank=ink.copy(.11f)
    val columns=if(LocalDensity.current.fontScale>1.2f) 2 else 3
    Panel {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={choose(selected.minusYears(1),true)},enabled=year>data.first.year,
                modifier=Modifier.semantics { contentDescription=loc("Предыдущий год","Previous year","Önceki yıl") }) {
                Box(Modifier.rotate(180f)) { Glyph(Mark.Right,20.dp) }
            }
            Text(year.toString(),Modifier.weight(1f),textAlign=TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=21.sp)
            IconButton(onClick={choose(selected.plusYears(1),true)},enabled=year<data.today.year,
                modifier=Modifier.semantics { contentDescription=loc("Следующий год","Next year","Sonraki yıl") }) {
                Glyph(Mark.Right,20.dp)
            }
        }
        if(year!=data.today.year) TextButton(onClick={choose(YearMonth.from(data.today),false)},modifier=Modifier.align(Alignment.CenterHorizontally)) {
            Text(loc("Сегодня","Today","Bugün"))
        }
        months.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp)) {
                row.forEach { days ->
                    val first=days.first().first
                    val name=first.format(monthNames).replaceFirstChar { it.uppercase(appLocale) }
                    val summary=remember(days,language) { days.joinToString(", ") { (day,kind) -> "${day.dayOfMonth} · ${kind.title}" } }
                    Column(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .clickable(role=Role.Button) {choose(YearMonth.from(first),false)}
                        .semantics { contentDescription=summary }.padding(7.dp)) {
                        Text(name,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                        Spacer(Modifier.height(5.dp))
                        Canvas(Modifier.fillMaxWidth().aspectRatio(1.57f)) {
                            val step=size.width/7
                            val stepY=size.height/6
                            val r=minOf(step,stepY)*.40f
                            days.forEachIndexed { i,(day,kind) ->
                                val cell=i+first.dayOfWeek.value-1
                                val c=androidx.compose.ui.geometry.Offset((cell%7+.5f)*step,(cell/7+.5f)*stepY)
                                when(kind) {
                                    DayKind.Success -> drawCircle(green.copy(.8f),r,c)
                                    DayKind.Restart -> drawLine(red,c.copy(x=c.x-r),c.copy(x=c.x+r),r*.85f,StrokeCap.Round)
                                    else -> drawCircle(blank,r,c)
                                }
                                if(day==data.today) drawCircle(blue,r,c,style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
            Key(loc("Успех","Success","Başarı"),green)
            Key(loc("Срыв","Reset","Sıfırlama"),red)
        }
    }
}
