package local.purehub.app

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseFifteenTest {
    private val now=Instant.parse("2026-12-29T15:30:00Z")
    private fun FramePolicy.window(late:Int,ms:Long) {
        repeat(60) { record(if(it<late) 17 else 16,16,ms) }
    }

    @Test fun deadlinesRespectHardwareAndVariableRefresh() {
        assertEquals(13L,frameBudgetNs(13,120f))
        assertEquals(16666666L,frameBudgetNs(-1,60f))
        assertEquals(11111111L,frameBudgetNs(-1,90f))
        assertEquals(8333333L,frameBudgetNs(0,120f))
        assertEquals(0L,frameBudgetNs(0,Float.NaN))
        val policy=FramePolicy()
        repeat(120) { policy.record(10_000_000,frameBudgetNs(-1,60f),0) }
        assertEquals(DrawCost.Full,policy.cost)
        policy.resetWindow()
        repeat(120) { policy.record(10_000_000,frameBudgetNs(-1,120f),0) }
        assertEquals(DrawCost.Light,policy.cost)
    }

    @Test fun skipInvalidFramesAndSingleStalls() {
        val p=FramePolicy()
        repeat(500) { p.record(0,16,100);p.record(70,0,100) }
        p.window(50,100)
        p.window(6,200)
        p.window(7,300)
        assertEquals(DrawCost.Full,p.cost)
        p.window(7,400)
        assertEquals(DrawCost.Light,p.cost)
    }

    @Test fun tabChangesDoNotJoinPartialWindows() {
        val p=FramePolicy()
        p.window(60,200)
        repeat(59) { p.record(100,16,300) }
        p.resetWindow()
        p.window(60,400)
        p.record(20,16,500)
        assertEquals(DrawCost.Full,p.cost)
    }

    @Test fun completeWindowsSurviveOrdinaryTabChanges() {
        val p=FramePolicy()
        repeat(2) {
            p.window(7,it*2000L)
            repeat(30) { p.record(1,16,it.toLong()) }
            p.discardPartial()
        }
        assertEquals(DrawCost.Light,p.cost)
    }

    @Test fun compareVisibleWidgetsInsteadOfClockMinutes() {
        val h=Habit("smoke",true,now.epochSecond-7*DAY+10,scale=Scale.Weeks)
        val time=Countdown("Trip",now.epochSecond-10000,now.epochSecond+40*DAY+500,"UTC")
        val data=Prefs(ready=true,habits=listOf(h),countdown=time)
        fun frame(f:WidgetFormat,t:Long,p:Prefs=data)=
            p.widgetSnapshot(2,f,f.normalSize(),1f,now.plusSeconds(t))
        val before=frame(WidgetFormat.Ring,0)
        val after=frame(WidgetFormat.Ring,10)
        assertEquals(0L,before.ringCount)
        assertEquals(1L,after.ringCount)
        assertEquals(0,after.ringArc)
        assertEquals(frame(WidgetFormat.Timer,0),frame(WidgetFormat.Timer,60))
        val short=data.copy(countdown=time.copy(begin=now.epochSecond,end=now.epochSecond+180))
        assertNotEquals(frame(WidgetFormat.Timer,0,short),frame(WidgetFormat.Timer,10,short))
        assertNotEquals(frame(WidgetFormat.Timer,179,short),frame(WidgetFormat.Timer,180,short))
    }

    @Test fun recoverGraduallyAndNeverOnIdleTimeAlone() {
        val p=FramePolicy()
        repeat(2) { p.window(7,0) }
        repeat(5) { p.window(1,9999) }
        assertEquals(DrawCost.Light,p.cost)
        repeat(2) { p.window(7,10000) }
        assertEquals(DrawCost.Flat,p.cost)
        repeat(6) { p.window(2,21000) }
        repeat(4) { p.window(1,600000) }
        assertEquals(DrawCost.Flat,p.cost)
        p.window(0,600001)
        assertEquals(DrawCost.Light,p.cost)
        repeat(5) { p.window(0,600002) }
        assertEquals(DrawCost.Light,p.cost)
        p.window(0,610001)
        assertEquals(DrawCost.Full,p.cost)
    }

    @Test fun deviceLimitsOverrideRecovery() {
        assertEquals(DrawCost.Full,budgetFloor(true,true,false,false,true))
        assertEquals(DrawCost.Light,budgetFloor(true,true,true,false,true))
        assertEquals(DrawCost.Light,budgetFloor(true,true,false,true,true))
        assertEquals(DrawCost.Light,budgetFloor(false,true,false,false,true))
        assertEquals(DrawCost.Light,budgetFloor(true,false,false,false,true))
        assertEquals(DrawCost.Flat,budgetFloor(true,true,false,false,false))
        val p=FramePolicy()
        p.constrain(DrawCost.Light,0)
        p.pressure(1000)
        repeat(10) { p.window(0,30000) }
        assertEquals(DrawCost.Light,p.cost)
        p.constrain(DrawCost.Full,40000)
        repeat(5) { p.window(0,50000) }
        assertEquals(DrawCost.Full,p.cost)
    }

    @Test fun measuredButtonsRespectExactFit() {
        assertNull(splitFraction(280,140,141))
        assertEquals(.5f,splitFraction(280,140,140)!!,.0001f)
        assertEquals(.4f,splitFraction(300,100,160)!!,.0001f)
        assertNull(splitFraction(0,0,0))
    }

    @Test fun nextTickAtBoundaryForAllVisibleCounters() {
        val h=Habit("smoke",true,now.epochSecond-DAY+23)
        val h2=Habit("alcohol",true,now.epochSecond-5*DAY+4)
        assertEquals(now.plusSeconds(4),nextSummary(now,listOf(h,h2),ZoneOffset.UTC,false))
        assertEquals(now.plusSeconds(23),nextSummary(now,listOf(h,h2.copy(enabled=false)),ZoneOffset.UTC,false))
        assertEquals(now.plusSeconds(23),nextSummary(now.plusSeconds(4),listOf(h,h2),ZoneOffset.UTC,false))
        assertEquals(Instant.parse("2026-12-29T21:00:00Z"),
            nextSummary(now,listOf(h.copy(epoch=now.epochSecond,zone="Europe/Istanbul")),ZoneOffset.UTC,false))
    }

    @Test fun localMidnightOnShortAndLongDays() {
        val zone=ZoneId.of("Europe/Berlin")
        val spring=Instant.parse("2026-03-28T23:00:00Z")
        val autumn=Instant.parse("2026-10-24T22:00:00Z")
        assertEquals(spring.plusSeconds(23*3600),nextSummary(spring,emptyList(),zone,false))
        assertEquals(autumn.plusSeconds(25*3600),nextSummary(autumn,emptyList(),zone,false))
    }

    @Test fun awardFollowsLocalAnniversaryAcrossDST() {
        val origin=Instant.parse("2025-03-29T08:00:00Z")
        val h=Habit("smoke",true,origin.epochSecond,"Europe/Berlin")
        val before=h.start.plusYears(1).toInstant().minusSeconds(12)
        assertEquals(before.plusSeconds(12),nextSummary(before,listOf(h),ZoneOffset.UTC,true))
    }

    @Test fun existingInstallIgnoresOnlyOldEffectFlag()=runBlocking {
        val base=starterPrefs().copy(ready=true,selected="smoke",theme=ThemeMode.Amoled)
            .update(Habit("smoke",true,now.epochSecond-DAY,"Europe/Istanbul",
                support=PersonalSupport(listOf("test"),"hello")))
            .configure(9,listOf("smoke"),newLook(WidgetFormat.Ring))
        for (flag in listOf(false,true)) {
            val raw=base.copy(appearance=base.appearance.copy(reducedEffects=flag))
            val out=ByteArrayOutputStream()
            PrefsSerializer.writeTo(raw,out)
            val prefs=PrefsSerializer.readFrom(out.toByteArray().inputStream())
            assertEquals(base,prefs)
            val copy=Backup.encode(raw).decodeToString()
            assertFalse(copy.contains("reducedEffects"))
            val legacy=copy.replace("\"appearance\":{","\"appearance\":{\"reducedEffects\":$flag,")
            assertTrue(legacy.contains("reducedEffects"))
            val decoded=Backup.decode(legacy.byteInputStream(),now)
            assertEquals(base,Backup.restore(base,decoded))
            assertEquals(base,Backup.restore(base,Backup.decode(Backup.encode(decoded).inputStream(),now)))
        }
    }

    @Test fun compatibleAllOldExportFormats() {
        val base=starterPrefs().copy(ready=true,selected="smoke").update(Habit("smoke",true,1234L))
        for(i in 1..9) {
            val bytes=Backup.encode(base).decodeToString()
                .replace("PureHUB/9","PureHUB/$i").replace("\"appearance\":{","\"appearance\":{\"reducedEffects\":true,")
            val read=Backup.decode(bytes.byteInputStream(),now)
            assertEquals(base.appearance,read.appearance)
            assertEquals(1234L,read.active.single().epoch)
        }
    }
}
