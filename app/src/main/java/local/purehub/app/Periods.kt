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

enum class Scale(private val titleText: Words, private val oneText: Words, private val fewText: Words, private val manyText: Words) {
    Days(Words("Дни","Days","Gün"),Words("день","day","gün"),Words("дня","days","gün"),Words("дней","days","gün")),
    Weeks(Words("Недели","Weeks","Hafta"),Words("неделя","week","hafta"),Words("недели","weeks","hafta"),Words("недель","weeks","hafta")),
    Months(Words("Месяцы","Months","Ay"),Words("месяц","month","ay"),Words("месяца","months","ay"),Words("месяцев","months","ay")),
    Years(Words("Годы","Years","Yıl"),Words("год","year","yıl"),Words("года","years","yıl"),Words("лет","years","yıl"));

    val title get()=titleText.value
    val one get()=oneText.value
    val few get()=fewText.value
    val many get()=manyText.value


    fun unit(n: Long) = plural(n, one, few, many)
}

data class Reading(val count: Long, val remainder: Long, val span: Long) {
    val fraction get() = (remainder.toDouble()/span).toFloat().coerceIn(0f,1f)
    val detail get() = if (remainder < DAY) hms(remainder) else loc("${remainder/DAY} д. · ${hms(remainder)}","${remainder/DAY} d · ${hms(remainder)}","${remainder/DAY} gün · ${hms(remainder)}")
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
        now.epochSecond < begin -> loc("До старта","Until start","Başlangıca")
        now.epochSecond >= end -> loc("Завершён","Finished","Tamamlandı")
        else -> loc("До финиша","Until finish","Bitişe")
    }
}

@Serializable
data class Notice(val time: Long, val id: String?, val body: String, val reminder:Boolean=false) {
    val title get() = if(reminder) loc("Напоминание","Reminder","Hatırlatma") else when (id) {
        null -> loc("Ежедневная сводка","Daily summary","Günlük özet")
        TIMER_ID -> loc("Таймер","Timer","Zamanlayıcı")
        else -> loc("Новая награда","New award","Yeni ödül")
    }
}

fun Prefs.record(delivered: List<Delivery>, now: Instant): Prefs {
    if (delivered.isEmpty()) return this
    val batch = delivered.map { Notice(now.epochSecond, it.id, it.body,it.reminder) }
    return copy(history=(batch + history).take(HISTORY_LIMIT), unread=true)
}

fun validName(name: String) = name.isNotBlank() && name.length <= TITLE_LIMIT &&
    name == name.trim() && name.none { it.isISOControl() }

fun Prefs.removeCounter(id: String): Prefs {
    if (habits.none { it.id == id && it.custom }) return this
    return copy(habits=habits.filterNot { it.id==id },
        widgets=widgets.mapValues { (_, ids) -> ids-id }).choose(selected)
}
