package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseSixTest {
    private val t=Instant.parse("2026-06-01T12:00:00Z")
    private val built=Kind.entries.map { Habit(it.id,true,t.epochSecond-50*DAY) }
    private val p=Prefs(ready=true,habits=built)
    private fun custom(i:Int)=Habit("custom-00000000-0000-0000-0000-00000000000$i",true,
        t.epochSecond-i*DAY,name="Цель $i",scale=Scale.Weeks)

    @Test fun calendarEdges() {
        val start=Instant.parse("2024-01-31T08:45:00Z")
        val h=Habit("sugar",true,start.epochSecond,scale=Scale.Months)
        assertEquals(Reading(0,0,29*DAY),h.reading(start))
        assertEquals(Reading(1,0,31*DAY),h.reading(start.plusSeconds(29*DAY)))
        assertEquals(1L,h.reading(Instant.parse("2024-03-31T08:44:59Z")).count)
        assertEquals(2L,h.reading(Instant.parse("2024-03-31T08:45:00Z")).count)
        val leap=h.copy(epoch=start.plusSeconds(29*DAY).epochSecond,scale=Scale.Years)
        assertEquals(1L,leap.reading(Instant.parse("2025-02-28T08:45:00Z")).count)
        assertEquals(3L,leap.reading(Instant.parse("2028-02-28T08:45:00Z")).count)
        assertEquals(4L,leap.reading(Instant.parse("2028-02-29T08:45:00Z")).count)
    }
    @Test fun calendarsAndDaysAcrossDst() {
        val a=ZonedDateTime.of(2026,3,1,0,0,0,0,ZoneId.of("Europe/Berlin"))
        val h=Habit("smoke",true,a.toEpochSecond(),a.zone.id,scale=Scale.Months)
        val end=a.plusMonths(1).toInstant()
        assertEquals(1L,h.reading(end).count)
        assertEquals(30L,h.copy(scale=Scale.Days).reading(end).count)
        assertEquals(Reading(4,3*DAY-3600,7*DAY),h.copy(scale=Scale.Weeks).reading(end))
        assertEquals("неделя",Scale.Weeks.unit(21))
        assertEquals("месяца",Scale.Months.unit(22))
        assertEquals("лет",Scale.Years.unit(14))
    }
    @Test fun separateNotes() {
        val notes=built.map { it.notes() }
        assertTrue(notes.all { it.size==20 })
        assertEquals(60,notes.flatten().distinct().size)
    }
    @Test fun fiveAndThree() {
        val five=p.add(custom(1)).add(custom(2))
        assertEquals(5,five.active.size)
        assertEquals(five,five.add(custom(3)))
        val order=listOf(custom(2).id,"sugar",custom(1).id,"smoke")
        val widget=five.configure(4,order,WidgetLook(55))
        assertEquals(order.take(3),widget.rows(4).map { it.id })
        assertEquals(2,widget.removeCounter(custom(1).id).rows(4).size)
        val another=five.update(built.last().copy(enabled=false)).add(custom(3))
        assertEquals(another,another.update(built.last()))
        assertEquals(5,another.active.size)
        assertEquals(five,five.removeCounter("smoke"))
    }
    @Test fun timerIsSeparateAndFiresOnce() {
        val c=Countdown("Встреча",t.epochSecond,t.epochSecond+DAY,"UTC",true)
        val state=p.add(custom(1)).add(custom(2)).copy(countdown=c)
        assertEquals(5,state.active.size)
        assertEquals(0.0,c.fraction(t.minusSeconds(3600)),0.0)
        assertEquals("До старта",c.status(t.minusSeconds(1)))
        assertEquals(0.5,c.fraction(t.plusSeconds(DAY/2)),0.0)
        assertEquals(1.0,c.fraction(t.plusSeconds(DAY+1)),0.0)
        assertEquals(0L,c.remaining(t.plusSeconds(DAY+10)))
        val init=plan(p,state,t,ZoneOffset.UTC,true)
        val end=t.plusSeconds(DAY)
        assertEquals(end,init.wake)
        val final=plan(init.prefs,init.prefs,end,ZoneOffset.UTC,true)
        assertEquals(TIMER_ID,final.deliveries.single().id)
        assertTrue(plan(final.prefs,final.prefs,end,ZoneOffset.UTC,true).deliveries.isEmpty())
        assertTrue(plan(init.prefs,init.prefs,end,ZoneOffset.UTC,false).deliveries.isEmpty())
    }
    @Test fun archiveKeepsNewFieldsAndReadsPreviousCopy() {
        val c=Countdown("Путешествие",t.epochSecond,t.epochSecond+DAY,"Asia/Tokyo")
        val state=p.add(custom(1)).add(custom(2)).copy(countdown=c)
        assertEquals(state,Backup.decode(Backup.encode(state).inputStream(),t))
        val old=Backup.encode(p).decodeToString().replace("PureHUB/3","PureHUB/1")
        assertEquals(p,Backup.decode(old.byteInputStream(),t))
        val invalid=state.copy(countdown=c.copy(end=c.begin))
        assertTrue(runCatching { Backup.decode(Backup.encode(invalid).inputStream(),t) }.isFailure)
    }
    @Test fun historySizeAndPrivacy() {
        val old=(0..100).fold(p) { row,i -> row.record(listOf(Delivery(null,"Сводка $i")),t) }
        assertEquals(100,old.history.size)
        assertTrue(old.unread)
        assertEquals("Сводка 100",old.history.first().body)
        assertEquals("Сводка 1",old.history.last().body)
        assertFalse(Backup.encode(old).decodeToString().contains("Сводка"))
        assertEquals(old.history,Backup.restore(old,p).history)
    }
}
