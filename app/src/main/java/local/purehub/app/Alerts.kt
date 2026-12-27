package local.purehub.app

import kotlinx.serialization.Serializable
import java.time.*

@Serializable
data class AlertOptions(
    val awards:Boolean=true,
    val personal:Boolean=true,
    val disabled:Set<Int> = emptySet(),
    val reminder:Boolean=false,
    val minute:Int=1200,
    val weekdays:Set<Int> = (1..7).toSet()
) {
    fun valid()=minute in 0..1439 && weekdays.isNotEmpty() && weekdays.all { it in 1..7 } && disabled.all { it in 0..6 }
    fun allows(badge:Int)=awards && badge !in disabled
}

@Serializable
data class ReminderState(val due:Long?=null, val zone:String?=null, val last:String?=null)

fun AlertOptions.next(now:Instant,zone:ZoneId,last:String?):Instant {
    val date=now.atZone(zone).toLocalDate()
    val time=LocalTime.of(minute/60,minute%60)
    for (d in 0L..7L) {
        val day=date.plusDays(d)
        val instant=day.atTime(time).atZone(zone).toInstant()
        if (day.dayOfWeek.value in weekdays && day.toString()!=last && instant>now) return instant
    }
    return now.plusSeconds(DAY)
}

// A draft deliberately excludes delivery state, dates and the timer's other fields.
@Serializable
data class AlertDraft(val daily:Boolean,val minute:Int,val awards:Boolean,
                      val included:Set<String>,val preferences:Map<String,AlertOptions>,val finish:Boolean?) {
    constructor(p:Prefs):this(p.daily,p.minute,p.awards,p.habits.filter { it.inSummary }.map { it.id }.toSet(),
        p.habits.associate { it.id to it.alerts },p.countdown?.notify)
    fun applyTo(p:Prefs)=p.copy(daily=daily,minute=minute,awards=awards,
        countdown=if(finish!=null) p.countdown?.copy(notify=finish) else p.countdown,
        habits=p.habits.map { h ->
            preferences[h.id]?.let { h.copy(inSummary=h.id in included,alerts=it) } ?: h
        })
}
