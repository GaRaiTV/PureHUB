package local.purehub.app

import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseElevenTest {
    private val now=Instant.parse("2026-12-27T15:56:34Z")
    private val today=LocalDate.of(2026,12,27)
    private val h=Habit("smoke",true,now.epochSecond-59*DAY-18*3600,zone="Europe/Istanbul",
        journal=Journal(target=90,saving=Saving(20000,MoneyUnit.RUB)))
    private val p=Prefs(ready=true,selected=h.id).update(h)

    @Test fun sameGoalSamePercent() {
        for(hour in 0..23) {
            val at=h.start.plusDays(59).plusHours(hour.toLong()).toInstant()
            val progress=h.progress(at,true)
            assertEquals(66,progress.percent)
            assertEquals(progressPercent(h.fullDays(at),90L),progress.percent)
            assertEquals(90L,progress.total)
            assertEquals(31L,progress.left)
            assertEquals(4,progress.upcoming.size)
            assertTrue(progress.upcoming.all { it.at>progress.next.at })
        }
        assertEquals(99,progressPercent(99998,99999))
        assertEquals(100,progressPercent(99999,99999))
        assertEquals(0,progressPercent(0,1))
        val older=h.progress(h.start.plusYears(8).toInstant(),true)
        assertEquals(4,older.upcoming.size)
        assertTrue(older.upcoming.zipWithNext().all { it.first.at<it.second.at })
    }

    @Test fun calendarDoesNotCountTwoResetsOnOneDateTwice() {
        val seven=h.copy(epoch=now.epochSecond-7*DAY)
            .restart(now.minusSeconds(3*DAY),now,"")
            .restart(now.minusSeconds(3*DAY-3600),now,"")
        val data=MonthLog(seven,today)
        assertEquals(PeriodCount(6,2),data.count(today.minusDays(7),10))
        assertEquals(CalendarTotals(6,1),data.totals())
        assertEquals(86,data.totals().percent)
        assertNull(MonthLog(h.copy(epoch=now.epochSecond),today).totals().percent)
        val shifted=seven.copy(epoch=now.epochSecond-DAY)
        assertEquals(CalendarTotals(5,1),MonthLog(shifted,today).totals())
        val resetToday=seven.restart(now,now,"")
        assertEquals(CalendarTotals(6,2),MonthLog(resetToday,today).totals())
    }

    @Test fun restoreBuildTenFileAndStorage()=runBlocking {
        val old="""{"format":"PureHUB/6","counters":[
            {"id":"smoke","enabled":true,"epoch":1793000000,"zone":"Europe/Istanbul","inSummary":true,
            "style":{"tone":"Orange"},"journal":{"target":90,"notes":{"2026-12-27":"Запись"},"saving":{"minor":20000,"unit":"RUB"}}},
            {"id":"sugar","enabled":false,"epoch":null,"zone":"UTC","inSummary":true},
            {"id":"alcohol","enabled":false,"epoch":null,"zone":"UTC","inSummary":true}],
            "selected":"smoke","theme":"Light","haptic":true,"minute":540,"daily":true,"awards":true,
            "appearance":{"glass":true,"tint":"Mint","transparency":53,"shine":72,"frost":25}}"""
        val read=Backup.decode(old.byteInputStream(),now)
        assertEquals(53,read.appearance.glassTransparency)
        assertEquals(RingTone.Mint,read.appearance.tint)
        assertTrue(!read.appearance.showSavings && read.appearance.showGoal)
        assertEquals(90,read.active.single().journal.target)
        assertEquals("Запись",read.active.single().journal.notes[today.toString()])
        val stored=old.replace("\"format\":\"PureHUB/6\",\"counters\"","\"version\":1,\"ready\":true,\"habits\"")
        assertEquals(read,VersionTwo.migrate(PrefsSerializer.readFrom(stored.byteInputStream())))
    }

    @Test fun moodsSurviveUndoAndExport() {
        val j=h.journal.withNote(today,"Заметка").withMood(today,Mood.Great)
        assertEquals("Заметка",j.withMood(today,null).notes[today.toString()])
        assertEquals(Mood.Great,j.withNote(today,"").moods[today.toString()])
        val withMood=h.copy(journal=j).restart(now,now,"").undoLastRestart()
        assertEquals(j,withMood.journal)
        val state=p.update(withMood).copy(appearance=Appearance(glass=true,neutral=Neutral.Black,glassTransparency=42,showGoal=false))
        val raw=Backup.encode(state).decodeToString()
        assertTrue(raw.contains("PureHUB/9"))
        assertEquals(state,Backup.decode(raw.byteInputStream(),now))
        for (bad in listOf(raw.replace("2026-12-27","2026-12-28"),raw.replace("Great","unknown"),
            raw.replace("42","142"))) assertTrue(runCatching { Backup.decode(bad.byteInputStream(),now) }.isFailure)
    }

    @Test fun thirtyIconsAndIndependentGlassSettings() {
        val glyphs=Symbol.entries.drop(1).map { h.copy(style=CounterStyle(symbol=it)).mark.svg }
        assertEquals(30,glyphs.distinct().size)
        assertEquals(5,Neutral.entries.size)
        val edit=LayoutDraft(p).copy(look=Appearance(neutral=Neutral.Silver,glassTransparency=100,showSavings=false),
            styles=mapOf(h.id to CounterStyle(symbol=Symbol.Lotus)))
        val current=p.update(h.restart(now,now,"")).configure(1,listOf(h.id),WidgetLook())
        val result=edit.applyTo(current)
        assertEquals(current.widgets,result.widgets)
        assertEquals(current.active.single().journal,result.active.single().journal)
        assertEquals(Symbol.Lotus,result.active.single().style.symbol)
        assertEquals(31,result.appearance.transparency)
        assertEquals(100,result.appearance.glassTransparency)
        assertFalse(p.appearance.showSavings)
    }

    @Test fun pauseAndAnimationBoundaries() {
        assertEquals(300L,breath(0).seconds)
        assertTrue(breath(3999).inhale)
        assertFalse(breath(4000).inhale)
        assertEquals(1f,breath(4000).scale,.001f)
        assertEquals(breath(0).scale,breath(10000).scale,.001f)
        assertEquals(1L,breath(299999).seconds)
        assertEquals(0L,breath(300000).seconds)
        assertEquals(0L,breath(500000).seconds)
    }
}
