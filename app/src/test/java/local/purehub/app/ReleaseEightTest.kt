package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseEightTest {
    private val now=Instant.parse("2026-12-26T12:00:00Z")
    private val today=LocalDate.of(2026,12,26)
    private val rate=Saving(25000,MoneyUnit.RUB)
    private val base=Habit("smoke",true,now.epochSecond-358*DAY,
        journal=Journal(rate,100,true,true).withNote(today,"Прогулка"))
    private val current=base.restart(now.minusSeconds(58*DAY),now,"  В поездке  ")
    private val p=Prefs(ready=true,selected="smoke").update(current)

    @Test fun upgradeFromBuildSevenAndSaveNewJournal() = runBlocking {
        val oldJson="""{"ready":true,"selected":"smoke","habits":[{"id":"smoke","enabled":true,"epoch":1704067200,"scale":"Weeks","style":{"tone":"Violet","symbol":"Bolt"}},{"id":"sugar"},{"id":"alcohol"}],"widgets":{"2":["smoke"]},"theme":"Amoled","unread":true}"""
        val old=PrefsSerializer.readFrom(oldJson.byteInputStream())
        val h=old.active.single()
        assertEquals(Journal(),h.journal)
        assertEquals(Scale.Weeks,h.scale)
        assertEquals(Symbol.Bolt,h.style.symbol)
        val edited=old.editHabit(h.id) { it.copy(journal=Journal(rate,30)).restart(now,now,"") }
        val out=java.io.ByteArrayOutputStream()
        PrefsSerializer.writeTo(edited,out)
        val restored=PrefsSerializer.readFrom(out.toByteArray().inputStream())
        assertEquals(edited,restored)
        assertEquals("smoke",restored.rows(2).single().id)
        assertEquals(1704067200L,restored.rows(2).single().journal.runs.single().begin)
        assertTrue(restored.unread)
    }

    @Test fun restartRetainsPersonalBestsSavingsAndUndo() {
        assertEquals(Streaks(58,300,358,1),current.streaks(now))
        assertEquals("В поездке",current.journal.runs.single().reason)
        assertEquals(base.journal.notes,current.journal.notes)
        assertEquals(rate,current.journal.saving)
        assertEquals(100,current.journal.target)
        assertFalse(current.journal.seen || current.journal.notified)
        assertEquals(base,current.undoLastRestart())
        assertEquals(current,current.restart(now.plusSeconds(1),now,""))
        assertEquals(current,current.restart(current.start.toInstant(),now,""))
        assertEquals(p,p.update(current.copy(epoch=current.epoch!!-1)))
        val next=current.restart(now.minusSeconds(1),now,"")
        assertEquals(Streaks(0,300,357,2),next.streaks(now))
        assertEquals(current,next.undoLastRestart())
        assertEquals(Streaks(301,301,601,1),current.streaks(now.plusSeconds(243*DAY)))
    }

    @Test fun minorUnitsAndCurrencyRounding() {
        fun compact(s:String)=s.filterNot { it.isWhitespace() }
        assertEquals("7500₽",compact(rate.amount(30)))
        assertEquals("14500₽",compact(rate.amount(58)))
        assertEquals("91250₽",compact(rate.amount(365)))
        assertEquals("89500₽",compact(rate.amount(current.streaks(now).total)))
        for (u in MoneyUnit.entries) {
            assertEquals("0,03"+u.symbol,compact(Saving(1,u).amount(3)))
            assertEquals(MAX_RATE,parseRate(Saving(MAX_RATE,u).input()))
        }
        assertEquals(1250L,parseRate("12,5"))
        assertEquals(1L,parseRate("0.01"))
        listOf("", "0", "-1", "12,345", "1.2.3", "10000000", "1e2").forEach { assertNull(parseRate(it)) }
    }

    @Test fun calendarRespectsZoneLeapDayAndMultipleEvents() {
        val from=Instant.parse("2024-02-27T23:15:00Z")
        val end=Instant.parse("2024-03-02T03:00:00Z")
        val day=LocalDate.of(2024,2,29)
        val h=Habit("sugar",true,from.epochSecond,"Europe/Istanbul")
            .restart(Instant.parse("2024-02-28T22:00:00Z"),end,"")
            .restart(Instant.parse("2024-02-29T04:00:00Z"),end,"")
        val log=MonthLog(h,h.at(end.epochSecond).toLocalDate())
        assertEquals(DayKind.Blank,log.kind(day.minusDays(2)))
        assertEquals(DayKind.Success,log.kind(day.minusDays(1)))
        assertEquals(DayKind.Restart,log.kind(day))
        assertEquals(DayKind.Pending,log.kind(day.plusDays(2)))
        assertEquals(DayKind.Blank,log.kind(day.plusDays(3)))
        assertEquals(PeriodCount(1,2),log.count(day.withDayOfMonth(1),29))
        assertEquals(PeriodCount(2,2),log.count(day.withDayOfYear(1),366))
        assertEquals(1L,h.streaks(end).total)
    }

    @Test fun dayNoteLifecycleAndCounterIsolation() {
        val state=p.update(Habit("sugar",true,now.epochSecond))
        val edited=state.editHabit("sugar") { it.copy(journal=it.journal.withNote(today,"  проба  ").setTarget(12)) }
        assertEquals(current,edited.active.first { it.id=="smoke" })
        val j=edited.active.first { it.id=="sugar" }.journal
        assertEquals("проба",j.notes[today.toString()])
        assertEquals(j,j.withNote(today,"a".repeat(NOTE_LIMIT+1)))
        assertEquals(Journal(target=12),j.withNote(today," "))
        assertEquals(j,j.setTarget(MAX_GOAL+1))
        assertEquals(j,j.setTarget(0))
        assertNull(j.setTarget(null).target)
    }

    @Test fun journalBackupIsCompleteAndOlderFormatsStillLoad() {
        val n=(0L..100).associate { today.minusDays(it).toString() to "Я".repeat(400) }
        val h=current.copy(journal=current.journal.copy(notes=n))
        val bytes=Backup.encode(p.update(h))
        assertTrue(bytes.size>32768)
        assertEquals(h,Backup.decode(bytes.inputStream(),now).active.single())
        val old=p.update(base.copy(journal=Journal()))
        for (v in 1..5) {
            val text=Backup.encode(old).decodeToString().replace("PureHUB/7","PureHUB/$v")
            assertEquals(old,Backup.decode(text.byteInputStream(),now))
        }
    }

    @Test fun corruptJournalIsRejectedBeforeImport() {
        val j=current.journal
        val r=j.runs.single()
        for(broken in listOf(j.copy(runs=listOf(r,r)),j.copy(runs=listOf(r.copy(end=r.end+1))),
            j.copy(runs=listOf(r.copy(begin=r.end))), j.copy(target=0),j.copy(saving=Saving(-1,MoneyUnit.EUR)),
            j.withNote(today.plusDays(1),"Будущее"),j.copy(notes=mapOf("bad" to "test")))) {
            val bytes=Backup.encode(p.copy(habits=p.habits.map { if(it.id==current.id) it.copy(journal=broken) else it }))
            assertTrue(runCatching { Backup.decode(bytes.inputStream(),now) }.isFailure)
        }
    }

    @Test fun personalGoalSchedulesAndCombinesSimultaneousAwards() {
        for (goal in listOf(23,30)) {
            val h=base.copy(epoch=now.epochSecond-goal*DAY,journal=Journal(target=goal))
            val state=p.copy(awards=true).update(h)
            val prev=plan(Prefs(),state,now.minusSeconds(1),ZoneOffset.UTC,true)
            assertEquals(now,prev.wake)
            val done=plan(prev.prefs,prev.prefs,now,ZoneOffset.UTC,true)
            assertTrue(done.deliveries.single().body.contains("Личная цель"))
            assertTrue(done.prefs.active.single().journal.notified)
            assertFalse(done.prefs.active.single().journal.seen)
            assertTrue(plan(done.prefs,done.prefs,now,ZoneOffset.UTC,true).deliveries.isEmpty())
            val denied=plan(prev.prefs,prev.prefs,now,ZoneOffset.UTC,false)
            assertTrue(denied.deliveries.isEmpty())
            assertTrue(plan(denied.prefs,denied.prefs,now,ZoneOffset.UTC,true).deliveries.isEmpty())
        }
    }
}
