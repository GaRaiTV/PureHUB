package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class PublicTest {
    private val zone = ZoneId.of("UTC")
    private val t = Instant.parse("2024-01-01T00:00:00Z")
    private val a = Habit("alcohol", true, t.epochSecond)
    private val b = Habit("smoke", true, t.plusSeconds(60*DAY).epochSecond)
    private val p = Prefs(ready=true, habits=listOf(a,b,Habit("sugar")),daily=true,awards=true)
    @Test fun dayBoundary() {
        val end = t.plusSeconds(DAY)
        assertEquals("23 : 59 : 59",a.timer(end.minusNanos(1)))
        assertEquals(0L,a.fullDays(end.minusNanos(1)))
        assertEquals(1L,a.fullDays(end))
    }
    @Test fun declension() {
        assertEquals(listOf("1 день","2 дня","11 дней","21 день","113 дней"),
            listOf(1L,2L,11L,21L,113L).map(::daysText))
    }
    @Test fun leapYear() {
        assertEquals(366L,a.progress(t.plusSeconds(200*DAY)).total)
        assertEquals(1000L,a.progress(t.plusSeconds(731*DAY)).total)
        assertEquals("3 года",a.progress(t.plusSeconds(1000*DAY)).next.label)
    }
    @Test fun awardOnce() {
        val cold = plan(Prefs(),p,t.plusSeconds(89*DAY),zone,true)
        assertTrue(cold.deliveries.isEmpty())
        val goal = t.plusSeconds(90*DAY)
        val win = plan(cold.prefs,cold.prefs,goal,zone,true)
        assertEquals(setOf("alcohol","smoke"),win.deliveries.map { it.id }.toSet())
        assertTrue(plan(win.prefs,win.prefs,goal,zone,true).deliveries.isEmpty())
    }
    @Test fun reminderAndTravel() {
        val now = t.plusSeconds(100*DAY)
        val scheduled = plan(Prefs(),p,now,zone,true).prefs
        val due = now.plusSeconds(9*3600)
        val sent = plan(scheduled,scheduled,due,zone,true)
        assertEquals(1,sent.deliveries.size)
        val travel = plan(sent.prefs,sent.prefs,due,ZoneId.of("Asia/Kolkata"),true)
        assertTrue(travel.deliveries.isEmpty())
        assertEquals(now.plusSeconds(DAY+12600).epochSecond,travel.prefs.scheduled)
    }
    @Test fun withoutPermission() {
        val result = plan(p,p,t.plusSeconds(100*DAY),zone,false)
        assertNull(result.prefs.scheduled)
        assertTrue(result.deliveries.isEmpty())
        assertEquals(100L,result.prefs.active.first().fullDays(t.plusSeconds(100*DAY)))
    }
    @Test fun widgetSettings() = runBlocking {
        val state = p.copy(widgets=mapOf(1 to listOf(a.id,b.id),2 to listOf(b.id)))
        val out = ByteArrayOutputStream()
        PrefsSerializer.writeTo(state,out)
        val saved = PrefsSerializer.readFrom(ByteArrayInputStream(out.toByteArray()))
        assertEquals(2,saved.rows(1).size)
        assertEquals(listOf(b),saved.rows(2))
        assertTrue(saved.update(b.copy(enabled=false)).rows(2).isEmpty())
    }
}
