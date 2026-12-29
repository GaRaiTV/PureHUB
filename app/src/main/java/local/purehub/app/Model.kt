package local.purehub.app

import kotlinx.serialization.Serializable
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat get() = DateTimeFormatter.ofPattern("d MMMM yyyy", appLocale)
fun LocalDate.readable(): String = format(dateFormat)
fun Int.clockText(): String = "%02d:%02d".format(Locale.ROOT, this / 60, this % 60)

fun plural(n: Long, one: String, few: String, many: String): String = when {
    language!=Language.RU -> if(n==1L) one else many
    n % 100 in 11L..14L -> many
    n % 10 == 1L -> one
    n % 10 in 2L..4L -> few
    else -> many
}
fun unitDays(n: Long) = plural(n, loc("день","day","gün"), loc("дня","days","gün"), loc("дней","days","gün"))
fun daysText(n: Long) = "$n ${unitDays(n)}"
fun remaining(n: Long) = when(language) {
    Language.EN -> "${daysText(n)} left"
    Language.TR -> "${daysText(n)} kaldı"
    Language.RU -> plural(n,"Остался","Осталось","Осталось")+" "+daysText(n)
}

enum class Kind(val id: String, private val nameRuText: Words, private val labelText: Words, private val suffixText: Words) {
    Alcohol("alcohol", Words("Алкоголь","Alcohol","Alkol"), Words("Без алкоголя","Alcohol-free","Alkolsüz"), Words("трезвости","sober","alkolsüz")),
    Smoke("smoke", Words("Курение","Smoking","Sigara"), Words("Без сигарет","Smoke-free","Sigarasız"), Words("без сигарет","smoke-free","sigarasız")),
    Sugar("sugar", Words("Сладкое","Sweets","Tatlı"), Words("Без сладкого","No sweets","Tatlısız"), Words("без сладкого","without sweets","tatlısız"));

    val nameRu get()=nameRuText.value
    val label get()=labelText.value
    val suffix get()=suffixText.value
}
enum class ThemeMode(private val labelText: Words) { System(Words("Как в системе","Use device theme","Sistem ayarı")), Light(Words("Светлая","Light","Açık")), Dark(Words("Тёмная","Dark","Koyu")), Amoled(Words("Чёрная AMOLED","AMOLED black","AMOLED siyah"));

    val label get()=labelText.value
}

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
    val journal: Journal = Journal(),
    val alerts: AlertOptions = AlertOptions(),
    val reminderState: ReminderState = ReminderState(),
    val support: PersonalSupport = PersonalSupport()
) {
    val kind get() = Kind.entries.firstOrNull { it.id == id }
    val custom get() = kind == null
    val label get() = kind?.label ?: name
    val settingName get() = kind?.nameRu ?: name
    val active get() = enabled && epoch != null
    val start get() = Instant.ofEpochSecond(requireNotNull(epoch)).atZone(ZoneId.of(zone))
    val dateLabel get() = loc("С ","Since ","Başlangıç · ") + start.toLocalDate().readable()
    fun elapsed(now: Instant): Long = (now.epochSecond - requireNotNull(epoch)).coerceAtLeast(0)
    fun fullDays(now: Instant) = elapsed(now) / DAY
    fun nextDay(now: Instant): Instant = start.toInstant().plusSeconds((fullDays(now) + 1) * DAY)
}

@Serializable
data class PersonalSupport(val reasons:List<String> = emptyList(), val letter:String = "") {
    fun valid()=letter.length<=4000 && reasons.size<=30 && reasons.all { it.isNotBlank() && it.length<=240 }
}

fun Prefs.standardDesign()=copy(theme=ThemeMode.System,haptic=true,regularFeedback=false,
    appearance=Appearance(speed=Speed.Slow).selectShade(neutralColor=Neutral.White))

internal fun starterPrefs()=Prefs(habits=Kind.entries.map { kind ->
    Habit(kind.id,style=CounterStyle(tone=when(kind) {
        Kind.Smoke -> RingTone.Orange
        Kind.Sugar -> RingTone.Violet
        Kind.Alcohol -> RingTone.Lime
    }))
}).standardDesign()

enum class WidgetGlassTone(private val title:Words) {
    Neutral(Words("Нейтральное","Neutral","Nötr")), Dark(Words("Тёмное","Dark","Koyu")), Colour(Words("Цветное","Colour","Renkli"));
    val label get()=title.value
}
@Serializable
data class WidgetLook(val frost: Int = 60, val photo: String? = null, val blur: Int = 45,
                      val format: WidgetFormat? = null, val text: WidgetInk = WidgetInk.White,
                      val number: Int = 100, val transparency: Int = 0, val corners: Int = 31,
                      val glassTone:WidgetGlassTone?=null,val shine:Int=18,
                      val showCaption:Boolean=false,val caption:String="",
                      val showIcon:Boolean=true,val showDate:Boolean=true,val showDetail:Boolean=true)

internal fun newLook(f:WidgetFormat)=WidgetLook(format=f,frost=45,blur=7,corners=22,
    glassTone=WidgetGlassTone.Neutral,transparency=65,showCaption=f in listOf(WidgetFormat.Square,WidgetFormat.Tiny,WidgetFormat.Wide,WidgetFormat.Quote))

// Preserve stored 1.0.9 percentages until the user changes an instance.
internal fun WidgetLook.editable(f:WidgetFormat):WidgetLook = if(glassTone!=null) copy(format=f)
    else copy(format=f,glassTone=WidgetGlassTone.Dark,blur=(blur*.36f).toInt().coerceIn(0,25),
        corners=(corners*(if(f.wide) .75f else .70f)).toInt().coerceIn(8,36),
        transparency=100-((100-transparency)*(.41+frost*.0054)).toInt())

@Serializable
data class Prefs(
    val version: Int = 2,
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
    val appearance: Appearance = Appearance(),
    val regularFeedback: Boolean = false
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
        if(limit==0) return emptyList()
        val enabled=active
        val ids=widgets[widget] ?: return enabled.take(limit)
        return ids.distinct().mapNotNull { id -> enabled.find { it.id == id } }.take(limit)
    }
}

const val DAY = 86400L
data class Goal(val at: Instant, val label: String, val badge: Int)
data class Progress(val earned: List<Goal>, val next: Goal, val total: Long, val left: Long, val percent: Int,
                    val upcoming: List<Goal>)

// Round to the nearest integer. An unfinished milestone never displays 100%.
fun progressPercent(done:Long,total:Long):Int {
    require(total>0)
    return if (done>=total) 100 else ((done.coerceAtLeast(0)*100+total/2)/total).toInt().coerceAtMost(99)
}

fun Habit.progress(now: Instant, showUpcoming:Boolean=false): Progress {
    val origin = start
    val base = origin.toInstant()
    fun fixed(days: Long, badge: Int) = Goal(base.plusSeconds(days * DAY), daysText(days), badge)
    fun year(y: Long) = Goal(origin.plusYears(y).toInstant(), "$y " + plural(y, loc("год","year","yıl"), loc("года","years","yıl"), loc("лет","years","yıl")), 5)
    val goals = mutableListOf(fixed(1, 0), fixed(7, 1), fixed(30, 2), fixed(90, 3),
        fixed(180, 4), year(1), year(2), fixed(1000, 6))
    var y = 3L
    while (goals.last().at <= now) goals.add(year(y++))
    val i = goals.indexOfFirst { it.at > now }
    if(showUpcoming) while(goals.size<i+5) goals.add(year(y++))
    val next = goals[i]
    val span = next.at.epochSecond - base.epochSecond
    val total=(span + DAY - 1) / DAY
    return Progress(goals.take(i), next, total,
        (next.at.epochSecond - now.epochSecond + DAY - 1) / DAY,
        progressPercent(fullDays(now),total),if(showUpcoming) goals.drop(i+1).take(4) else emptyList())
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

data class Delivery(val id: String?, val body: String, val reminder:Boolean=false)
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
    val priorHabits=before.active
    val widgetRows=state.widgets.keys.associateWith { state.rows(it) }
    for (habit in state.active) {
        val old = priorHabits.find { it.id == habit.id }
        val progress = habit.progress(now)
        val key = habit.epoch.toString()
        val count = progress.earned.size
        if (count > (habit.credited[key] ?: 0)) {
            val goal = progress.earned.last()
            if (allowed && before.ready && before.awards && state.awards &&
                habit.alerts.allows(goal.badge) && old?.alerts?.allows(goal.badge)==true &&
                old.epoch == habit.epoch && old.zone == habit.zone && now.epochSecond - goal.at.epochSecond < DAY) {
                messages += Delivery(habit.id, loc("Новая награда! ","New award! ","Yeni ödül! ") + habit.target(goal))
            }
            state = state.update(habit.copy(credited = habit.credited + (key to count)))
        }
        habit.journal.target?.let { target ->
            val at=habit.start.toInstant().plusSeconds(target*DAY)
            if (!habit.journal.notified && at<=now) {
                if (allowed && before.ready && before.awards && state.awards && habit.alerts.personal &&
                    old?.alerts?.personal==true && old.epoch==habit.epoch &&
                    old?.journal?.target==target && now.epochSecond-at.epochSecond<DAY) {
                    // Android replaces notifications with the same counter ID. Keep one
                    // matching history entry when a goal and milestone coincide.
                    messages.removeAll { it.id==habit.id }
                    messages+=Delivery(habit.id,loc("Личная цель достигнута! ${habit.label} · ${daysText(target.toLong())}","Personal goal achieved! ${habit.label} · ${daysText(target.toLong())}","Kişisel hedefe ulaştın! ${habit.label} · ${daysText(target.toLong())}"))
                }
                state=state.editHabit(habit.id) { it.copy(journal=it.journal.copy(notified=true)) }
            } else if (at>now && state.awards && habit.alerts.personal && allowed) wake+=at
        }
        if (state.awards && allowed && habit.alerts.awards) wake += progress.next.at
        val options=habit.alerts
        val alarm=habit.reminderState
        var last=alarm.last
        val enabled=options.reminder && allowed
        if (enabled && old?.epoch==habit.epoch && old?.alerts?.reminder==true &&
            old.alerts.minute==options.minute && old.alerts.weekdays==options.weekdays &&
            alarm.zone==zone.id && alarm.due!=null && alarm.due<=now.epochSecond &&
            Instant.ofEpochSecond(alarm.due).atZone(zone).toLocalDate()==date &&
            current!=last && date.dayOfWeek.value in options.weekdays) {
            messages+=Delivery(habit.id,"${habit.label} · ${daysText(habit.fullDays(now))}\n"+habit.notes().let { it[Math.floorMod(date.toEpochDay(),it.size.toLong()).toInt()] },true)
            last=current
        }
        val nextAlarm=if(enabled) options.next(now,zone,last) else null
        if(nextAlarm!=null) wake+=nextAlarm
        val nextState=ReminderState(nextAlarm?.epochSecond,nextAlarm?.let { zone.id },last)
        if(alarm!=nextState) state=state.editHabit(habit.id) { it.copy(reminderState=nextState) }
        if (widgetRows.values.any { rows -> rows.any { it.id == habit.id } }) {
            wake += habit.nextDay(now)
            if(state.looks.any { (id,look) -> look.format==WidgetFormat.Quote && widgetRows[id].orEmpty().any { it.id==habit.id } }) {
                val here=habit.at(now.epochSecond)
                wake+=here.toLocalDate().plusDays(1).atStartOfDay(here.zone).toInstant()
            }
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
                    messages += Delivery(TIMER_ID, loc("Завершён таймер «${timer.title}»","Timer finished · ${timer.title}","Zamanlayıcı bitti · ${timer.title}"))
                state = state.copy(countdown=timer.copy(notified=true))
            } else if (allowed) wake += Instant.ofEpochSecond(timer.end)
        }
    }
    return Plan(state, messages, wake.minOrNull())
}
