package local.purehub.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseTenTest {
    private val now=Instant.parse("2026-12-27T12:00:00Z")
    private val previous=Habit("smoke",true,now.epochSecond-92*DAY,zone="Europe/Istanbul",scale=Scale.Months,
        alerts=AlertOptions(reminder=true,minute=731),journal=Journal(target=120))
    private val prefs=Prefs(ready=true,selected=previous.id,appearance=Appearance(53,Speed.Slow,false))
        .update(previous)

    @Test fun buildNineDataRetainsScalesGoalsAndAlerts() {
        val old=prefs.update(previous.restart(now.minusSeconds(8*DAY),now,"Событие"))
        val input=Backup.encode(old).decodeToString().replace("PureHUB/9","PureHUB/5")
        val restored=Backup.decode(input.byteInputStream(),now)
        assertEquals(old,restored)
        assertFalse(restored.appearance.glass)
        assertEquals("",restored.active.single().journal.runs.single().comment)
        assertEquals(731,restored.active.single().alerts.minute)
    }

    @Test fun lookAndCommentSurviveRestoreAndUndo() {
        val look=Appearance(47,Speed.Fast,true,true,33,75,RingTone.Mint,true)
        val h=previous.restart(now.minusSeconds(4*DAY),now,"  тест  ","  Строка 1\nСтрока 2  ")
        val p=prefs.update(h).copy(appearance=look)
        val restored=Backup.decode(Backup.encode(p).inputStream(),now)
        // 1.1.1 retires only the manual effect override, never the chosen style.
        assertEquals(look.copy(reducedEffects=false),restored.appearance)
        assertEquals("Строка 1\nСтрока 2",restored.active.single().journal.runs.last().comment)
        assertEquals(previous,restored.active.single().undoLastRestart())
        assertEquals(previous,previous.restart(now,now,"","X".repeat(NOTE_LIMIT+1)))
        assertEquals(previous,previous.restart(now.plusSeconds(1),now,"",""))
    }

    @Test fun malformedGlassSettingsAndCommentsAreRejected() {
        fun rejected(p:Prefs) {
            assertTrue(runCatching { Backup.decode(Backup.encode(p).inputStream(),now) }.isFailure)
        }
        for (bad in listOf(Appearance(shine=101),Appearance(frost= -1),Appearance(transparency=101))) {
            rejected(prefs.copy(appearance=bad))
        }
        val h=previous.restart(now.minusSeconds(60),now,"","OK")
        rejected(prefs.update(h.copy(journal=h.journal.copy(
            runs=listOf(h.journal.runs.single().copy(comment="a".repeat(NOTE_LIMIT+1)))))))
    }

    @Test fun routingAndContacts() {
        assertEquals(listOf(Tab.Home,Tab.Calendar,Tab.Support,Tab.Settings),Tab.entries.toList())
        assertEquals("purehub.app@gmail.com",CONTACT)
        assertEquals("BNB Smart Chain",TIP_NETWORK)
        assertEquals("0x8af434C1d2483b71D53b63a5190B350fc3690F85",TIP_ADDRESS)
    }

    @Test fun existingInstallationKeepsWidgetsAndHistory() = kotlinx.coroutines.runBlocking {
        val existing="""{"version":1,"ready":true,"habits":[
            {"id":"alcohol"},{"id":"smoke","enabled":true,"epoch":1761000000,
            "scale":"Years","journal":{"runs":[{"begin":1750000000,"end":1761000000,"reason":"Запись"}]},
            "alerts":{"reminder":true,"minute":530}},{"id":"sugar"}],
            "selected":"smoke","theme":"Amoled","widgets":{"6":["smoke"]},
            "history":[{"time":1761000000,"id":"smoke","body":"Проверка"}],
            "appearance":{"transparency":59,"speed":"Slow","motivation":false}}"""
        val state=PrefsSerializer.readFrom(existing.byteInputStream())
        assertEquals("smoke",state.selected)
        assertEquals(Scale.Years,state.active.single().scale)
        assertEquals(530,state.active.single().alerts.minute)
        assertEquals("smoke",state.rows(6).single().id)
        assertEquals("Проверка",state.history.single().body)
        assertEquals(Appearance(59,Speed.Slow,false),state.appearance)
        assertEquals("",state.active.single().journal.runs.single().comment)
        val withComment=state.editHabit("smoke") { it.restart(now,now,"Запись","Комментарий") }
            .copy(appearance=state.appearance.copy(glass=true))
        val buffer=java.io.ByteArrayOutputStream()
        PrefsSerializer.writeTo(withComment,buffer)
        assertEquals(withComment,PrefsSerializer.readFrom(buffer.toByteArray().inputStream()))
    }
}
