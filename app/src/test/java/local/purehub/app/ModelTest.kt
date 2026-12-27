package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.*

class ModelTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val india = ZoneId.of("Asia/Kolkata")
    private fun at(s: String, zone: ZoneId = ist) = LocalDateTime.parse(s).atZone(zone).toInstant()
    private val now = at("2026-12-26T09:41:08")
    private val a = Habit("alcohol", true, at("2025-03-16T00:00").epochSecond, ist.id)
    private val b = Habit("smoke", true, at("2026-10-29T00:00").epochSecond, ist.id)
    private val prefs = Prefs(ready = true, habits = listOf(a,b,Habit("sugar")), daily = true, awards = true)
    private val start = plan(Prefs(), prefs, now, ist, true).prefs
    private fun step(old: Prefs, at: Instant, next: Prefs = old) = plan(old, next, at, ist, true)

    @Test fun referenceCounters() {
        assertEquals(650L, a.fullDays(now))
        assertEquals(58L, b.fullDays(now))
        assertEquals(80L, a.progress(now).left)
        assertEquals(32L, b.progress(now).left)
        assertEquals(89, a.progress(now).percent)
        assertEquals(64, b.progress(now).percent)
        assertEquals("09 : 41 : 08", b.timer(now))
        assertEquals("2 года трезвости", a.target(a.progress(now).next))
        assertEquals("90 дней без сигарет", b.target(b.progress(now).next))
        assertEquals(6, a.progress(now).earned.size)
    }
    @Test fun exactDay() {
        val end = b.start.toInstant().plusSeconds(86400)
        assertEquals(0L,b.fullDays(end.minusNanos(1)))
        assertEquals("23 : 59 : 59",b.timer(end.minusNanos(1)))
        assertEquals(1L,b.fullDays(end))
        assertEquals("00 : 00 : 00",b.timer(end))
        assertEquals("7 дней",b.progress(end).next.label)
    }
    @Test fun declension() {
        assertEquals(listOf("1 день","2 дня","5 дней","11 дней","21 день","112 дней"),
            listOf(1L,2L,5L,11L,21L,112L).map(::daysText))
        assertEquals("Остался 21 день", remaining(21))
    }
    @Test fun singleAwardDespiteRepeatsAndClockChanges() {
        val end = at("2027-01-27T00:00")
        val win = step(start,end)
        assertEquals(90L,b.fullDays(end))
        assertEquals("Новая награда! 90 дней без сигарет",win.deliveries.single().body)
        assertEquals(180L,b.progress(end).total)
        assertTrue(step(win.prefs,end).deliveries.isEmpty())
        val rolledBack = step(win.prefs,end.minusSeconds(60))
        assertTrue(step(rolledBack.prefs,end).deliveries.isEmpty())
    }
    @Test fun secondYearAndBeyond() {
        val two = at("2027-03-16T00:00")
        assertEquals("1000 дней", a.progress(two).next.label)
        assertEquals("3 года", a.progress(a.start.toInstant().plusSeconds(1000*DAY)).next.label)
        assertEquals("4 года", a.progress(at("2028-03-16T00:00")).next.label)
        assertEquals("Новая награда! 2 года трезвости",step(start,two).deliveries.single().body)
    }
    @Test fun leapYears() {
        val leap = a.copy(epoch = at("2024-02-29T10:00").epochSecond)
        assertEquals(at("2025-02-28T10:00"),leap.progress(at("2025-02-27T10:00")).next.at)
        assertEquals(at("2028-02-29T10:00"),leap.progress(at("2028-02-27T10:00")).next.at)
        val h = a.copy(epoch = at("2023-03-01T00:00").epochSecond)
        assertEquals(366L,h.progress(at("2024-02-01T00:00")).total)
    }
    @Test fun travelAndDst() {
        val travel = plan(start,start,now,india,true)
        assertEquals(at("2026-12-27T09:00",india).epochSecond,travel.prefs.scheduled)
        assertEquals(at("2026-12-27T09:00",ist).epochSecond,start.scheduled)
        assertEquals(650L,travel.prefs.active.first().fullDays(now))
        assertEquals("С 16 марта 2025",travel.prefs.active.first().dateLabel)
        val berlin = ZoneId.of("Europe/Berlin")
        val spring = a.copy(epoch = at("2026-03-29T00:00",berlin).epochSecond,zone = berlin.id)
        assertEquals(0L,spring.fullDays(at("2026-03-30T00:00",berlin)))
        assertEquals(1L,spring.fullDays(at("2026-03-30T01:00",berlin)))
    }
    @Test fun noBacklogAndOnlyOneDaily() {
        assertTrue(plan(Prefs(),prefs,now,ist,true).deliveries.isEmpty())
        val late = at("2026-12-30T09:30")
        val skipped = step(start,late)
        assertTrue(skipped.deliveries.isEmpty())
        val next = at("2026-12-31T09:00")
        val first = step(skipped.prefs,next)
        assertEquals("Без алкоголя — 655 дней\nБез сигарет — 63 дня",first.deliveries.single().body)
        assertTrue(step(first.prefs,next).deliveries.isEmpty())
        val change = step(first.prefs,next,first.prefs.copy(minute = 600))
        assertEquals(at("2027-01-01T10:00").epochSecond,change.prefs.scheduled)
    }
    @Test fun hiddenHabitAndCorrection() {
        val off = step(start,now,start.update(b.copy(enabled=false))).prefs
        assertEquals(1,off.active.size)
        assertEquals(b.epoch,off.habits[1].epoch)
        val end = at("2027-01-27T00:00")
        assertTrue(step(off,end,off.update(b)).deliveries.isEmpty())
        assertTrue(step(start,now,start.update(b.copy(epoch = now.epochSecond-90*DAY))).deliveries.isEmpty())
        assertEquals(a.epoch,off.habits[0].epoch)
    }
    @Test fun denialAndTwoWidgetIds() {
        val configured = start.copy(widgets = mapOf(7 to listOf("smoke"),12 to listOf("alcohol","smoke")))
        val denied = plan(start,configured,now,ist,false)
        assertTrue(denied.deliveries.isEmpty())
        assertNull(denied.prefs.scheduled)
        assertEquals(at("2026-12-27T00:00"),denied.wake)
        assertEquals(1,denied.prefs.rows(7).size)
        assertEquals(2,denied.prefs.rows(12).size)
        assertTrue(denied.prefs.update(b.copy(enabled=false)).rows(7).isEmpty())
    }
    @Test fun persistenceAndMigration() = runBlocking {
        val initial = start.copy(widgets = mapOf(3 to listOf(b.id),4 to listOf(a.id)),theme = ThemeMode.Dark)
        val out = ByteArrayOutputStream()
        PrefsSerializer.writeTo(initial,out)
        assertEquals(initial,PrefsSerializer.readFrom(ByteArrayInputStream(out.toByteArray())))
        val migrated = VersionOne.migrate(initial.copy(version=0,habits=listOf(b)))
        assertEquals(1,migrated.version)
        assertEquals(b.id,migrated.selected)
        assertEquals(3,migrated.habits.size)
    }
}
