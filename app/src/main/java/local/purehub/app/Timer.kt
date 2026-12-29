package local.purehub.app

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import androidx.core.net.toUri
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun TimerScreen(timer: Countdown?,clock: Clock,save: Save,scroll:ScrollState,home:()->Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var nextEvent by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (timer==null || editing) {
        TimerForm(if(nextEvent) null else timer,clock,{ nextEvent=false;if(timer==null) home() else editing=false }) { next ->
            save { it.copy(countdown=next) }
            nextEvent=false
            editing=false
        }
        return
    }
    val now=liveTime(clock,true)
    val started=now.epochSecond>=timer.begin
    val finished=now.epochSecond>=timer.end
    val display=if(started) timer.remaining(now) else timer.begin-now.epochSecond
    val percent=(timer.fraction(now)*1000).toInt()
    val percentLabel=if (percent%10==0) "${percent/10}%" else "${percent/10},${percent%10}%"
    val zone=ZoneId.of(timer.zone)
    val fmt=remember { DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm",appLocale) }
    val app=LocalContext.current.applicationContext as HubApp
    LaunchedEffect(finished,timer) { if(finished && timer.notify && !timer.notified) app.commit() }
    Column(Modifier.fillMaxSize().verticalScroll(tabScroll(scroll)).padding(bottom=DockSpace),
        horizontalAlignment=Alignment.CenterHorizontally) {
        if(finished) Primary(loc("Новое событие","New event","Yeni etkinlik")) { nextEvent=true;editing=true }
        Text(timer.title,modifier=Modifier.padding(vertical=12.dp),fontWeight=FontWeight.Bold,
            fontSize=28.sp,lineHeight=32.sp,textAlign=TextAlign.Center)
        BoxWithConstraints(Modifier.widthIn(max=360.dp).fillMaxWidth(.82f).aspectRatio(1f).semantics {
            progressBarRangeInfo=ProgressBarRangeInfo(timer.fraction(now).toFloat(),0f..1f)
        },contentAlignment=Alignment.Center) {
            val d=maxWidth
            Arc(timer.fraction(now).toFloat())
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Fitted(timer.status(now),d*.65f,d*.105f,(d.value*.071f).sp,FontWeight.Medium,secondary)
                Fitted((display/DAY).toString(),d*.82f,d*.33f,(d.value*.28f).sp,FontWeight.Black,ink,digits=true)
                Fitted(unitDays(display/DAY),d*.70f,d*.10f,(d.value*.08f).sp,FontWeight.SemiBold,ink)
                Spacer(Modifier.height(d*.02f))
                Fitted(hms(display),d*.64f,d*.10f,(d.value*.073f).sp,FontWeight.Medium,secondary,digits=true)
            }
        }
        Spacer(Modifier.height(16.dp))
        Panel {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(loc("Прошло","Elapsed","Geçen"),Modifier.weight(1f),fontWeight=FontWeight.Medium)
                    Text(percentLabel,color=accent,fontWeight=FontWeight.Bold,fontSize=22.sp)
                }
                LinearProgressIndicator(progress={ timer.fraction(now).toFloat() },
                    modifier=Modifier.fillMaxWidth().padding(vertical=9.dp).height(8.dp),color=accent,trackColor=track)
                val days=timer.length / DAY
                Text(if (timer.length%DAY==0L) loc("${timer.passed(now)/DAY} из ${daysText(days)}","${timer.passed(now)/DAY} of ${daysText(days)}","${timer.passed(now)/DAY} / ${daysText(days)}")
                    else loc("Всего ${daysText(days)} · ${hms(timer.length)}","Total ${daysText(days)} · ${hms(timer.length)}","Toplam ${daysText(days)} · ${hms(timer.length)}"), color=secondary,fontSize=15.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Panel {
            Option(Mark.Calendar,loc("Старт","Start","Başlangıç"),Instant.ofEpochSecond(timer.begin).atZone(zone).format(fmt))
            Rule()
            Option(Mark.Timer,loc("Финиш","Finish","Bitiş"),Instant.ofEpochSecond(timer.end).atZone(zone).format(fmt))
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick={editing=true}) { Text(loc("Изменить таймер","Edit timer","Zamanlayıcıyı düzenle")) }
            TextButton(onClick={deleting=true}) { Text(loc("Удалить","Delete","Sil"),color=MaterialTheme.colorScheme.error) }
        }
    }
    if(deleting) AlertDialog(onDismissRequest={deleting=false},title={Text(loc("Удалить таймер?","Delete timer?","Zamanlayıcı silinsin mi?"))},
        text={Text(loc("Настройки таймера «${timer.title}» будут удалены. Счётчики привычек сохранятся.","Settings for “${timer.title}” will be deleted. Habit counters will be kept.","“${timer.title}” ayarları silinecek. Alışkanlık sayaçları korunacak."))},
        confirmButton={TextButton(onClick={ deleting=false; save { it.copy(countdown=null) } }) { Text(loc("Удалить","Delete","Sil")) }},
        dismissButton={TextButton(onClick={deleting=false}) { Text(loc("Отмена","Cancel","İptal")) }})
}

@Composable
private fun DateInput(title: String, value: ZonedDateTime, change: (ZonedDateTime)->Unit) {
    val context=LocalContext.current
    val style=pickerStyle()
    val date=value.toLocalDate()
    Section(title)
    Panel {
        Option(Mark.Calendar,loc("Дата","Date","Tarih"),date.readable(),action={
            DatePickerDialog(context,style,{ _,y,m,d ->
                change(LocalDate.of(y,m+1,d).atTime(value.toLocalTime()).atZone(value.zone))
            },date.year,date.monthValue-1,date.dayOfMonth).show()
        })
        Rule()
        val minute=value.toLocalTime().toSecondOfDay()/60
        Option(Mark.Watch,loc("Время","Time","Saat"),minute.clockText(),action={
            timeDialog(context,style,minute) { change(date.atTime(it/60,it%60).atZone(value.zone)) }
        })
    }
}

@Composable
private fun TimerForm(previous: Countdown?, clock: Clock, cancel: () -> Unit, store: (Countdown)->Unit) {
    val context=LocalContext.current
    val zone=remember { ZoneId.of(previous?.zone ?: ZoneId.systemDefault().id) }
    var title by rememberSaveable { mutableStateOf(previous?.title.orEmpty()) }
    val originalStart=rememberSaveable { previous?.begin ?: clock.instant().truncatedTo(ChronoUnit.MINUTES).epochSecond }
    val originalEnd=rememberSaveable { previous?.end ?: Instant.ofEpochSecond(originalStart).atZone(zone).plusDays(30).toEpochSecond() }
    var begin by rememberSaveable { mutableLongStateOf(originalStart) }
    var end by rememberSaveable { mutableLongStateOf(originalEnd) }
    var alarm by rememberSaveable { mutableStateOf(previous?.notify ?: false) }
    val changed=title.trim()!=previous?.title.orEmpty() || begin!=originalStart || end!=originalEnd || alarm!=(previous?.notify ?: false)
    guardedBack(changed,cancel)
    var denied by remember { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        alarm=granted && context.notificationsAllowed()
        denied=!alarm
    }
    Column(Modifier.fillMaxSize().verticalScroll(tabScroll()).padding(bottom=DockSpace)) {
        Heading(if(previous==null) loc("Обратный отсчёт","Countdown","Geri sayım") else loc("Изменить таймер","Edit timer","Zamanlayıcıyı düzenle"))
        OutlinedTextField(title,{ if(it.length<=TITLE_LIMIT) title=it },singleLine=true,
            label={Text(loc("Событие","Event","Etkinlik"))},placeholder={Text(loc("Например, отпуск","For example, holiday","Örneğin, tatil"))},modifier=Modifier.fillMaxWidth())
        DateInput(loc("Старт","Start","Başlangıç"),Instant.ofEpochSecond(begin).atZone(zone)) { begin=it.toEpochSecond() }
        DateInput(loc("Финиш","Finish","Bitiş"),Instant.ofEpochSecond(end).atZone(zone)) { end=it.toEpochSecond() }
        Text(if(end<=begin) loc("Финиш должен быть позже старта","Finish must be after the start","Bitiş başlangıçtan sonra olmalı") else zone.id,
            modifier=Modifier.padding(8.dp),color=if(end<=begin) MaterialTheme.colorScheme.error else secondary)
        Panel {
            Option(Mark.Bell,loc("Уведомить о финише","Notify at finish","Bitince bildir"),checked=alarm,toggle={ on ->
                if (!on) { alarm=false; denied=false }
                else if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if(context.notificationsAllowed()) { alarm=true; denied=false }
                else denied=true
            })
        }
        if(denied) TextButton(onClick={
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,"package:${context.packageName}".toUri()))
        }) { Text(loc("Разрешить уведомления в Android","Allow notifications in Android","Android bildirimlerine izin ver")) }
        EditActions(end>begin && (previous==null || changed),cancel,
            if(previous==null) loc("Создать таймер","Create timer","Zamanlayıcı oluştur") else loc("Сохранить","Save","Kaydet")) {
            val done=end<=clock.instant().epochSecond
            store(Countdown(title.trim().ifEmpty { loc("Мой таймер","My timer","Zamanlayıcım") },begin,end,zone.id,alarm,done))
        }
    }
}
