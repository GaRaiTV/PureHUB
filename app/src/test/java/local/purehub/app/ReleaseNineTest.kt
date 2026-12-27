package local.purehub.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseNineTest {
    private val due=Instant.parse("2026-12-27T09:00:00Z")
    private val zone=ZoneOffset.UTC
    private val opts=AlertOptions(reminder=true,minute=540,weekdays=setOf(7))
    private val a=Habit("alcohol",true,due.epochSecond-7*DAY,alerts=opts)
    private val b=Habit("sugar",true,due.epochSecond-3*DAY,inSummary=false,alerts=opts.copy(minute=600))
    private val prefs=Prefs(ready=true,daily=true,awards=true).update(a).update(b)
    private fun armed(p:Prefs)=plan(Prefs(),p,due.minusSeconds(30),zone,true).prefs

    @Test fun independentEventsAtTheSameTime() {
        val p=armed(prefs)
        val sent=plan(p,p,due,zone,true)
        assertEquals(3,sent.deliveries.size)
        assertEquals("Без алкоголя — 7 дней",sent.deliveries.single { it.id==null }.body)
        assertEquals("alcohol",sent.deliveries.single { it.reminder }.id)
        assertTrue(sent.deliveries.single { !it.reminder && it.id!=null }.body.contains("7 дней"))
        val recorded=sent.prefs.record(sent.deliveries,due)
        assertEquals(1,recorded.history.count { it.title=="Напоминание" })
        assertTrue(plan(recorded,recorded,due.plusSeconds(1),zone,true).deliveries.isEmpty())
        assertEquals(due.plusSeconds(3600),sent.wake)
        val next=plan(recorded,recorded,requireNotNull(sent.wake),zone,true)
        assertEquals("sugar",next.deliveries.single().id)
        assertEquals(due.plusSeconds(7*DAY).epochSecond,next.prefs.active.first().reminderState.due)
    }

    @Test fun changedScheduleZoneOrPermissionDoesNotReplay() {
        val p=armed(prefs.copy(awards=false,daily=false))
        for(n in listOf(p.update(a.copy(enabled=false)),p.editHabit("alcohol") { it.copy(alerts=opts.copy(minute=601)) },
            p.editHabit("alcohol") { it.copy(alerts=opts.copy(reminder=false)) })) {
            assertTrue(plan(p,n,due,zone,true).deliveries.isEmpty())
        }
        assertTrue(plan(p,p,due,zone,false).deliveries.isEmpty())
        assertTrue(plan(p,p,due,ZoneId.of("Europe/Istanbul"),true).deliveries.isEmpty())
        assertTrue(plan(p,p,due.plusSeconds(DAY),zone,true).deliveries.isEmpty())
    }

    @Test fun awardSwitchesFilterByMilestoneAndGoal() {
        fun count(alerts:AlertOptions,target:Int?):List<Delivery> {
            val p=armed(prefs.copy(daily=false).update(a.copy(alerts=alerts,journal=Journal(target=target))))
            return plan(p,p,due,zone,true).deliveries
        }
        val off=AlertOptions(disabled=setOf(1))
        assertTrue(count(off,null).isEmpty())
        assertTrue(count(off,7).single().body.contains("Личная цель"))
        assertTrue(count(AlertOptions(personal=false),7).single().body.contains("Новая награда"))
        assertTrue(count(AlertOptions(awards=false,personal=false),7).isEmpty())
        assertEquals(1,count(AlertOptions(),7).size)
    }

    @Test fun backupIncludesPreferencesWithoutSchedulingOrDevicePermissions() {
        val data=Backup.encode(armed(prefs))
        val text=data.decodeToString()
        assertTrue("PureHUB/7" in text)
        assertFalse(text.contains("reminderState"))
        val copy=Backup.decode(data.inputStream(),due)
        assertEquals(opts,copy.active.first().alerts)
        assertEquals(600,copy.active.last().alerts.minute)
        for(bad in listOf(opts.copy(weekdays=emptySet()),opts.copy(weekdays=setOf(9)),opts.copy(minute=-1),opts.copy(disabled=setOf(8)))) {
            val invalid=Backup.encode(prefs.update(a.copy(alerts=bad)))
            assertTrue(runCatching { Backup.decode(invalid.inputStream(),due) }.isFailure)
        }
        val j=Journal(target=14,saving=Saving(3000,MoneyUnit.TRY)).withNote(LocalDate.of(2026,12,25),"Запись")
        val old=Prefs(ready=true).update(a.copy(alerts=AlertOptions(),journal=j))
        val prior=Backup.encode(old).decodeToString().replace("PureHUB/7","PureHUB/4")
        assertEquals(old,Backup.decode(prior.byteInputStream(),due))
    }

    @Test fun graphCountsByMonthAndDoesNotDuplicateBoundary() {
        val start=Instant.parse("2024-01-30T21:00:00Z")
        val end=start.plusSeconds(60*DAY+500)
        val reset=start.plusSeconds(DAY)
        val h=Habit("smoke",true,start.epochSecond,"Europe/Istanbul").restart(reset,end,"")
        val rows=h.yearly(2024,end)
        assertEquals(12,rows.size)
        assertEquals(0L,rows[0].full)
        assertEquals(29L,rows[1].full)
        assertEquals(1,rows[1].log.restarts)
        assertEquals(28,rows[1].log.successes)
        assertEquals(h.streaks(end).total,rows.sumOf { it.full })
    }

    @Test fun languageIsAppliedToDatesTotalsAndLetters() {
        try {
            for (lang in Language.entries) {
                language=lang
                val label=when(lang) { Language.EN->"Alcohol-free";Language.TR->"Alkolsüz";else->"Без алкоголя" }
                assertEquals(label,a.label)
                assertEquals(20,a.notes().distinct().size)
                assertEquals(20,b.notes().distinct().size)
                assertEquals(20,Habit("smoke").notes().distinct().size)
                if(lang!=Language.RU) assertFalse((a.notes()+b.notes()+listOf(a.dateLabel,daysText(21),Scale.Months.title,Tab.Settings.label)).any { Regex("[а-яА-Я]").containsMatchIn(it) })
                if(lang==Language.EN) assertEquals("21 days",daysText(21))
                if(lang==Language.TR) assertEquals("21 gün",daysText(21))
                assertEquals("Личное",Habit("custom",name="Личное").label)
            }
        } finally {language=Language.RU}
    }
}
