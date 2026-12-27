package local.purehub.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*

@Composable
fun pickerStyle() = if (ink.luminance() > .5f) android.R.style.Theme_Material_Dialog_Alert
    else android.R.style.Theme_Material_Light_Dialog_Alert

fun timeDialog(context: Context, style: Int, minute: Int, change: (Int) -> Unit) {
    TimePickerDialog(context, style, { _, h, m -> change(h * 60 + m) },
        minute / 60, minute % 60, true).show()
}

@Composable
fun Primary(label: String, enabled: Boolean = true, action: () -> Unit) {
    val tap = pulse()
    Button(onClick = { tap(); action() }, enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp).heightIn(min = 52.dp)) {
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Editor(prefs: Prefs, id: String?, enable: Boolean, clock: Clock, cancel: () -> Unit, remove: (String) -> Unit, apply: (List<Habit>) -> Unit) {
    val first = !prefs.ready
    val context = LocalContext.current
    val style = pickerStyle()
    val adding = id == NEW_COUNTER
    val newId = rememberSaveable { "custom-" + java.util.UUID.randomUUID() }
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    val items = when {
        first -> prefs.habits.filter { it.id in chosen } + if (NEW_COUNTER in chosen) listOf(Habit(newId)) else emptyList()
        adding -> listOf(Habit(newId))
        else -> prefs.habits.filter { it.id == id }
    }
    val custom = items.any { it.custom }
    var name by rememberSaveable(id) { mutableStateOf(items.singleOrNull()?.name.orEmpty()) }
    val duplicate = prefs.habits.any { it.id != id && it.label.equals(name.trim(),true) }
    var askRemove by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checked by remember { mutableLongStateOf(clock.instant().epochSecond) }
    val values = mutableListOf<Habit>()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TopBar(back = if (first) null else cancel)
        Heading(when { first -> loc("Выбери привычки","Choose habits","Alışkanlıklarını seç"); adding -> loc("Новый счётчик","New counter","Yeni sayaç"); custom -> loc("Счётчик","Counter","Sayaç"); else -> loc("Дата и время","Date and time","Tarih ve saat") })
        if (first) {
            Text(loc("Выбери одну или несколько привычек. Позже их можно изменить или добавить свои.","Choose one or more habits. You can change them or add your own later.","Bir veya daha fazla alışkanlık seç. Daha sonra değiştirebilir veya yenisini ekleyebilirsin."),
                color=secondary,modifier=Modifier.padding(start=5.dp,bottom=14.dp))
            Panel {
                val choices=prefs.habits + Habit(NEW_COUNTER)
                choices.forEachIndexed { i,h ->
                    if(i>0) Rule()
                    val selected=h.id in chosen
                    val label=if(h.custom) loc("Своя привычка","Custom habit","Kendi alışkanlığım") else h.label
                    val change={ chosen=if(selected) chosen-h.id else chosen+h.id }
                    Row(Modifier.fillMaxWidth().clickable(role=androidx.compose.ui.semantics.Role.Checkbox) { change() }
                        .heightIn(min=58.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Glyph(if(h.custom) Mark.Plus else h.mark,25.dp,if(selected) accent else ink)
                        Text(label,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=18.sp)
                        Checkbox(selected,onCheckedChange=null)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (custom) {
            OutlinedTextField(name, { if (it.length<=TITLE_LIMIT) name=it },
                label={Text(loc("Название","Name","Ad"))}, placeholder={Text(loc("Например, «Без кофе»","For example, No coffee","Örneğin, Kahvesiz"))},
                singleLine=true, modifier=Modifier.fillMaxWidth(),
                isError=duplicate || (tried && !validName(name.trim())),
                supportingText={ Text(when {
                    duplicate -> loc("Такое название уже есть","This name is already in use","Bu ad zaten kullanılıyor")
                    tried && !validName(name.trim()) -> loc("Введи название","Enter a name","Bir ad gir")
                    else -> "${name.length} / $TITLE_LIMIT"
                }) })
            Spacer(Modifier.height(8.dp))
        }
        if(items.isNotEmpty()) Text(if (first) loc("По умолчанию отсчёт начинается в полночь. Нажми на дату или время, чтобы их изменить.","Tracking starts at midnight by default. Tap the date or time to change it.","Varsayılan başlangıç gece yarısıdır. Değiştirmek için tarihe veya saate dokun.")
            else loc("Дату старта и годовщины считаем в исходном часовом поясе. Полный день — 24 часа.","Start dates and anniversaries follow the original time zone. One day is 24 hours.","Başlangıç ve yıl dönümleri ilk saat dilimine göre hesaplanır. Bir gün 24 saattir."),
            color = secondary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 6.dp))
        items.forEach { h ->
            key(h.id) {
                val old = h.epoch?.let { h.start }
                val zoneName = rememberSaveable { (old?.zone ?: ZoneId.systemDefault()).id }
                val zone = ZoneId.of(zoneName)
                var day by rememberSaveable { mutableLongStateOf((old?.toLocalDate()
                    ?: clock.instant().atZone(zone).toLocalDate()).toEpochDay()) }
                var minute by rememberSaveable { mutableIntStateOf(old?.toLocalTime()?.toSecondOfDay()?.div(60) ?: 0) }
                val date = LocalDate.ofEpochDay(day)
                val local = date.atTime(minute / 60, minute % 60)
                val candidate = ZonedDateTime.ofLocal(local, zone, old?.offset)
                val stamp=if (old!=null && old.toLocalDateTime().withSecond(0)==local)
                    old.toEpochSecond() else candidate.toEpochSecond()
                val overlaps=!h.canStartAt(stamp)
                val invalid = candidate.toLocalDateTime() != local || overlaps
                if (!invalid) values.add(h.copy(enabled = first || enable || adding || h.enabled, name = if(h.custom) name.trim() else h.name,
                    epoch = stamp, zone = zoneName))
                Section(if (h.custom) loc("Начало отсчёта","Start time","Başlangıç") else h.label)
                Panel {
                    Option(Mark.Calendar, loc("Дата","Date","Tarih"), date.readable(), action = {
                        DatePickerDialog(context, style, { _, year, month, d ->
                            day = LocalDate.of(year, month + 1, d).toEpochDay()
                            checked = clock.instant().epochSecond
                        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                    })
                    Rule()
                    Option(Mark.Watch, loc("Время","Time","Saat"), minute.clockText(), action = {
                        timeDialog(context, style, minute) {
                            minute = it
                            checked = clock.instant().epochSecond
                        }
                    })
                }
                val message = when {
                    overlaps -> loc("Дата раньше последнего срыва. Исправить его можно в календаре.","This date precedes the last reset. You can undo it in the calendar.","Bu tarih son sıfırlamadan önce. Takvimden sıfırlamayı geri alabilirsin.")
                    invalid -> loc("В этом часовом поясе такого времени нет. Выбери другое.","This time does not exist in this time zone. Pick another.","Bu saat diliminde böyle bir saat yok. Başka bir saat seç.")
                    candidate.toEpochSecond() > checked && tried -> loc("Старт в будущем. Выбери прошедшую дату и время.","Start time is in the future. Pick a past date and time.","Başlangıç gelecekte. Geçmiş bir tarih ve saat seç.")
                    else -> null
                }
                Text(message ?: zoneName, color = if (message != null) MaterialTheme.colorScheme.error else secondary,
                    fontSize = 14.sp, modifier = Modifier.padding(start = 7.dp, top = 6.dp))
            }
        }
        Primary(if (first) loc("Начать отсчёт","Start tracking","Takibe başla") else loc("Сохранить","Save","Kaydet"), !busy && items.isNotEmpty() && (!custom || (validName(name.trim()) && !duplicate))) {
            checked = clock.instant().epochSecond
            tried = true
            if ((!custom || (validName(name.trim()) && !duplicate)) && values.isNotEmpty() && values.size == items.size && values.all { it.epoch!! <= checked }) {
                busy = true
                apply(values.toList())
            }
        }
        if (custom && !adding && !first) TextButton(onClick={ askRemove=true },modifier=Modifier.align(Alignment.CenterHorizontally)) {
            Text(loc("Удалить счётчик","Delete counter","Sayacı sil"),color=MaterialTheme.colorScheme.error)
        }
        if (askRemove) AlertDialog(onDismissRequest={ askRemove=false },title={Text(loc("Удалить счётчик?","Delete counter?","Sayaç silinsin mi?"))},
            text={ Text(loc("Дата старта, все серии, заметки и прогресс «${items.single().label}» будут удалены. Чтобы оставить данные, выключи счётчик в настройках.","This will delete the start date, streaks, notes and progress for “${items.single().label}”. To keep the data, turn off this counter in Settings.","“${items.single().label}” için başlangıç, seriler, notlar ve ilerleme silinecek. Verileri korumak için ayarlardan sayacı kapat.")) },
            confirmButton={ TextButton(onClick={ askRemove=false; remove(requireNotNull(id)) }) { Text(loc("Удалить","Delete","Sil")) } },
            dismissButton={ TextButton(onClick={ askRemove=false }) { Text(loc("Отмена","Cancel","İptal")) } })
        if (!first) TextButton(onClick = cancel, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(loc("Отмена","Cancel","İptal")) }
        else {
            BackupControls(first = true)
            LanguageOption()
        }
        if (first) Text(loc("Перед удалением приложения сохраните копию в настройках.","Back up your data in Settings before uninstalling.","Uygulamayı kaldırmadan önce ayarlardan yedek al."),
            color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
}
