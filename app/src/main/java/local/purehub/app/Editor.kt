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
    val items = when {
        first -> prefs.habits.take(2)
        adding -> listOf(Habit(newId))
        else -> prefs.habits.filter { it.id == id }
    }
    val custom = items.singleOrNull()?.custom == true
    var name by rememberSaveable(id) { mutableStateOf(items.singleOrNull()?.name.orEmpty()) }
    val duplicate = prefs.habits.any { it.id != id && it.label.equals(name.trim(),true) }
    var askRemove by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checked by remember { mutableLongStateOf(clock.instant().epochSecond) }
    val values = mutableListOf<Habit>()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TopBar(back = if (first) null else cancel)
        Heading(when { first -> "Выбери даты старта"; adding -> "Новый счётчик"; custom -> "Счётчик"; else -> "Дата и время" })
        if (custom) {
            OutlinedTextField(name, { if (it.length<=TITLE_LIMIT) name=it },
                label={Text("Название")}, placeholder={Text("Например, «Без кофе»")},
                singleLine=true, modifier=Modifier.fillMaxWidth(),
                isError=duplicate || (tried && !validName(name.trim())),
                supportingText={ Text(when {
                    duplicate -> "Такое название уже есть"
                    tried && !validName(name.trim()) -> "Введи название"
                    else -> "${name.length} / $TITLE_LIMIT"
                }) })
            Spacer(Modifier.height(8.dp))
        }
        Text(if (first) "По умолчанию отсчёт начинается в полночь. Нажми на дату или время, чтобы их изменить."
            else "Дату старта и годовщины считаем в исходном часовом поясе. Полный день — 24 часа.",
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
                if (!invalid) values.add(h.copy(enabled = first || enable || adding || h.enabled, name = name.trim(),
                    epoch = stamp, zone = zoneName))
                Section(if (custom) "Начало отсчёта" else h.label)
                Panel {
                    Option(Mark.Calendar, "Дата", date.readable(), action = {
                        DatePickerDialog(context, style, { _, year, month, d ->
                            day = LocalDate.of(year, month + 1, d).toEpochDay()
                            checked = clock.instant().epochSecond
                        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                    })
                    Rule()
                    Option(Mark.Watch, "Время", minute.clockText(), action = {
                        timeDialog(context, style, minute) {
                            minute = it
                            checked = clock.instant().epochSecond
                        }
                    })
                }
                val message = when {
                    overlaps -> "Дата раньше последнего срыва. Исправить его можно в календаре."
                    invalid -> "В этом часовом поясе такого времени нет. Выбери другое."
                    candidate.toEpochSecond() > checked && tried -> "Старт в будущем. Выбери прошедшую дату и время."
                    else -> null
                }
                Text(message ?: zoneName, color = if (message != null) MaterialTheme.colorScheme.error else secondary,
                    fontSize = 14.sp, modifier = Modifier.padding(start = 7.dp, top = 6.dp))
            }
        }
        Primary(if (first) "Начать отсчёт" else "Сохранить", !busy) {
            checked = clock.instant().epochSecond
            tried = true
            if ((!custom || (validName(name.trim()) && !duplicate)) && values.isNotEmpty() && values.size == items.size && values.all { it.epoch!! <= checked }) {
                busy = true
                apply(values.toList())
            }
        }
        if (custom && !adding) TextButton(onClick={ askRemove=true },modifier=Modifier.align(Alignment.CenterHorizontally)) {
            Text("Удалить счётчик",color=MaterialTheme.colorScheme.error)
        }
        if (askRemove) AlertDialog(onDismissRequest={ askRemove=false },title={Text("Удалить счётчик?")},
            text={ Text("Дата старта, все серии, заметки и прогресс «${items.single().label}» будут удалены. Чтобы оставить данные, выключи счётчик в настройках.") },
            confirmButton={ TextButton(onClick={ askRemove=false; remove(requireNotNull(id)) }) { Text("Удалить") } },
            dismissButton={ TextButton(onClick={ askRemove=false }) { Text("Отмена") } })
        if (!first) TextButton(onClick = cancel, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Отмена") }
        else BackupControls(first = true)
        if (first) Text("Перед удалением приложения сохраните копию в настройках.",
            color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
}
