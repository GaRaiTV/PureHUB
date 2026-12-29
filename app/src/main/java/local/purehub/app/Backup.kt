package local.purehub.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.time.*

@Serializable
private data class CounterCopy(val id: String, val enabled: Boolean, val epoch: Long?,
                               val zone: String, val inSummary: Boolean,
                               val name: String = "", val scale: Scale = Scale.Days,
                               val style: CounterStyle = CounterStyle(), val journal: Journal = Journal(), val alerts: AlertOptions = AlertOptions(),
                               val support: PersonalSupport = PersonalSupport())
@Serializable
private data class CopyFile(val format: String, val counters: List<CounterCopy>,
                            val selected: String, val theme: ThemeMode, val haptic: Boolean,
                            val minute: Int, val daily: Boolean, val awards: Boolean,
                            val countdown: Countdown? = null, val appearance: Appearance = Appearance(),
                            val regularFeedback:Boolean = false)

object Backup {
    private const val FORMAT = "PureHUB/9"
    const val MAX_BYTES = 16 * 1024 * 1024
    fun encode(p: Prefs): ByteArray {
        require(p.ready)
        val rows = p.habits.map { CounterCopy(it.id,it.enabled,it.epoch,it.zone,it.inSummary,it.name,it.scale,it.style,it.journal,it.alerts,it.support) }
        return Json.encodeToString(CopyFile(FORMAT,rows,p.selected,p.theme,p.haptic,p.minute,p.daily,p.awards,p.countdown,p.appearance.automatic(),p.regularFeedback))
            .encodeToByteArray().also { require(it.size<=MAX_BYTES) }
    }

    fun decode(input: InputStream, now: Instant): Prefs {
        val out=java.io.ByteArrayOutputStream()
        val block=ByteArray(8192)
        while(true) {
            val n=input.read(block)
            if(n<0) break
            require(n>0 && out.size()+n<=MAX_BYTES)
            out.write(block,0,n)
        }
        val file=Json.decodeFromString<CopyFile>(out.toByteArray().decodeToString(throwOnInvalidSequence=true))
        val ids = Kind.entries.map { it.id }
        val keys = file.counters.map { it.id }
        require(file.format in setOf("PureHUB/1","PureHUB/2","PureHUB/3","PureHUB/4","PureHUB/5","PureHUB/6","PureHUB/7","PureHUB/8",FORMAT) && file.minute in 0..1439 && file.selected in keys)
        require(file.appearance.valid())
        require(keys.containsAll(ids) && keys.distinct()==keys && keys.size <= ids.size + MAX_COUNTERS)
        if (file.format=="PureHUB/1") require(keys.size==ids.size && file.countdown==null)
        require(file.counters.count { it.enabled } <= MAX_COUNTERS)
        file.countdown?.let { timer ->
            require(validName(timer.title) && timer.begin in -2208988800L..253402300799L &&
                timer.end in (timer.begin+1)..253402300799L)
            ZoneId.of(timer.zone)
        }
        val habits = file.counters.map { row ->
            require(!row.enabled || row.epoch != null)
            require(row.support.valid() && (file.format==FORMAT || row.support==PersonalSupport()))
            val zone=ZoneId.of(row.zone)
            require(file.format in setOf("PureHUB/4","PureHUB/5","PureHUB/6","PureHUB/7","PureHUB/8",FORMAT) || row.journal==Journal())
            require(row.alerts.valid() && (file.format in setOf("PureHUB/5","PureHUB/6","PureHUB/7","PureHUB/8",FORMAT) || row.alerts==AlertOptions()))
            row.journal.validate(row.epoch,now.atZone(zone).toLocalDate())
            row.epoch?.let { require(it in -2208988800L..now.epochSecond) }
            if (row.id !in ids) {
                require(row.id.matches(Regex("custom-[a-f0-9-]{36}")) && validName(row.name) && row.epoch!=null)
            }
            Habit(row.id,row.enabled,row.epoch,row.zone,row.inSummary,name=row.name,scale=row.scale,style=row.style,journal=row.journal,alerts=row.alerts,support=row.support)
        }
        require(habits.filter { it.custom }.groupBy { it.name.lowercase() }.none { it.value.size>1 })
        return Prefs(ready=true,habits=habits,selected=file.selected,theme=file.theme,countdown=file.countdown,
            haptic=file.haptic,minute=file.minute,daily=file.daily,awards=file.awards,
            regularFeedback=file.regularFeedback,
            appearance=file.appearance.automatic().let { if(file.format==FORMAT || file.format=="PureHUB/8") it else it.copy(showSavings=false) }).choose(file.selected)
    }

    fun restore(old: Prefs, copy: Prefs) = copy.copy(habits=copy.habits.map { h ->
        h.copy(reminderState=ReminderState(last=old.habits.find { it.id==h.id }?.reminderState?.last))
    },widgets=old.widgets, looks=old.looks, sentDates=old.sentDates, history=old.history, unread=old.unread)
}

@Composable
fun BackupControls(first: Boolean = false) {
    val app = LocalContext.current.applicationContext as HubApp
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Prefs?>(null) }
    var warning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun work(failure: String, run: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { run() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = failure }
            finally { busy = false }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri?.scheme == "content") work(loc("Не удалось записать копию. Выберите другую папку.","Backup failed. Choose a different folder.","Yedek kaydedilemedi. Başka bir klasör seç.")) {
            withContext(Dispatchers.IO) {
                val bytes = Backup.encode(app.store.data.first())
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
            }
            message = loc("Копия сохранена","Backup saved","Yedek kaydedildi")
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri?.scheme == "content") work(loc("Не удалось прочитать копию PureHUB. Проверьте файл и дату на телефоне. Данные не изменены.","Could not open this PureHUB backup. Check the file and device date. No data changed.","PureHUB yedeği açılamadı. Dosyayı ve telefonun tarihini kontrol et. Veriler değişmedi.")) {
            pending = withContext(Dispatchers.IO) {
                checkNotNull(app.contentResolver.openInputStream(uri)).use { Backup.decode(it,app.clock.instant()) }
            }
        }
    }
    Panel {
        if (!first) {
            Option(Mark.Export,loc("Сохранить копию","Save backup","Yedeği kaydet"),enabled=!busy,action={ if (!busy) warning=true })
            Rule()
        }
        Option(Mark.Import,loc("Восстановить из файла","Restore from file","Dosyadan geri yükle"),enabled=!busy,action={
            if (!busy) load.launch(arrayOf("*/*"))
        })
    }
    if (warning) AlertDialog(onDismissRequest={ warning=false }, title={ Text(loc("Сохранить копию?","Save backup?","Yedek kaydedilsin mi?")) },
        text={ Text(loc("Файл JSON содержит счётчики, таймер, цели, расходы, заметки, настроение, причины срывов, комментарии, личные причины и письма себе без шифрования. Выберите личную папку. Если выбрать облачный диск, файл загрузится туда.","This unencrypted JSON includes counters, timer, goals, spending, notes, moods, reset reasons, comments, personal reasons and letters to yourself. Use a private folder. Cloud drives upload the file.","Şifrelenmemiş JSON sayaçları, zamanlayıcıyı, hedefleri, harcamaları, notları, ruh halini, sıfırlama nedenlerini, yorumları, kişisel nedenleri ve mektupları içerir. Özel bir klasör seç. Bulut sürücüsü dosyayı sunucuya yükler.")) },
        confirmButton={ TextButton(onClick={ warning=false; save.launch("PureHUB-${LocalDate.now()}.json") }) { Text(loc("Выбрать папку","Choose folder","Klasör seç")) } },
        dismissButton={ TextButton(onClick={ warning=false }) { Text(loc("Отмена","Cancel","İptal")) } })
    pending?.let { copy ->
        AlertDialog(onDismissRequest={ pending=null }, title={ Text(loc("Восстановить копию?","Restore backup?","Yedek geri yüklensin mi?")) },
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    copy.habits.filter { it.epoch!=null }.forEach { habit ->
                        val hidden=if(habit.active) "" else loc(" (скрыт)"," (hidden)"," (gizli)")
                        HabitTitle(habit,habit.settingName+" · "+habit.start.toLocalDate().readable()+hidden,size=15.sp)
                    }
                    copy.countdown?.let { Text(loc("Таймер · ","Timer · ","Zamanlayıcı · ")+it.title) }
                    Text(loc("Файл заменит все счётчики, причины и письма, записи календаря, серии, таймер и настройки. Проверьте разрешение на уведомления после переноса.","This replaces your counters, reasons, letters, calendar entries, streaks, timer and settings. Check notification permissions afterwards.","Sayaçlar, nedenler, mektuplar, takvim kayıtları, seriler, zamanlayıcı ve ayarlar değiştirilecek. Sonra bildirim izinlerini kontrol et."))
                }
            },
            confirmButton={ TextButton(onClick={
                pending=null
                work(loc("Не удалось завершить восстановление. Проверьте счётчики.","Restore failed. Check your counters.","Geri yükleme başarısız. Sayaçlarını kontrol et.")) {
                    check(withContext(Dispatchers.IO) { app.sync { old -> Backup.restore(old,copy) } })
                    message=loc("Копия восстановлена","Backup restored","Yedek geri yüklendi")
                }
            }) { Text(loc("Восстановить","Restore","Geri yükle")) } },
            dismissButton={ TextButton(onClick={ pending=null }) { Text(loc("Отмена","Cancel","İptal")) } })
    }
    message?.let {
        AlertDialog(onDismissRequest={ message=null },text={ Text(it) },
            confirmButton={ TextButton(onClick={ message=null }) { Text(loc("Закрыть","Close","Kapat")) } })
    }
}
