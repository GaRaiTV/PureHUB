package local.purehub.app

import java.io.ByteArrayOutputStream
import java.time.*
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseFourteenTest {
    private val now=Instant.parse("2026-12-28T10:18:02Z")
    private val h=Habit("smoke",true,now.epochSecond-60*DAY,"Europe/Istanbul")
    private val data=Prefs(ready=true,selected=h.id).update(h)
    private val support=PersonalSupport(listOf("Спорт","Спокойствие"),"Помни о своей цели")

    @Test fun firstInstallationAndPartialReset() {
        val fresh=PrefsSerializer.defaultValue
        assertFalse(fresh.ready)
        assertTrue(fresh.active.isEmpty() && fresh.habits.all { it.epoch==null })
        assertTrue(fresh.appearance.glass && fresh.appearance.neutral==Neutral.White)
        assertEquals(Speed.Slow,fresh.appearance.speed)
        assertEquals(3,fresh.habits.map { it.style.tone }.distinct().size)
        assertTrue(fresh.haptic && !fresh.regularFeedback && !fresh.daily && !fresh.awards)
        val old=data.copy(theme=ThemeMode.Amoled,regularFeedback=true,daily=true,awards=true)
            .configure(8,listOf(h.id),newLook(WidgetFormat.Wide))
        assertEquals(old.copy(theme=ThemeMode.System,regularFeedback=false,appearance=fresh.appearance),old.standardDesign())
    }

    @Test fun compatibilityWithBuild13DoesNotRepeatMilestones()=runBlocking {
        val old=data.copy(appearance=Appearance(glass=false,showSavings=true),theme=ThemeMode.Dark,
            awards=true,countdown=Countdown("Событие",now.epochSecond-5*DAY,now.epochSecond+DAY,"UTC"))
            .update(h.copy(credited=mapOf(h.epoch.toString() to 3),scale=Scale.Weeks))
            .update(Habit("sugar",true,now.epochSecond-90*DAY,credited=mapOf((now.epochSecond-90*DAY).toString() to 4)))
            .update(Habit("alcohol",true,now.epochSecond-200*DAY))
            .add(Habit("custom-"+UUID.randomUUID(),true,now.epochSecond-900,name="Книга"))
            .add(Habit("custom-"+UUID.randomUUID(),true,now.epochSecond-500,name="Спорт"))
            .configure(31,listOf("smoke","sugar"),WidgetLook(format=WidgetFormat.Square))
            .configure(32,emptyList(),WidgetLook(format=WidgetFormat.Timer))
        val stream=ByteArrayOutputStream()
        PrefsSerializer.writeTo(old,stream)
        val json=stream.toString("UTF-8")
            .replace(""","support":{"reasons":[],"letter":""}""","")
            .replace(""","glassTone":null,"shine":18,"showCaption":false,"caption":"","showIcon":true,"showDate":true,"showDetail":true""","")
        assertFalse(json.contains("support") || json.contains("glassTone"))
        val read=PrefsSerializer.readFrom(json.byteInputStream())
        assertEquals(old,read)
        assertFalse(VersionTwo.shouldMigrate(read))
        val first=plan(read,read,now,ZoneOffset.UTC,true)
        assertEquals(5,first.prefs.active.size)
        assertEquals(old.widgets,first.prefs.widgets)
        assertEquals(old.looks,first.prefs.looks)
        assertTrue(first.deliveries.isEmpty())
        // A genuinely new milestone at the same instant must still be delivered once.
        val due=read.editHabit("sugar") { it.copy(credited=emptyMap()) }
        val live=plan(due,due,now,ZoneOffset.UTC,true)
        assertEquals("sugar",live.deliveries.single().id)
        assertTrue(plan(live.prefs,live.prefs,now,ZoneOffset.UTC,true).deliveries.isEmpty())
        assertTrue(plan(first.prefs,first.prefs,now,ZoneOffset.UTC,true).deliveries.isEmpty())
    }

    @Test fun practiceClockSurvivesPausesAndLongBackground() {
        for(min in listOf(3,5,10,15)) {
            val session=Practice(h.id,false,min*60000L,1000)
            assertEquals(60000,session.elapsed(61000))
            val paused=session.pause(61000)
            assertEquals(60000,paused.elapsed(6000000))
            val resumed=paused.resume(6000000)
            assertEquals(61500,resumed.elapsed(6001500))
            assertEquals(session.duration,resumed.elapsed(7000000))
            assertEquals(session.duration,session.finish().elapsed(2000))
            assertEquals(h.id,resumed.habitId)
        }
        val s=Practice(null,true,PAUSE_MS,500)
        assertTrue(breath(s.elapsed(501)).inhale)
        assertFalse(breath(s.elapsed(4500)).inhale)
        assertEquals(0,breath(s.elapsed(300500)).seconds)
    }

    @Test fun lettersStayWithOriginalAndCannotLeakThroughOlderFormats() {
        val modified=data.update(h.copy(support=support)).configure(12,listOf(h.id),newLook(WidgetFormat.Quote))
        val raw=Backup.encode(modified).decodeToString()
        assertTrue("PureHUB/9" in raw)
        val imported=Backup.decode(raw.byteInputStream(),now)
        assertEquals(support,imported.active.single().support)
        assertTrue(imported.habits.filter { it.id!=h.id }.all { it.support==PersonalSupport() })
        assertTrue(imported.looks.isEmpty() && imported.widgets.isEmpty())
        assertEquals(support,imported.active.single().restart(now,now,"").undoLastRestart().support)
        for(bad in listOf(raw.dropLast(2),raw.replace("PureHUB/9","PureHUB/8"),raw.replace(support.letter,"z".repeat(4001)))) {
            assertTrue(runCatching { Backup.decode(bad.byteInputStream(),now) }.isFailure)
        }
        val old=Backup.encode(data.copy(appearance=Appearance(showSavings=true))).decodeToString().replace("PureHUB/9","PureHUB/8")
        assertTrue(Backup.decode(old.byteInputStream(),now).appearance.showSavings)
    }

    @Test fun yearlyDatesAndRepeatedRestarts() {
        val start=Instant.parse("2024-02-01T04:00:00Z")
        val restart=Instant.parse("2024-02-28T22:00:00Z")
        val a=h.copy(epoch=start.epochSecond).restart(restart,now,"").restart(restart.plusSeconds(60),now,"")
        val data=MonthLog(a,LocalDate.of(2024,3,1))
        val cells=data.yearCells(2024).flatten()
        assertEquals(366,cells.map { it.first }.distinct().size)
        assertEquals(365,data.yearCells(2025).flatten().size)
        assertEquals(LocalDate.of(2024,2,29),cells.single { it.second==DayKind.Restart }.first)
        assertEquals(28,cells.count { it.second==DayKind.Success })
        assertEquals(1,cells.count { it.second==DayKind.Pending })
        assertEquals(2,data.count(LocalDate.of(2024,2,1),29).restarts)
    }

    @Test fun quoteSchedulesMidnightForTheOriginalZone() {
        val placed=data.configure(44,listOf(h.id),newLook(WidgetFormat.Quote))
        assertEquals(Instant.parse("2026-12-28T21:00:00Z"),plan(placed,placed,now,ZoneId.of("Asia/Tokyo"),false).wake)
        assertNotEquals(h.quoteIndex(now),h.quoteIndex(now.plusSeconds(DAY)))
        assertEquals(h.quoteIndex(now),h.quoteIndex(now.plusSeconds(60)))
    }

    @Test fun instanceSettingsAndCapacitySurviveResize() {
        val f=WidgetFormat.Large
        val base=newLook(f)
        val first=base.copy(caption="Один",showCaption=true)
        val sample=galleryExample(now)
        val ids=sample.sampleRows(f)
        val p=sample.configure(3,ids,first).configure(4,ids.reversed(),base.copy(shine=51))
        assertEquals(5,p.rows(3).size)
        assertTrue(WidgetSize(250,88).capacity(f,1.5f,5,true)<5)
        assertEquals(5,WidgetSize(250,255).capacity(f,1.5f,5,true))
        assertEquals(ids.reversed(),p.rows(4).map { it.id })
        assertEquals(51,p.looks[4]!!.shine)
        assertEquals(first,p.looks[3])
    }

    @Test fun cacheChangesForPublicFieldsButNeverIncludesJournalText() {
        val f=WidgetFormat.Wide
        val p=data.configure(77,listOf(h.id),newLook(f))
        fun key(state:Prefs,at:Instant=now)=state.widgetSnapshot(77,f,WidgetSize(320,160),1f,at)
        val personal=p.update(h.copy(support=support,journal=Journal(notes=mapOf("2026-12-28" to "Личное"))))
        assertEquals(key(p),key(personal))
        assertEquals(key(p),key(p,now.plusSeconds(120)))
        assertNotEquals(key(p),key(p,now.plusSeconds(DAY)))
        assertNotEquals(key(p),key(p.update(h.copy(enabled=false))))
        assertNotEquals(key(p),key(p.update(h.copy(style=CounterStyle(RingTone.Orange)))))
        assertNotEquals(key(p),key(p.configure(77,listOf(h.id),newLook(f).copy(caption="Дни"))))
        assertFalse(key(personal).toString().contains(support.letter))
        assertFalse(key(personal).toString().contains("Личное"))
    }

    @Test fun noCountersStillAllowsBreathingAndAnEvent() {
        val session=Practice(null,true,PAUSE_MS,0)
        val event=Countdown("Поездка",now.epochSecond-10,now.epochSecond+120,"UTC")
        val p=starterPrefs().copy(ready=true,countdown=event)
        assertTrue(p.active.isEmpty())
        assertEquals(300000L,session.elapsed(900000))
        val later=plan(p,p,now.plusSeconds(301),ZoneOffset.UTC,false)
        assertEquals(event,later.prefs.countdown)
        assertTrue(later.prefs.active.isEmpty())
    }
}
