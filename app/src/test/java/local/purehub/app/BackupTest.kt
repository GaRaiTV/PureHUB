package local.purehub.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class BackupTest {
    private val now = Instant.parse("2026-06-01T12:00:00Z")
    private val prefs = Prefs(ready=true,habits=listOf(
        Habit("alcohol",true,now.epochSecond-650*DAY,"Europe/Istanbul"),
        Habit("smoke",false,now.epochSecond-58*DAY,"Asia/Kolkata",false),
        Habit("sugar")
    ),theme=ThemeMode.Dark,daily=true,awards=true,haptic=false,minute=1200)
    private fun read(s: String) = Backup.decode(s.byteInputStream(),now)
    @Test fun roundTrip() {
        val decoded = read(Backup.encode(prefs).decodeToString())
        assertEquals(prefs,decoded)
        assertEquals(650L,decoded.active.single().fullDays(now))
        assertEquals(prefs.habits[1].start,decoded.habits[1].start)
    }
    @Test fun rejectBadInput() {
        val text = Backup.encode(prefs).decodeToString()
        for (s in listOf("", "{}",text.dropLast(1),text.replace("PureHUB/9","PureHUB/99"),
            text.replace("Asia/Kolkata","Bogus/City"),text.replace("smoke","sugar"),
            text.replace("1200","1440"),text.replace(prefs.habits[0].epoch.toString(),(now.epochSecond+10).toString()),
            text+" ".repeat(Backup.MAX_BYTES))) {
            assertTrue(runCatching { read(s) }.isFailure)
        }
    }
    @Test fun noForeignWidgetOrSchedule() {
        val old = Prefs(widgets=mapOf(44 to listOf("smoke")))
        val copy = read(Backup.encode(prefs.copy(widgets=mapOf(22 to listOf("sugar")),scheduled=1)).decodeToString())
        val result = plan(old,Backup.restore(old,copy),now,ZoneOffset.UTC,true)
        assertEquals(old.widgets,result.prefs.widgets)
        assertTrue(result.prefs.scheduled!! > now.epochSecond)
        assertTrue(result.deliveries.isEmpty())
    }
    @Test fun existingStorageRemainsReadable() = runBlocking {
        val old = """{"version":1,"ready":true,"habits":[{"id":"alcohol","enabled":true,"epoch":1704067200,"zone":"UTC","inSummary":true,"credited":{"1704067200":4}},{"id":"smoke"},{"id":"sugar"}],"widgets":{"7":["alcohol"]},"minute":585}"""
        val p = PrefsSerializer.readFrom(old.byteInputStream())
        assertEquals(1704067200L,p.rows(7).single().epoch)
        assertEquals(4,p.active.single().credited["1704067200"])
        assertEquals(585,p.minute)
    }
}
