package local.purehub.app

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.*

const val MAX_GOAL = 99999
const val NOTE_LIMIT = 500
const val REASON_LIMIT = 200
const val MAX_RATE = 999_999_999L

enum class MoneyUnit(val symbol: String) { RUB("₽"), USD("$"), EUR("€"), TRY("₺") }

// Store integer minor units. No floating point approximations or currency conversion.
@Serializable
data class Saving(val minor: Long, val unit: MoneyUnit) {
    fun amount(days: Long): String {
        val fmt=NumberFormat.getNumberInstance(appLocale)
        val total=BigDecimal.valueOf(minor,2).multiply(BigDecimal.valueOf(days))
        fmt.maximumFractionDigits=2
        fmt.minimumFractionDigits=if (total.stripTrailingZeros().scale()>0) 2 else 0
        return "${fmt.format(total)} ${unit.symbol}"
    }
    fun input()=BigDecimal.valueOf(minor,2).stripTrailingZeros().toPlainString().replace('.',',')
}

fun parseRate(text: String): Long? {
    val clean=text.trim().replace(',','.')
    if (!clean.matches(Regex("[0-9]{1,7}(?:[.][0-9]{1,2})?"))) return null
    return clean.toBigDecimal().movePointRight(2).longValueExact().takeIf { it in 1..MAX_RATE }
}

@Serializable
data class RunRecord(val begin: Long, val end: Long, val reason: String = "",
                     val target: Int? = null, val seen: Boolean = false, val notified: Boolean = false,
                     val comment: String = "") {
    val days get()=(end-begin)/DAY
}

enum class Mood(val face:String,private val text:Words) {
    VeryLow("😔",Words("Очень тяжело","Very low","Çok kötü")),
    Low("🙁",Words("Грустно","Sad","Üzgün")),
    Neutral("😐",Words("Спокойно","Neutral","Sakin")),
    Good("🙂",Words("Хорошо","Good","İyi")),
    Great("😄",Words("Отлично","Great","Harika"));
    val label get()=text.value
}

@Serializable
data class Journal(
    val saving: Saving? = null,
    val target: Int? = null,
    val seen: Boolean = false,
    val notified: Boolean = false,
    val runs: List<RunRecord> = emptyList(),
    val notes: Map<String,String> = emptyMap(),
    val moods: Map<String,Mood> = emptyMap()
) {
    fun setTarget(days: Int?): Journal {
        if (days==target || (days!=null && days !in 1..MAX_GOAL)) return this
        return copy(target=days,seen=false,notified=false)
    }
    fun withNote(date: LocalDate, value: String): Journal {
        val key=date.toString()
        val clean=value.trim()
        if (clean.length>NOTE_LIMIT) return this
        return copy(notes=if(clean.isEmpty()) notes-key else notes+(key to clean))
    }
    fun withMood(date:LocalDate,mood:Mood?):Journal {
        val key=date.toString()
        return copy(moods=if(mood==null) moods-key else moods+(key to mood))
    }

    fun validate(epoch: Long?, today: LocalDate) {
        require(target==null || target in 1..MAX_GOAL)
        require(saving==null || saving.minor in 1..MAX_RATE)
        require(epoch!=null || this==Journal())
        var previous=-2208988800L
        for (r in runs) {
            require(r.begin>=previous && r.end>r.begin && r.end<=requireNotNull(epoch))
            require(r.comment.length<=NOTE_LIMIT && r.reason.length<=REASON_LIMIT && (r.target==null || r.target in 1..MAX_GOAL))
            previous=r.end
        }
        for (key in moods.keys) {
            val date=LocalDate.parse(key)
            require(date.toString()==key && date.year>=1899 && date<=today)
        }
        for ((key,note) in notes) {
            val date=LocalDate.parse(key)
            require(date.toString()==key && date.year>=1899 && date<=today)
            require(note.length<=NOTE_LIMIT && note.isNotBlank())
        }
    }
}

fun Prefs.editHabit(id: String, edit: (Habit)->Habit): Prefs {
    val h=habits.find { it.id==id } ?: return this
    return update(edit(h))
}

fun Habit.at(seconds: Long): ZonedDateTime = Instant.ofEpochSecond(seconds).atZone(ZoneId.of(zone))

fun Habit.restart(event: Instant, now: Instant, reason: String, comment:String = ""): Habit {
    val from=epoch ?: return this
    if (event.epochSecond<=from || event>now || reason.length>REASON_LIMIT || comment.length>NOTE_LIMIT) return this
    val record=RunRecord(from,event.epochSecond,reason.trim(),journal.target,journal.seen,journal.notified,comment.trim())
    return copy(epoch=record.end,journal=journal.copy(runs=journal.runs+record,seen=false,notified=false))
}

fun Habit.undoLastRestart(): Habit {
    val r=journal.runs.lastOrNull() ?: return this
    val sameTarget=journal.target==r.target
    return copy(epoch=r.begin,journal=journal.copy(runs=journal.runs.dropLast(1),
        seen=sameTarget && r.seen,notified=sameTarget && r.notified))
}

fun Habit.canStartAt(seconds: Long) = seconds >= (journal.runs.lastOrNull()?.end ?: -2208988800L)

data class Streaks(val current: Long,val best: Long,val total: Long,val restarts: Int)
fun Habit.streaks(now: Instant): Streaks {
    val days=fullDays(now)
    return Streaks(days,maxOf(days,journal.runs.maxOfOrNull { it.days } ?: 0L),
        days+journal.runs.sumOf { it.days },journal.runs.size)
}

enum class DayKind { Blank, Success, Restart, Pending }
data class PeriodCount(val successes: Int,val restarts: Int)

// Calendar cells use the habit's local dates. Full-day streaks use elapsed 24 h
// intervals. A restart always wins the cell, even with multiple events that day.
class MonthLog(h: Habit, val today: LocalDate) {
    private val periods = h.journal.runs.map { h.at(it.begin).toLocalDate() to h.at(it.end).toLocalDate() } +
        (h.start.toLocalDate() to today)
    private val events=h.journal.runs.groupingBy { h.at(it.end).toLocalDate() }.eachCount()
    val first=minOf(periods.first().first,h.journal.notes.keys.minOrNull()?.let(LocalDate::parse) ?: today,
        h.journal.moods.keys.minOrNull()?.let(LocalDate::parse) ?: today,today)

    // Intervals are half-open. A reset day can also be the first day of the next
    // interval. Count that date exactly once, even after several resets.
    fun totals(): CalendarTotals {
        val successes=periods.sumOf { (start,end) ->
            (end.toEpochDay()-start.toEpochDay() - if(start in events) 1 else 0).coerceAtLeast(0)
        }
        return CalendarTotals(successes,events.size)
    }

    fun kind(day: LocalDate): DayKind {
        if (day>today) return DayKind.Blank
        if (day in events) return DayKind.Restart
        if (day==today) return DayKind.Pending
        val index=periods.binarySearchBy(day) { it.first }
        val period=periods.getOrNull(if (index>=0) index else -index-2)
        return if (period!=null && day<period.second) DayKind.Success else DayKind.Blank
    }
    fun count(start: LocalDate,length: Int): PeriodCount {
        var success=0
        var resets=0
        repeat(length) {
            val date=start.plusDays(it.toLong())
            if (kind(date)==DayKind.Success) success++
            resets+=events[date] ?: 0
        }
        return PeriodCount(success,resets)
    }
}


data class CalendarTotals(val successes:Long,val resetDates:Int) {
    val tracked get()=successes+resetDates
    val percent get()=if(tracked==0L) null else progressPercent(successes,tracked)
}
