package local.purehub.app

import kotlinx.serialization.Serializable
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.Locale

const val MAX_COUNTERS = 5
const val NEW_COUNTER = "new-counter"
const val TIMER_ID = "countdown"
const val TITLE_LIMIT = 24
const val HISTORY_LIMIT = 100

enum class Scale(val title: String, private val one: String, private val few: String, private val many: String) {
    Days("Дни","день","дня","дней"),
    Weeks("Недели","неделя","недели","недель"),
    Months("Месяцы","месяц","месяца","месяцев"),
    Years("Годы","год","года","лет");

    fun unit(n: Long) = plural(n, one, few, many)
}

data class Reading(val count: Long, val remainder: Long, val span: Long) {
    val fraction get() = (remainder.toDouble()/span).toFloat().coerceIn(0f,1f)
    val detail get() = if (remainder < DAY) hms(remainder) else "${remainder/DAY} д. · ${hms(remainder)}"
}

fun hms(seconds: Long): String {
    val part = seconds.coerceAtLeast(0) % DAY
    return "%02d : %02d : %02d".format(Locale.ROOT, part / 3600, part / 60 % 60, part % 60)
}

// Days are 24 h. Calendar boundaries are always computed from the original date,
// so Jan 31 -> Feb 28 -> Mar 31 and a leap-day anniversary can return on Feb 29.
fun Habit.reading(now: Instant): Reading {
    val passed = elapsed(now)
    if (scale == Scale.Days || scale == Scale.Weeks) {
        val length = if (scale == Scale.Days) DAY else 7*DAY
        return Reading(passed / length, passed % length, length)
    }
    val origin = start
    val local = now.atZone(origin.zone)
    val months = ChronoUnit.MONTHS.between(YearMonth.from(origin),YearMonth.from(local)).coerceAtLeast(0)
    val stride = if (scale == Scale.Months) 1L else 12L
    var n = months / stride
    fun edge(i: Long) = origin.plusMonths(i * stride).toEpochSecond()
    if (n > 0 && edge(n) > now.epochSecond) n--
    val left = edge(n)
    return Reading(n,(now.epochSecond-left).coerceAtLeast(0),edge(n+1)-left)
}

@Serializable
data class Countdown(val title: String, val begin: Long, val end: Long, val zone: String,
                     val notify: Boolean = false, val notified: Boolean = false) {
    val length get() = end - begin
    fun passed(now: Instant) = (now.epochSecond-begin).coerceIn(0L,length)
    fun remaining(now: Instant) = (end-now.epochSecond).coerceAtLeast(0)
    fun fraction(now: Instant) = passed(now).toDouble()/length
    fun status(now: Instant) = when {
        now.epochSecond < begin -> "До старта"
        now.epochSecond >= end -> "Завершён"
        else -> "До финиша"
    }
}

@Serializable
data class Notice(val time: Long, val id: String?, val body: String) {
    val title get() = when (id) {
        null -> "Ежедневная сводка"
        TIMER_ID -> "Таймер"
        else -> "Новая награда"
    }
}

fun Prefs.record(delivered: List<Delivery>, now: Instant): Prefs {
    if (delivered.isEmpty()) return this
    val batch = delivered.map { Notice(now.epochSecond, it.id, it.body) }
    return copy(history=(batch + history).take(HISTORY_LIMIT), unread=true)
}

fun validName(name: String) = name.isNotBlank() && name.length <= TITLE_LIMIT &&
    name == name.trim() && name.none { it.isISOControl() }

fun Prefs.removeCounter(id: String): Prefs {
    if (habits.none { it.id == id && it.custom }) return this
    return copy(habits=habits.filterNot { it.id==id },
        widgets=widgets.mapValues { (_, ids) -> ids-id }).choose(selected)
}
