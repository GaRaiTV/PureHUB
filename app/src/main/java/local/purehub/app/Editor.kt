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
fun Editor(prefs: Prefs, id: String?, enable: Boolean, clock: Clock, cancel: () -> Unit, apply: (List<Habit>) -> Unit) {
    val first = !prefs.ready
    val context = LocalContext.current
    val style = pickerStyle()
    val items = if (first) prefs.habits.take(2) else prefs.habits.filter { it.id == id }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checked by remember { mutableLongStateOf(clock.instant().epochSecond) }
    val values = mutableListOf<Habit>()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TopBar(back = if (first) null else cancel)
        Heading(if (first) "Проверь даты старта" else "Дата и время")
        Text(if (first) "По умолчанию отсчёт начинается в полночь. Нажми на дату или время, чтобы их изменить."
            else "Дату старта и годовщины считаем в исходном часовом поясе. Полный день — 24 часа.",
            color = secondary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 6.dp))
        items.forEach { h ->
            key(h.id) {
                val old = h.epoch?.let { h.start }
                val zoneName = rememberSaveable { (old?.zone ?: ZoneId.systemDefault()).id }
                val zone = ZoneId.of(zoneName)
                var day by rememberSaveable { mutableLongStateOf((old?.toLocalDate()
                    ?: h.kind.suggested?.let(LocalDate::parse) ?: clock.instant().atZone(zone).toLocalDate()).toEpochDay()) }
                var minute by rememberSaveable { mutableIntStateOf(old?.toLocalTime()?.toSecondOfDay()?.div(60) ?: 0) }
                val date = LocalDate.ofEpochDay(day)
                val local = date.atTime(minute / 60, minute % 60)
                val candidate = ZonedDateTime.ofLocal(local, zone, old?.offset)
                val invalid = candidate.toLocalDateTime() != local
                if (!invalid) values.add(h.copy(enabled = first || enable || h.enabled,
                    epoch = candidate.toEpochSecond(), zone = zoneName))
                Section(h.kind.label)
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
            if (values.isNotEmpty() && values.size == items.size && values.all { it.epoch!! <= checked }) {
                busy = true
                apply(values.toList())
            }
        }
        if (!first) TextButton(onClick = cancel, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Отмена") }
        else Text("Данные хранятся только на этом устройстве. При удалении приложения история будет потеряна.",
            color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
fun WidgetSetup(prefs: Prefs, widgetId: Int, configureHabits: () -> Unit, save: (List<String>) -> Unit) {
    var selected by rememberSaveable(widgetId) {
        mutableStateOf<List<String>>(ArrayList(prefs.rows(widgetId).map { it.id }.ifEmpty { prefs.active.take(2).map { it.id } }))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar()
        Heading("Счётчики виджета")
        if (prefs.active.isEmpty()) {
            Text("Чтобы добавить виджет, включи хотя бы один счётчик.")
            Primary("Выбрать счётчик", action = configureHabits)
        } else {
            Text("Выбери одну или две привычки для этого виджета.", color = secondary)
            Spacer(Modifier.height(20.dp))
            Panel {
                prefs.active.forEachIndexed { i, habit ->
                    if (i > 0) Rule()
                    Option(habit.kind.mark, habit.kind.label, checked = habit.id in selected,
                        enabled = selected.size < 2 || habit.id in selected, toggle = { on ->
                            selected = ArrayList(if (on) selected + habit.id else selected - habit.id)
                        })
                }
            }
            Primary("Сохранить", selected.size in 1..2) { save(selected.toList()) }
        }
    }
}
