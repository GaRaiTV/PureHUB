package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseSevenTest {
    private val now=Instant.parse("2026-12-26T12:00:00Z")
    private val habits=Kind.entries.map { Habit(it.id,true,now.epochSecond-DAY) }
    private val p=Prefs(ready=true,habits=habits)
    private val style=CounterStyle(RingTone.Violet,Weight.Bold,Symbol.Bolt)
    private val timer=Countdown("До отпуска",now.epochSecond+3600,now.epochSecond+DAY,"UTC")

    @Test fun upgradeFromBuildSixWithoutReset() = runBlocking {
        val json="""{"version":1,"ready":true,"habits":[{"id":"smoke","enabled":true,"epoch":1704067200,"scale":"Weeks","credited":{"1704067200":4}},{"id":"sugar"},{"id":"alcohol"}],"selected":"smoke","theme":"Dark","haptic":false,"daily":true,"minute":600,"widgets":{"5":["smoke"]},"looks":{"5":{"frost":78,"blur":19}},"countdown":{"title":"До отпуска","begin":1704067200,"end":1956528000,"zone":"UTC"},"history":[{"time":1704067200,"id":"smoke","body":"Новая награда"}],"unread":true}"""
        val old=PrefsSerializer.readFrom(json.byteInputStream())
        assertEquals(Scale.Weeks,old.active.single().scale)
        assertEquals(CounterStyle(),old.active.single().style)
        assertEquals(4,old.active.single().credited["1704067200"])
        assertEquals("До отпуска",old.countdown!!.title)
        assertEquals("smoke",old.rows(5).single().id)
        assertEquals(WidgetLook(78,null,19),old.looks[5])
        assertEquals(ThemeMode.Dark,old.theme)
        assertEquals(Appearance(),old.appearance)
        assertEquals(600,old.minute)
        assertTrue(old.unread && old.history.single().body=="Новая награда")
        val buffer=java.io.ByteArrayOutputStream()
        PrefsSerializer.writeTo(old,buffer)
        assertEquals(old,PrefsSerializer.readFrom(buffer.toByteArray().inputStream()))
    }

    @Test fun orderKeepsHiddenAndWidgetSelection() {
        val w=p.update(habits[1].copy(enabled=false)).configure(7,listOf("alcohol","sugar"),WidgetLook())
        val moved=w.reorder(listOf("sugar","alcohol"))
        assertEquals(listOf("sugar","smoke","alcohol"),moved.habits.map { it.id })
        assertEquals(listOf("alcohol","sugar"),moved.rows(7).map { it.id })
        assertEquals(w.selected,moved.selected)
        assertEquals(w,w.reorder(listOf("sugar","sugar")))
        assertEquals(w,w.reorder(listOf("smoke","sugar")))
        assertEquals(w,w.reorder(emptyList()))
    }

    @Test fun newBackupAndEarlierVersion() {
        val change=p.update(habits[1].copy(style=style)).reorder(listOf("smoke","sugar","alcohol"))
            .copy(appearance=Appearance(67,Speed.Fast,false),theme=ThemeMode.Amoled,countdown=timer)
        val json=Backup.encode(change).decodeToString()
        assertEquals(change,Backup.decode(json.byteInputStream(),now))
        val prior=Backup.encode(p.copy(countdown=timer)).decodeToString().replace("PureHUB/8","PureHUB/2")
        assertEquals(p.copy(countdown=timer),Backup.decode(prior.byteInputStream(),now))
        assertTrue(runCatching { Backup.decode(json.replace("67,","147,").byteInputStream(),now) }.isFailure)
    }

    @Test fun eachWidgetHasItsOwnCapacity() {
        val all=p.add(Habit("custom-1",true,now.epochSecond,name="Чтение"))
            .add(Habit("custom-2",true,now.epochSecond,name="Спорт"))
        val ids=all.active.map { it.id }.reversed()
        val saved=WidgetFormat.entries.fold(all) { state,f ->
            state.configure(f.ordinal,ids+ids,WidgetLook(format=f,number=155,corners=-1,transparency=123))
        }
        for (f in WidgetFormat.entries) {
            val look=saved.looks.getValue(f.ordinal)
            assertEquals(130,look.number)
            assertEquals(0,look.corners)
            assertEquals(100,look.transparency)
            assertEquals(ids.take(f.slots),saved.rows(f.ordinal).map { it.id })
        }
        assertEquals(4,saved.removeCounter("custom-1").rows(WidgetFormat.Large.ordinal).size)
    }

    @Test fun timerWidgetWithoutHabitsOrPermission() {
        val state=Prefs(ready=true,countdown=timer).configure(8,emptyList(),WidgetLook(format=WidgetFormat.Timer))
        fun wake(at: Instant)=plan(state,state,at,ZoneOffset.UTC,false)
        assertEquals(Instant.ofEpochSecond(timer.begin),wake(now).wake)
        assertEquals(Instant.ofEpochSecond(timer.end),wake(now.plusSeconds(3600)).wake)
        assertNull(wake(now.plusSeconds(DAY)).wake)
        assertTrue(wake(now.plusSeconds(DAY)).deliveries.isEmpty())
    }
}
