package local.purehub.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InterfaceTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<HubApp>()
    private val zone = ZoneId.of("Europe/Istanbul")
    private val instant = Instant.parse("2026-12-26T06:41:08Z")
    private val oldZone = TimeZone.getDefault()
    private fun state() = runBlocking { app.store.data.first() }

    @Before fun reset() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        app.clock = Clock.fixed(instant, zone)
        runBlocking { app.store.updateData { Prefs() } }
    }
    @After fun clean() { TimeZone.setDefault(oldZone) }

    private fun waitFor(label: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun tap(label: String) = ui.onNodeWithText(label).performClick()
    private fun render(name: String, view: View) {
        val folder = System.getProperty("purehub.screens") ?: return
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }
    private fun shot(scenario: ActivityScenario<MainActivity>, name: String) {
        ui.waitForIdle()
        scenario.onActivity { render(name, it.window.decorView) }
    }
    private fun start(): ActivityScenario<MainActivity> {
        val activity = ActivityScenario.launch(MainActivity::class.java)
        waitFor("Начать отсчёт")
        shot(activity, "start")
        tap("Начать отсчёт")
        waitFor("650")
        return activity
    }

    @Test fun countersNavigationAndPersistence() {
        start().use { activity ->
            ui.onNodeWithText("650", useUnmergedTree = true).assertExists()
            shot(activity, "home")
            tap("2 года трезвости")
            waitFor("Полученные награды")
            ui.onNodeWithText("89%").assertExists()
            shot(activity, "awards")
            tap("Настройки")
            waitFor("Виброотклик")
            shot(activity, "settings")
            tap("Тема")
            tap("Тёмная")
            ui.waitUntil(8000) { state().theme == ThemeMode.Dark }
            shot(activity, "dark-settings")
            tap("Главная")
            waitFor("650")
            ui.onNodeWithText("650", useUnmergedTree = true).performTouchInput { swipeLeft() }
            ui.waitUntil(8000) { state().selected == "smoke" }
            waitFor("58")
            shot(activity, "smoke")
            activity.recreate()
            waitFor("58")
            assertEquals(ThemeMode.Dark, state().theme)
            tap("90 дней без сигарет")
            waitFor("Полученные награды")
            shot(activity, "dark-awards")
            tap("Настройки")
            ui.onNodeWithContentDescription("Счётчик — Курение").performClick()
            ui.onNodeWithContentDescription("Счётчик — Алкоголь").performClick()
            ui.waitUntil(8000) { state().active.isEmpty() }
            tap("Главная")
            waitFor("Выберите счётчик")
            tap("В настройки")
            ui.onNodeWithContentDescription("Счётчик — Алкоголь").performClick()
            ui.waitUntil(8000) { state().active.size == 1 }
            tap("Главная")
            waitFor("650")
            tap("С 16 марта 2025")
            waitFor("Дата и время")
            tap("Отмена")
            waitFor("650")
            ui.onNodeWithContentDescription("Настройки уведомлений").performClick()
            waitFor("Включать в сводку")
            shot(activity, "notifications")
            tap("Ежедневная сводка")
            tap("Отмена")
            assertFalse(state().daily)
        }
    }

    @Test fun widgetsAndIcon() {
        val prefs = Prefs(ready = true, habits = listOf(
            Habit("alcohol", true, Instant.parse("2025-03-15T21:00:00Z").epochSecond, zone.id),
            Habit("smoke", true, Instant.parse("2026-10-28T21:00:00Z").epochSecond, zone.id)),
            widgets = mapOf(1 to listOf("alcohol","smoke"), 2 to listOf("smoke")))
        val parent = FrameLayout(app)
        for (wide in listOf(true, false)) for (id in listOf(1, 2)) {
            val view = app.widgetViews(prefs, id, wide, instant).apply(app, parent)
            val w = if (wide) 990 else 468
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(426, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, 426)
            assertEquals(if (id == 1) "650 дней" else "58 дней", view.findViewById<TextView>(R.id.days1).text.toString())
            assertEquals(if (id == 1) View.VISIBLE else View.GONE, view.findViewById<View>(R.id.row2).visibility)
            assertEquals(wide, view.findViewById<TextView>(R.id.date1) != null)
            render("widget-$wide-$id", view)
        }
        val icon = app.getDrawable(R.mipmap.purehub)
        assertTrue(icon is AdaptiveIconDrawable)
        val display = android.widget.ImageView(app)
        display.setImageDrawable(icon)
        display.layout(0, 0, 384, 384)
        render("icon", display)
    }

    @Test @Config(qualifiers = "ru-rRU-w320dp-h568dp-xhdpi")
    fun largerFontAndShortScreen() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.6f)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                waitFor("Начать отсчёт")
                ui.onNodeWithText("Начать отсчёт").performScrollTo().assertIsDisplayed().performClick()
                waitFor("650")
                shot(activity,"compact-home")
                tap("Настройки")
                waitFor("Виброотклик")
                ui.onNodeWithText("Виброотклик").performScrollTo().assertIsDisplayed()
                shot(activity,"compact-settings")
                ui.onNodeWithContentDescription("Счётчик — Сладкое").performScrollTo().performClick()
                waitFor("Сохранить")
                ui.onNodeWithText("Сохранить").performScrollTo().assertIsDisplayed().performClick()
                ui.waitUntil(8000) { state().active.size == 3 }
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun futureDatesRejectedAndCorrectionSaved() {
        app.clock = Clock.fixed(Instant.parse("2026-10-01T06:00:00Z"), zone)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            waitFor("Начать отсчёт")
            tap("Начать отсчёт")
            waitFor("Старт в будущем. Выбери прошедшую дату и время.")
            assertFalse(state().ready)
            app.clock = Clock.fixed(instant, zone)
            activity.recreate()
            waitFor("Начать отсчёт")
            tap("Начать отсчёт")
            waitFor("650")
            tap("С 16 марта 2025")
            waitFor("Сохранить")
            tap("Время")
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog
            dialog.updateTime(10, 45)
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            waitFor("10:45")
            tap("Сохранить")
            waitFor("649")
            assertEquals(10, state().active.first().start.hour)
        }
    }

    @Test fun deliveryWithDeniedThenGrantedPermission() {
        val manager = app.getSystemService(NotificationManager::class.java)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val h = Habit("smoke", true, Instant.parse("2026-10-28T21:00:00Z").epochSecond, zone.id)
        runBlocking { app.sync { Prefs(ready = true, habits = listOf(h), daily = true, awards = true) } }
        assertNull(state().scheduled)
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(58L,state().active.first().fullDays(instant))
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { app.sync() }
        val due = Instant.parse("2026-12-27T06:00:00Z")
        assertEquals(due.epochSecond,state().scheduled)
        assertEquals(due.toEpochMilli(), alarms.scheduledAlarms.single().triggerAtMs)
        app.clock = Clock.fixed(due, zone)
        runBlocking { app.sync(); app.sync() }
        assertEquals(1,manager.activeNotifications.size)
        val extras = manager.activeNotifications.single().notification.extras
        assertEquals("Без сигарет — 59 дней", extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString())
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        runBlocking { app.sync() }
        assertEquals(Instant.parse("2026-12-28T03:30:00Z").toEpochMilli(), alarms.scheduledAlarms.single().triggerAtMs)
    }

    @Test fun configureTwoWidgetsAndOpenSecondHabit() {
        start().close()
        val manager = shadowOf(android.appwidget.AppWidgetManager.getInstance(app))
        val wide = 41
        val square = 42
        fun configure(id: Int, providerClass: Class<*>, unchecked: String) {
            manager.addBoundWidget(id, android.appwidget.AppWidgetProviderInfo().apply {
                provider = android.content.ComponentName(app, providerClass)
            })
            val launch = android.content.Intent(app, MainActivity::class.java).apply {
                action = android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ActivityScenario.launch<MainActivity>(launch).use { screen ->
                waitFor("Счётчики виджета")
                tap(unchecked)
                if (id == square) shot(screen,"configure")
                tap("Сохранить")
                ui.waitUntil(8000) { state().widgets[id]?.size == 1 }
            }
        }
        configure(wide, Wide::class.java, "Без сигарет")
        configure(square, Square::class.java, "Без алкоголя")
        runBlocking { app.sync() }
        assertEquals(listOf("alcohol"),state().widgets[wide])
        assertEquals(listOf("smoke"),state().widgets[square])
        val wideView = manager.getViewFor(wide)
        assertEquals("650 дней",wideView.findViewById<TextView>(R.id.days1).text.toString())
        val squareView = manager.getViewFor(square)
        assertEquals("58 дней",squareView.findViewById<TextView>(R.id.days1).text.toString())
        assertTrue(squareView.findViewById<View>(R.id.row1).performClick())
        val click = shadowOf(app).peekNextStartedActivity()
        assertEquals("smoke",click.getStringExtra(HABIT))
        ActivityScenario.launch<MainActivity>(click.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)).use {
            waitFor("58")
            ui.waitUntil(8000) { state().selected == "smoke" }
        }
    }

    @Test fun rebootAndPackageUpdateRearmWithoutReplay() {
        val notification = app.getSystemService(NotificationManager::class.java)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val a = Habit("alcohol", true, Instant.parse("2025-03-15T21:00:00Z").epochSecond, zone.id)
        val b = Habit("smoke", true, Instant.parse("2026-10-28T21:00:00Z").epochSecond, zone.id, inSummary = false)
        runBlocking {
            app.sync { Prefs(ready = true, habits = listOf(a,b), theme = ThemeMode.Dark, daily = true, awards = true) }
        }
        assertTrue(notification.activeNotifications.isEmpty())
        val persisted = state()
        val receiver = Wake()
        for (event in listOf(android.content.Intent.ACTION_BOOT_COMPLETED, android.content.Intent.ACTION_MY_PACKAGE_REPLACED)) {
            app.schedule(null)
            assertTrue(alarms.scheduledAlarms.isEmpty())
            receiver.onReceive(app, android.content.Intent(event))
            ui.waitUntil(6000) { alarms.scheduledAlarms.size == 1 }
            assertEquals(persisted, state())
            assertEquals(persisted.scheduled!! * 1000, alarms.scheduledAlarms.single().triggerAtMs)
        }
        app.clock = Clock.fixed(Instant.ofEpochSecond(persisted.scheduled!!),zone)
        runBlocking { app.sync() }
        val extras = notification.activeNotifications.single().notification.extras
        assertEquals("Без алкоголя — 651 день", extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString())
        notification.cancelAll()
        receiver.onReceive(app, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))
        runBlocking { app.sync() }
        assertTrue(notification.activeNotifications.isEmpty())
    }
}
