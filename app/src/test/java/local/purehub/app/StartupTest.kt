package local.purehub.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w400dp-h860dp-xxhdpi")
class StartupTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun noPersonalDefaults() {
        val app = ApplicationProvider.getApplicationContext<HubApp>()
        val date = LocalDate.of(2030,1,1)
        val zone = ZoneId.systemDefault()
        app.clock = Clock.fixed(date.atTime(12,0).atZone(zone).toInstant(), zone)
        runBlocking { app.store.updateData { Prefs() } }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitUntil(10000) { ui.onAllNodesWithText("Начать отсчёт").fetchSemanticsNodes().isNotEmpty() }
            ui.onAllNodesWithText(date.readable(),useUnmergedTree=true).assertCountEquals(2)
            ui.onNodeWithText("Начать отсчёт").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Настройки").fetchSemanticsNodes().isNotEmpty() }
            val state = runBlocking { app.store.data.first() }
            Assert.assertEquals(2,state.active.size)
            Assert.assertTrue(state.active.all { h -> h.fullDays(app.clock.instant()) == 0L })
            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Политика конфиденциальности").performScrollTo().performClick()
            ui.onNodeWithText("Конфиденциальность").assertExists()
        }
    }

    @Test
    @Config(qualifiers = "ru-rRU-w412dp-h800dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun exampleScreens() {
        val app = ApplicationProvider.getApplicationContext<HubApp>()
        val zone = ZoneId.of("UTC")
        app.clock = Clock.fixed(Instant.parse("2024-06-01T08:30:00Z"), zone)
        val now = app.clock.instant().epochSecond
        val a = Habit("alcohol", true, now - 400*DAY - 30600)
        val b = Habit("smoke", true, now - 42*DAY - 30600)
        runBlocking { app.store.updateData { Prefs(ready=true,habits=listOf(a,b,Habit("sugar")),theme=ThemeMode.Light) } }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            fun snap(label: String, name: String) {
                ui.waitUntil(10000) { ui.onAllNodesWithText(label,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
                ui.waitForIdle()
                val folder = System.getProperty("purehub.screens") ?: "build/play-screens"
                java.io.File(folder).mkdirs()
                screen.onActivity {
                    val view = it.window.decorView
                    val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                    view.draw(android.graphics.Canvas(bitmap))
                    java.io.File(folder, "$name.png").outputStream().use { stream ->
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream)
                    }
                    bitmap.recycle()
                }
            }
            snap("400","01-home")
            ui.onNodeWithText("Награды").performClick()
            snap("Полученные награды","02-awards")
            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Тема").performClick()
            ui.onNodeWithText("Тёмная").performClick()
            ui.waitUntil(8000) { runBlocking { app.store.data.first() }.theme==ThemeMode.Dark }
            snap("Виброотклик","03-settings")
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("400",useUnmergedTree=true).performTouchInput { swipeLeft() }
            snap("42","04-dark")
        }
    }
}
