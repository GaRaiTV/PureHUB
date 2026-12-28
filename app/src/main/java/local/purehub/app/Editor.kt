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
import kotlinx.serialization.Serializable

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

@Serializable
private data class CounterInput(
    val zoneName: String,
    val day: Long,
    val minute: Int,
    val style: CounterStyle,
    val target: Int?,
    val offsetSeconds: Int
) {
    val date get() = LocalDate.ofEpochDay(day)
    val local get() = date.atTime(minute / 60, minute % 60)

    fun time(h: Habit): ZonedDateTime {
        val old = h.epoch?.let { h.start }
        if (old != null && old.toLocalDateTime().withSecond(0) == local) return old
        // Keep the selected occurrence of a repeated hour when clocks go back.
        return ZonedDateTime.ofLocal(local, ZoneId.of(zoneName), ZoneOffset.ofTotalSeconds(offsetSeconds))
    }

    companion object {
        fun from(h: Habit, now: Instant, first: Boolean): CounterInput {
            val localNow = now.atZone(ZoneId.systemDefault())
            val start = when {
                h.epoch != null -> h.start
                first -> localNow
                else -> localNow.toLocalDate().atStartOfDay(localNow.zone)
            }
            return CounterInput(start.zone.id, start.toLocalDate().toEpochDay(),
                start.toLocalTime().toSecondOfDay() / 60, h.style, h.journal.target, start.offset.totalSeconds)
        }
    }
}

@Composable
fun Editor(prefs: Prefs, id: String?, enable: Boolean, clock: Clock, cancel: () -> Unit, remove: (String) -> Unit, apply: (List<Habit>) -> Unit) {
    val tap=pulse()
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
    var busy by remember { mutableStateOf(false) }
    var checked by remember { mutableLongStateOf(clock.instant().epochSecond) }
    val defaults=remember(newId) {
        val at = Instant.ofEpochSecond(checked)
        (prefs.habits + Habit(newId)).associate { it.id to CounterInput.from(it, at, first) }
    }
    val initial by draft(defaults)
    var inputs by draft(initial)
    val values=items.map { h ->
        val item=inputs.getValue(h.id)
        h.copy(enabled=first || enable || adding || h.enabled,name=if(h.custom) name.trim() else h.name,
            epoch=item.time(h).toEpochSecond(),zone=item.zoneName,style=item.style,journal=h.journal.setTarget(item.target))
    }
    val changed=if(first) chosen.isNotEmpty() else inputs!=initial || name.trim()!=items.singleOrNull()?.name.orEmpty()
    val host=androidx.activity.compose.LocalActivity.current
    val leave=if(first) {
        if(changed) guardedBack(true,{ host?.finish() })
        null
    } else guardedBack(changed,cancel)
    fun validDates(atSecond:Long)=values.all { h ->
        val input=inputs.getValue(h.id)
        val at=h.start
        h.canStartAt(at.toEpochSecond()) && at.toEpochSecond()<=atSecond && at.toLocalDateTime().withSecond(0)==input.local
    }
    val valid=!busy && items.isNotEmpty() && (first || adding || enable || changed) &&
        (!custom || (validName(name.trim()) && !duplicate)) && validDates(checked)
    val submit:()->Unit={
        checked=clock.instant().epochSecond
        if(valid && validDates(checked)) {
            busy=true
            apply(values)
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(back=leave)
        FormViewport(actions={ if(!first) EditActions(valid,cancel,apply=submit) }) { space ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=space+10.dp)) {
                Heading(when { first -> loc("Выбери привычки","Choose habits","Alışkanlıklarını seç"); adding -> loc("Новый счётчик","New counter","Yeni sayaç"); else -> loc("Счётчик","Counter","Sayaç") })
                if (first) {
                    Text(loc("Выбери одну или несколько привычек. Позже их можно изменить или добавить свои.","Choose one or more habits. You can change them or add your own later.","Bir veya daha fazla alışkanlık seç. Daha sonra değiştirebilir veya yenisini ekleyebilirsin."),
                        color=secondary,modifier=Modifier.padding(start=5.dp,bottom=14.dp))
                    Panel {
                        val choices=prefs.habits + Habit(NEW_COUNTER)
                        choices.forEachIndexed { i,h ->
                            if(i>0) Rule()
                            val selected=h.id in chosen
                            val label=if(h.custom) loc("Своя привычка","Custom habit","Kendi alışkanlığım") else h.label
                            val change={ tap(); chosen=if(selected) chosen-h.id else chosen+h.id }
                            Row(Modifier.fillMaxWidth().clickable(role=androidx.compose.ui.semantics.Role.Checkbox) { change() }
                                .heightIn(min=58.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                                val styled=h.copy(style=inputs.getValue(if(h.id==NEW_COUNTER) newId else h.id).style)
                                Glyph(if(h.custom && !selected) Mark.Plus else styled.mark,25.dp,if(h.custom && !selected) ink else styled.tint)
                                Text(label,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=18.sp)
                                Checkbox(selected,onCheckedChange=null)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                if (custom) {
                    val edited=values.first { it.custom }
                    OutlinedTextField(name, { if (it.length<=TITLE_LIMIT) name=it },
                        leadingIcon={ Glyph(edited.mark,23.dp,edited.tint) },
                        label={Text(loc("Название","Name","Ad"))}, placeholder={Text(loc("Например, «Без кофе»","For example, No coffee","Örneğin, Kahvesiz"))},
                        singleLine=true, modifier=Modifier.fillMaxWidth(),
                        isError=duplicate || (name.isNotEmpty() && !validName(name.trim())),
                        supportingText={ Text(when {
                            duplicate -> loc("Такое название уже есть","This name is already in use","Bu ad zaten kullanılıyor")
                            name.isNotEmpty() && !validName(name.trim()) -> loc("Введи название","Enter a name","Bir ad gir")
                            else -> "${name.length} / $TITLE_LIMIT"
                        }) })
                    Spacer(Modifier.height(8.dp))
                }
                if(items.isNotEmpty()) Text(if (first) loc("Начало отсчёта — текущее время телефона. Нажми на дату или время, чтобы их изменить.","The default start is your phone’s current time. Tap the date or time to change it.","Başlangıç için telefonundaki saat seçildi. Değiştirmek için tarihe veya saate dokun.")
                    else loc("Дату старта и годовщины считаем в исходном часовом поясе. Полный день — 24 часа.","Start dates and anniversaries follow the original time zone. One day is 24 hours.","Başlangıç ve yıl dönümleri ilk saat dilimine göre hesaplanır. Bir gün 24 saattir."),
                    color = secondary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 6.dp))
                items.forEachIndexed { index,h ->
                    key(h.id) {
                        val input=inputs.getValue(h.id)
                        fun update(next:CounterInput) { inputs=inputs+(h.id to next) }
                        val date=input.date
                        val minute=input.minute
                        val candidate=input.time(h)
                        val overlaps=!h.canStartAt(candidate.toEpochSecond())
                        val invalid=candidate.toLocalDateTime().withSecond(0)!=input.local || overlaps
                        val preview=values[index].let { if(it.custom && it.name.isBlank())
                            it.copy(name=loc("Моя привычка","My habit","Alışkanlığım")) else it }
                        var expand by rememberSaveable { mutableStateOf(false) }
                        var goal by rememberSaveable { mutableStateOf(false) }
                        Section(if (h.custom) loc("Начало отсчёта","Start time","Başlangıç") else h.label,preview.takeUnless { h.custom })
                        Panel {
                            Option(preview.mark,loc("Значок и кольцо","Icon and ring","Simge ve halka"),input.style.symbol.label,iconTint=preview.tint,
                                action={expand=!expand})
                            if(expand) Column(Modifier.padding(horizontal=10.dp)) {
                                StyleChoices(preview,clock) { update(input.copy(style=it)) }
                            }
                            Rule()
                            Option(Mark.Calendar, loc("Дата","Date","Tarih"), date.readable(), action = {
                                DatePickerDialog(context, style, { _, year, month, d ->
                                    update(input.copy(day=LocalDate.of(year, month + 1, d).toEpochDay()))
                                    checked = clock.instant().epochSecond
                                }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                            })
                            Rule()
                            Option(Mark.Watch, loc("Время","Time","Saat"), minute.clockText(), action = {
                                timeDialog(context, style, minute) {
                                    update(input.copy(minute=it))
                                    checked = clock.instant().epochSecond
                                }
                            })
                            Rule()
                            Option(Mark.Target,loc("Личная цель","Personal goal","Kişisel hedef"),
                                input.target?.let { daysText(it.toLong()) } ?: loc("Без цели","No goal","Hedef yok"),action={goal=true})
                        }
                        if(goal) GoalEditor(preview,preview.fullDays(clock.instant()),{goal=false}) {
                            update(input.copy(target=it))
                            goal=false
                        }
                        val message = when {
                            overlaps -> loc("Дата раньше последнего срыва. Исправить его можно в календаре.","This date precedes the last reset. You can undo it in the calendar.","Bu tarih son sıfırlamadan önce. Takvimden sıfırlamayı geri alabilirsin.")
                            invalid -> loc("В этом часовом поясе такого времени нет. Выбери другое.","This time does not exist in this time zone. Pick another.","Bu saat diliminde böyle bir saat yok. Başka bir saat seç.")
                            candidate.toEpochSecond() > checked -> loc("Старт в будущем. Выбери прошедшую дату и время.","Start time is in the future. Pick a past date and time.","Başlangıç gelecekte. Geçmiş bir tarih ve saat seç.")
                            else -> null
                        }
                        Text(message ?: input.zoneName, color = if (message != null) MaterialTheme.colorScheme.error else secondary,
                            fontSize = 14.sp, modifier = Modifier.padding(start = 7.dp, top = 6.dp))
                    }
                }
                if(first) Primary(loc("Начать отсчёт","Start tracking","Takibe başla"),valid,submit)
                if (custom && !adding && !first) TextButton(onClick={ askRemove=true },modifier=Modifier.align(Alignment.CenterHorizontally)) {
                    Text(loc("Удалить счётчик","Delete counter","Sayacı sil"),color=MaterialTheme.colorScheme.error)
                }
                if (askRemove) AlertDialog(onDismissRequest={ askRemove=false },title={Text(loc("Удалить счётчик?","Delete counter?","Sayaç silinsin mi?"))},
                    text={ Text(loc("Дата старта, все серии, заметки и прогресс «${items.single().label}» будут удалены. Чтобы оставить данные, выключи счётчик в настройках.","This will delete the start date, streaks, notes and progress for “${items.single().label}”. To keep the data, turn off this counter in Settings.","“${items.single().label}” için başlangıç, seriler, notlar ve ilerleme silinecek. Verileri korumak için ayarlardan sayacı kapat.")) },
                    confirmButton={ TextButton(onClick={ askRemove=false; remove(requireNotNull(id)) }) { Text(loc("Удалить","Delete","Sil")) } },
                    dismissButton={ TextButton(onClick={ askRemove=false }) { Text(loc("Отмена","Cancel","İptal")) } })
                if(first) {
                    BackupControls(first = true)
                    LanguageOption()
                }
                if (first) Text(loc("Перед удалением приложения сохраните копию в настройках.","Back up your data in Settings before uninstalling.","Uygulamayı kaldırmadan önce ayarlardan yedek al."),
                    color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}
