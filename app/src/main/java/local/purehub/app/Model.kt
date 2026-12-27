package local.purehub.app

import kotlinx.serialization.Serializable
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

val ru = Locale.forLanguageTag("ru-RU")
private val dateFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", ru)
fun LocalDate.readable(): String = format(dateFormat)
fun Int.clockText(): String = "%02d:%02d".format(Locale.ROOT, this / 60, this % 60)

fun plural(n: Long, one: String, few: String, many: String): String = when {
    n % 100 in 11L..14L -> many
    n % 10 == 1L -> one
    n % 10 in 2L..4L -> few
    else -> many
}
fun unitDays(n: Long) = plural(n, "день", "дня", "дней")
fun daysText(n: Long) = "$n ${unitDays(n)}"
fun remaining(n: Long) = plural(n, "Остался", "Осталось", "Осталось") + " " + daysText(n)

enum class Kind(val id: String, val nameRu: String, val label: String, val suffix: String) {
    Alcohol("alcohol", "Алкоголь", "Без алкоголя", "трезвости"),
    Smoke("smoke", "Курение", "Без сигарет", "без сигарет"),
    Sugar("sugar", "Сладкое", "Без сладкого", "без сладкого")
}
enum class ThemeMode(val label: String) { System("Как в системе"), Light("Светлая"), Dark("Тёмная"), Amoled("Чёрная AMOLED") }

@Serializable
data class Habit(
    val id: String,
    val enabled: Boolean = false,
    val epoch: Long? = null,
    val zone: String = "UTC",
    val inSummary: Boolean = true,
    // High-water marks belong to individual starts, including starts restored after edits.
    val credited: Map<String, Int> = emptyMap(),
    val name: String = "",
    val scale: Scale = Scale.Days,
    val style: CounterStyle = CounterStyle(),
    val journal: Journal = Journal()
) {
    val kind get() = Kind.entries.firstOrNull { it.id == id }
    val custom get() = kind == null
    val label get() = kind?.label ?: name
    val settingName get() = kind?.nameRu ?: name
    val active get() = enabled && epoch != null
    val start get() = Instant.ofEpochSecond(requireNotNull(epoch)).atZone(ZoneId.of(zone))
    val dateLabel get() = "С " + start.toLocalDate().readable()
    fun elapsed(now: Instant): Long = (now.epochSecond - requireNotNull(epoch)).coerceAtLeast(0)
    fun fullDays(now: Instant) = elapsed(now) / DAY
    fun nextDay(now: Instant): Instant = start.toInstant().plusSeconds((fullDays(now) + 1) * DAY)
}

@Serializable
data class WidgetLook(val frost: Int = 60, val photo: String? = null, val blur: Int = 45,
                      val format: WidgetFormat? = null, val text: WidgetInk = WidgetInk.White,
                      val number: Int = 100, val transparency: Int = 0, val corners: Int = 31)

@Serializable
data class Prefs(
    val version: Int = 1,
    val ready: Boolean = false,
    val habits: List<Habit> = Kind.entries.map { Habit(it.id) },
    val selected: String = Kind.Alcohol.id,
    val theme: ThemeMode = ThemeMode.System,
    val haptic: Boolean = true,
    val daily: Boolean = false,
    val awards: Boolean = false,
    val minute: Int = 540,
    val scheduled: Long? = null,
    val scheduledZone: String? = null,
    val sentDates: Set<String> = emptySet(),
    val widgets: Map<Int, List<String>> = emptyMap(),
    val looks: Map<Int, WidgetLook> = emptyMap(),
    val countdown: Countdown? = null,
    val history: List<Notice> = emptyList(),
    val unread: Boolean = false,
    val appearance: Appearance = Appearance()
) {
    val active get() = habits.filter { it.active }
    val summary get() = active.filter { it.inSummary }
    val canAdd get() = active.size < MAX_COUNTERS && habits.count { it.custom } < MAX_COUNTERS
    fun update(h: Habit): Prefs {
        val old = habits.find { it.id == h.id } ?: return this
        if (h.epoch!=null && !h.canStartAt(h.epoch)) return this
        if (!old.active && h.active && active.size >= MAX_COUNTERS) return this
        return copy(habits = habits.map { if (it.id == h.id) h else it })
    }
    fun add(h: Habit): Prefs {
        if (!canAdd || !h.active || !h.custom || !validName(h.name) ||
            habits.any { it.id == h.id || it.label.equals(h.name,true) }) return this
        return copy(habits=habits+h,selected=h.id)
    }
    fun choose(id: String) = copy(selected = active.find { it.id == id }?.id ?: active.firstOrNull()?.id ?: selected)
    fun configure(id: Int, selection: List<String>, look: WidgetLook): Prefs {
        val ids = selection.distinct().filter { key -> active.any { it.id == key } }.take(look.format?.slots ?: 3)
        return copy(widgets=widgets + (id to ids), looks=looks + (id to look.copy(frost=look.frost.coerceIn(0,100), blur=look.blur.coerceIn(0,100),
            number=look.number.coerceIn(65,130),transparency=look.transparency.coerceIn(0,100),corners=look.corners.coerceIn(0,100))))
    }
    fun rows(widget: Int): List<Habit> {
        val limit = looks[widget]?.format?.slots ?: 3
        val ids = widgets[widget] ?: active.take(limit).map { it.id }
        return ids.distinct().mapNotNull { id -> active.find { it.id == id } }.take(limit)
    }
}

const val DAY = 86400L
data class Goal(val at: Instant, val label: String, val badge: Int)
data class Progress(val earned: List<Goal>, val next: Goal, val total: Long, val left: Long, val percent: Int)

fun Habit.progress(now: Instant): Progress {
    val origin = start
    val base = origin.toInstant()
    fun fixed(days: Long, badge: Int) = Goal(base.plusSeconds(days * DAY), daysText(days), badge)
    fun year(y: Long) = Goal(origin.plusYears(y).toInstant(), "$y " + plural(y, "год", "года", "лет"), 5)
    val goals = mutableListOf(fixed(1, 0), fixed(7, 1), fixed(30, 2), fixed(90, 3),
        fixed(180, 4), year(1), year(2), fixed(1000, 6))
    var y = 3L
    while (goals.last().at <= now) goals.add(year(y++))
    val i = goals.indexOfFirst { it.at > now }
    val next = goals[i]
    val span = next.at.epochSecond - base.epochSecond
    return Progress(goals.take(i), next, (span + DAY - 1) / DAY,
        (next.at.epochSecond - now.epochSecond + DAY - 1) / DAY,
        (elapsed(now) * 100 / span).toInt())
}

fun Habit.target(goal: Goal) = kind?.let { "${goal.label} ${it.suffix}" } ?: "$label · ${goal.label}"
fun Habit.timer(now: Instant) = hms(elapsed(now))
fun nextReminder(now: Instant, zone: ZoneId, minute: Int, sent: Set<String>): Instant {
    var day = now.atZone(zone).toLocalDate()
    val time = LocalTime.ofSecondOfDay(minute * 60L)
    while (true) {
        val due = day.atTime(time).atZone(zone).toInstant()
        if (due > now && day.toString() !in sent) return due
        day = day.plusDays(1)
    }
}

data class Delivery(val id: String?, val body: String)
data class Plan(val prefs: Prefs, val deliveries: List<Delivery>, val wake: Instant?)

// A single transaction claims messages before posting them. A delayed alarm never replays a backlog.
fun plan(before: Prefs, proposed: Prefs, now: Instant, zone: ZoneId, allowed: Boolean): Plan {
    if (!proposed.ready) return Plan(proposed, emptyList(), null)
    val messages = mutableListOf<Delivery>()
    val wake = mutableListOf<Instant>()
    var state = proposed.choose(proposed.selected)
    val date = now.atZone(zone).toLocalDate()
    val current = date.toString()
    val prior = before.scheduled?.let(Instant::ofEpochSecond)
    val daily = state.daily && state.summary.isNotEmpty() && allowed
    if (daily && before.daily && before.minute == state.minute && before.scheduledZone == zone.id &&
        prior != null && prior <= now && prior.atZone(zone).toLocalDate() == date && current !in state.sentDates) {
        messages += Delivery(null, state.summary.joinToString("\n") {
            "${it.label} — ${daysText(it.fullDays(now))}"
        })
        state = state.copy(sentDates = state.sentDates + current)
    }
    val due = if (daily) nextReminder(now, zone, state.minute, state.sentDates) else null
    if (due != null) wake += due
    state = state.copy(scheduled = due?.epochSecond, scheduledZone = due?.let { zone.id })
    for (habit in state.active) {
        val old = before.active.find { it.id == habit.id }
        val progress = habit.progress(now)
        val key = habit.epoch.toString()
        val count = progress.earned.size
        if (count > (habit.credited[key] ?: 0)) {
            val goal = progress.earned.last()
            if (allowed && before.ready && before.awards && state.awards &&
                old?.epoch == habit.epoch && old?.zone == habit.zone && now.epochSecond - goal.at.epochSecond < DAY) {
                messages += Delivery(habit.id, "Новая награда! " + habit.target(goal))
            }
            state = state.update(habit.copy(credited = habit.credited + (key to count)))
        }
        habit.journal.target?.let { target ->
            val at=habit.start.toInstant().plusSeconds(target*DAY)
            if (!habit.journal.notified && at<=now) {
                if (allowed && before.ready && before.awards && state.awards && old?.epoch==habit.epoch &&
                    old?.journal?.target==target && now.epochSecond-at.epochSecond<DAY) {
                    // Android replaces notifications with the same counter ID. Keep one
                    // matching history entry when a goal and milestone coincide.
                    messages.removeAll { it.id==habit.id }
                    messages+=Delivery(habit.id,"Личная цель достигнута! ${habit.label} · ${daysText(target.toLong())}")
                }
                state=state.editHabit(habit.id) { it.copy(journal=it.journal.copy(notified=true)) }
            } else if (at>now && state.awards && allowed) wake+=at
        }
        if (state.awards && allowed) wake += progress.next.at
        if (state.widgets.keys.any { id -> state.rows(id).any { it.id == habit.id } }) {
            wake += habit.nextDay(now)
        }
    }
    state.countdown?.let { timer ->
        // A timer widget still crosses both boundaries with notifications disabled.
        if (state.looks.values.any { it.format==WidgetFormat.Timer }) {
            listOf(timer.begin,timer.end).filter { it>now.epochSecond }.forEach { wake += Instant.ofEpochSecond(it) }
        }
        if (timer.notify && !timer.notified) {
            if (timer.end <= now.epochSecond) {
                if (allowed && before.countdown == timer && now.epochSecond - timer.end < DAY)
                    messages += Delivery(TIMER_ID, "Завершён таймер «${timer.title}»")
                state = state.copy(countdown=timer.copy(notified=true))
            } else if (allowed) wake += Instant.ofEpochSecond(timer.end)
        }
    }
    return Plan(state, messages, wake.minOrNull())
}
