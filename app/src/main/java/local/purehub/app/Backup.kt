package local.purehub.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
                               val style: CounterStyle = CounterStyle(), val journal: Journal = Journal())
@Serializable
private data class CopyFile(val format: String, val counters: List<CounterCopy>,
                            val selected: String, val theme: ThemeMode, val haptic: Boolean,
                            val minute: Int, val daily: Boolean, val awards: Boolean,
                            val countdown: Countdown? = null, val appearance: Appearance = Appearance())

object Backup {
    private const val FORMAT = "PureHUB/4"
    const val MAX_BYTES = 16 * 1024 * 1024
    fun encode(p: Prefs): ByteArray {
        require(p.ready)
        val rows = p.habits.map { CounterCopy(it.id,it.enabled,it.epoch,it.zone,it.inSummary,it.name,it.scale,it.style,it.journal) }
        return Json.encodeToString(CopyFile(FORMAT,rows,p.selected,p.theme,p.haptic,p.minute,p.daily,p.awards,p.countdown,p.appearance))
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
        require(file.format in setOf("PureHUB/1","PureHUB/2","PureHUB/3",FORMAT) && file.minute in 0..1439 && file.selected in keys)
        require(file.appearance.transparency in 0..100)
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
            val zone=ZoneId.of(row.zone)
            require(file.format==FORMAT || row.journal==Journal())
            row.journal.validate(row.epoch,now.atZone(zone).toLocalDate())
            row.epoch?.let { require(it in -2208988800L..now.epochSecond) }
            if (row.id !in ids) {
                require(row.id.matches(Regex("custom-[a-f0-9-]{36}")) && validName(row.name) && row.epoch!=null)
            }
            Habit(row.id,row.enabled,row.epoch,row.zone,row.inSummary,name=row.name,scale=row.scale,style=row.style,journal=row.journal)
        }
        require(habits.distinctBy { it.label.lowercase() }.size==habits.size)
        return Prefs(ready=true,habits=habits,selected=file.selected,theme=file.theme,countdown=file.countdown,
            haptic=file.haptic,minute=file.minute,daily=file.daily,awards=file.awards,appearance=file.appearance).choose(file.selected)
    }

    fun restore(old: Prefs, copy: Prefs) = copy.copy(widgets=old.widgets, looks=old.looks, sentDates=old.sentDates, history=old.history, unread=old.unread)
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
        if (uri?.scheme == "content") work("Не удалось записать копию. Выберите другую папку.") {
            withContext(Dispatchers.IO) {
                val bytes = Backup.encode(app.store.data.first())
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
            }
            message = "Копия сохранена"
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri?.scheme == "content") work("Не удалось прочитать копию PureHUB. Проверьте файл и дату на телефоне. Данные не изменены.") {
            pending = withContext(Dispatchers.IO) {
                checkNotNull(app.contentResolver.openInputStream(uri)).use { Backup.decode(it,app.clock.instant()) }
            }
        }
    }
    Panel {
        if (!first) {
            Option(Mark.Export,"Сохранить копию",enabled=!busy,action={ if (!busy) warning=true })
            Rule()
        }
        Option(Mark.Import,"Восстановить из файла",enabled=!busy,action={
            if (!busy) load.launch(arrayOf("*/*"))
        })
    }
    if (warning) AlertDialog(onDismissRequest={ warning=false }, title={ Text("Сохранить копию?") },
        text={ Text("Файл JSON содержит счётчики, таймер, цели, расходы, заметки и причины срывов без шифрования. Выберите личную папку. Если выбрать облачный диск, файл загрузится туда.") },
        confirmButton={ TextButton(onClick={ warning=false; save.launch("PureHUB-${LocalDate.now()}.json") }) { Text("Выбрать папку") } },
        dismissButton={ TextButton(onClick={ warning=false }) { Text("Отмена") } })
    pending?.let { copy ->
        val counters = copy.habits.filter { it.epoch != null }.joinToString("\n") {
            it.settingName + " · " + it.start.toLocalDate().readable() + if (it.active) "" else " (скрыт)"
        }
        val summary = counters + (copy.countdown?.let { "\nТаймер · ${it.title}" } ?: "")
        AlertDialog(onDismissRequest={ pending=null }, title={ Text("Восстановить копию?") },
            text={ Text("$summary\n\nФайл заменит все счётчики, записи календаря, серии, таймер и настройки. Проверьте разрешение на уведомления после переноса.") },
            confirmButton={ TextButton(onClick={
                pending=null
                work("Не удалось завершить восстановление. Проверьте счётчики.") {
                    check(withContext(Dispatchers.IO) { app.sync { old -> Backup.restore(old,copy) } })
                    message="Копия восстановлена"
                }
            }) { Text("Восстановить") } },
            dismissButton={ TextButton(onClick={ pending=null }) { Text("Отмена") } })
    }
    message?.let {
        AlertDialog(onDismissRequest={ message=null },text={ Text(it) },
            confirmButton={ TextButton(onClick={ message=null }) { Text("Закрыть") } })
    }
}
