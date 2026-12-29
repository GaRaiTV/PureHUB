package local.purehub.app

import android.view.HapticFeedbackConstants
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseThirteenTest {
    private val now=Instant.parse("2026-12-28T10:00:00Z")
    private val h=Habit("smoke",true,now.epochSecond-60*DAY,zone="UTC",
        journal=Journal(saving=Saving(20000,MoneyUnit.RUB),target=90))
    private val base=Prefs(ready=true,selected=h.id).update(h)

    @Test fun twelveIndependentShadesAndClassic() {
        val classic=Appearance(transparency=23)
        val presets=RingTone.entries.map { classic.selectShade(it) } +
            Neutral.entries.map { classic.selectShade(neutralColor=it) }
        assertEquals(12,presets.map { it.shadeKey }.distinct().size)
        assertEquals(12,presets.map { it.currentGlass }.distinct().size)
        assertTrue(presets.all { it.valid() && it.glass && it.preset==it.currentGlass })
        assertEquals(GlassProfile(70,75,35,65),Neutral.White.preset)
        assertEquals(GlassProfile(45,55,50,50),Neutral.Milk.preset)
        assertEquals(GlassProfile(60,85,45,60),Neutral.Silver.preset)
        assertEquals(GlassProfile(55,40,60,55),Neutral.Graphite.preset)
        assertEquals(GlassProfile(35,25,70,40),Neutral.Black.preset)
        var a=classic
        presets.forEachIndexed { i,p ->
            a=a.selectShade(p.tint,p.neutral).copy(shine=i,glassTransparency=i+10,frost=i+20,transparency=i+30)
        }
        a=a.switchStyle(false)
        assertEquals(23,a.transparency)
        presets.forEachIndexed { i,p ->
            a=a.selectShade(p.tint,p.neutral)
            assertEquals(GlassProfile(i+10,i,i+20,i+30),a.currentGlass)
        }
        assertEquals(Neutral.Black.preset,a.restoreShade().currentGlass)
        assertEquals(0,a.restoreShade().selectShade(RingTone.Lime).shine)
        assertEquals(23,a.switchStyle(false).transparency)
    }

    @Test fun resetTouchesNoJournalOrVisibilitySetting() {
        val changed=base.copy(appearance=Appearance(showSavings=true,showGoal=false,motivation=false)
            .switchStyle(true).copy(shine=1).selectShade(neutralColor=Neutral.Milk),regularFeedback=true)
        val draft=LayoutDraft(changed)
        val applied=draft.copy(look=draft.look.resetDesign()).applyTo(changed)
        assertEquals(changed.copy(appearance=Appearance(showSavings=true,showGoal=false,motivation=false)),applied)
    }

    @Test fun migrationAndBackupKeepRatesAndGlass()=runBlocking {
        val prior=base.copy(version=1,appearance=Appearance(glass=true,neutral=Neutral.White,showSavings=true,
            glassTransparency=66,shine=69,frost=26,transparency=65))
        val out=ByteArrayOutputStream()
        PrefsSerializer.writeTo(prior,out)
        val before=PrefsSerializer.readFrom(out.toByteArray().inputStream())
        assertTrue(VersionTwo.shouldMigrate(before))
        val after=VersionTwo.migrate(before)
        assertFalse(VersionTwo.shouldMigrate(after))
        assertEquals(prior.copy(version=2,appearance=prior.appearance.copy(showSavings=false)),after)
        assertEquals(prior.appearance.currentGlass,after.appearance.selectShade(RingTone.Mint)
            .selectShade(neutralColor=Neutral.White).currentGlass)
        val oldFile=Backup.encode(prior).decodeToString().replace("PureHUB/9","PureHUB/7")
        assertEquals(after,Backup.decode(oldFile.byteInputStream(),now))
        val optIn=after.copy(appearance=after.appearance.selectShade(RingTone.Mint).copy(showSavings=true))
        for(mode in Feedback.entries) {
            val original=optIn.withFeedback(mode)
            assertEquals(original,Backup.decode(Backup.encode(original).inputStream(),now))
            assertFalse(VersionTwo.shouldMigrate(original))
        }
        assertEquals(Feedback.Light,Prefs().feedback)
        assertEquals(Feedback.Off,Prefs(haptic=false).feedback)
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY,touchEffect(true))
    }

    @Test fun invalidProfilesCannotBeImported() {
        val blue=RingTone.Sky.preset
        val bad=listOf(Appearance(classicPanel=-1),Appearance(profiles=mapOf("invalid" to blue)),
            Appearance(profiles=mapOf("Sky" to blue.copy(panel=101))))
        for(appearance in bad) {
            val bytes=Backup.encode(base.copy(appearance=appearance))
            assertTrue(runCatching {Backup.decode(bytes.inputStream(),now)}.isFailure)
        }
    }

    @Test fun multipleStreaksAndCurrencies() {
        val run=h.restart(now.minusSeconds(12*DAY+200),now,"")
        val other=Habit("sugar",true,now.epochSecond-3*DAY,zone="UTC",journal=Journal(Saving(1050,MoneyUnit.RUB)))
        val usd=other.copy(id="alcohol",journal=Journal(Saving(390,MoneyUnit.USD)))
        assertEquals(59L,run.streaks(now).total)
        assertEquals(27L,run.paidDays(YearMonth.of(2026,12),now))
        assertEquals(59L,run.yearly(2026,now).sumOf { it.full })
        assertEquals(mapOf(MoneyUnit.RUB to 1183150L,MoneyUnit.USD to 1170L),
            listOf(run,other,usd,other.copy(enabled=false)).totalSavings(now))
    }

    @Test fun oldAuthenticationCannotReopenAfterDeviceLock() {
        val s=UnlockSession()
        val old=s.epoch
        assertTrue(s.grant(old))
        assertTrue(s.unlocked)
        s.revoke()
        assertFalse(s.grant(old))
        assertFalse(s.unlocked)
        assertTrue(s.grant(s.epoch))
        assertFalse(UnlockSession().unlocked)
    }
}
