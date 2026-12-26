package local.purehub.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
            ui.onNodeWithText("Восстановить из файла").assertExists()
            ui.onNodeWithText("Начать отсчёт").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Настройки").fetchSemanticsNodes().isNotEmpty() }
            val state = runBlocking { app.store.data.first() }
            Assert.assertEquals(2,state.active.size)
            Assert.assertTrue(state.active.all { h -> h.fullDays(app.clock.instant()) == 0L })
            ui.onNodeWithText("Настройки").performClick()
            // Scroll to the end, beyond the floating navigation overlay.
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Сохранить копию").assertIsDisplayed().performClick()
            ui.onNodeWithText("Сохранить копию?").assertIsDisplayed()
            ui.onNodeWithText("Отмена").performClick()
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
        val a = Habit("alcohol", true, now - 650*DAY - 30600)
        val b = Habit("smoke", true, now - 58*DAY - 30600)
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
            snap("650","01-home")
            ui.onNodeWithText("Награды").performClick()
            snap("Полученные награды","02-awards")
            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Тема").performClick()
            ui.onNodeWithText("Тёмная").performClick()
            ui.waitUntil(8000) { runBlocking { app.store.data.first() }.theme==ThemeMode.Dark }
            snap("Виброотклик","03-settings")
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("650",useUnmergedTree=true).performTouchInput { swipeLeft() }
            snap("58","04-dark")
        }
    }

    private fun render(name: String, view: android.view.View, w: Int, h: Int) {
        fun exact(n: Int) = android.view.View.MeasureSpec.makeMeasureSpec(n, android.view.View.MeasureSpec.EXACTLY)
        view.measure(exact(w), exact(h))
        view.layout(0,0,w,h)
        val folder = java.io.File(System.getProperty("purehub.screens") ?: "build/play-screens")
        folder.mkdirs()
        val bitmap = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        folder.resolve("$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun widgetsAndIcon() {
        val app = ApplicationProvider.getApplicationContext<HubApp>()
        val instant = Instant.parse("2024-06-01T08:30:00Z")
        val prefs = Prefs(ready=true, habits=listOf(Habit("smoke",true,instant.epochSecond-58*DAY)))
        for (wide in listOf(true,false)) {
            val v = app.widgetViews(prefs,1,wide,instant).apply(app,android.widget.FrameLayout(app))
            render(if(wide) "wide" else "square",v,if(wide) 990 else 460,550)
            val days = v.findViewById<android.widget.TextView>(R.id.days1)
            Assert.assertEquals(if(wide) "58 дней" else "58", days.text.toString())
            Assert.assertEquals(1,days.lineCount)
        }
        for ((name,id) in listOf("icon" to R.mipmap.purehub,"status" to R.drawable.ic_notify)) {
            val v = android.widget.ImageView(app)
            v.scaleType = android.widget.ImageView.ScaleType.FIT_XY
            v.setImageResource(id)
            render(name,v,384,384)
        }
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun scaledCounters() {
        val app = ApplicationProvider.getApplicationContext<HubApp>()
        val now = Instant.parse("2024-06-01T08:30:00Z")
        app.clock = Clock.fixed(now, ZoneOffset.UTC)
        org.robolectric.RuntimeEnvironment.setFontScale(1.4f)
        try {
            fun setDays(days: Int) {
                val h = Habit("sugar",true,now.epochSecond-days*DAY-30600)
                runBlocking { app.store.updateData { Prefs(ready=true,habits=listOf(h),selected=h.id) } }
            }
            setDays(0)
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                for (days in listOf(0,58,650,1000)) {
                    setDays(days)
                    ui.waitUntil(10000) { ui.onAllNodesWithText(days.toString(),useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
                    ui.onNodeWithText(days.toString(),useUnmergedTree=true).assertIsDisplayed()
                    ui.waitForIdle()
                    screen.onActivity {
                        val v = it.window.decorView
                        render("scaled-$days",v,v.width,v.height)
                    }
                }
            }
        } finally {
            org.robolectric.RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun demo(t: Instant) = Prefs(ready=true,theme=ThemeMode.Light,habits=listOf(
        Habit("alcohol",true,t.epochSecond-650*DAY-3600),
        Habit("smoke",true,t.epochSecond-58*DAY-3600),
        Habit("sugar",true,t.epochSecond-DAY-3600)))

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun threeRowWidgets() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2024-06-01T08:30:00Z")
        val p=demo(t)
        val parent=android.widget.FrameLayout(app)
        for (wide in listOf(true,false)) {
            val width=if(wide) 990 else 470
            val format=if(wide) "4x2" else "2x2"
            val two=p.configure(5,listOf("sugar","alcohol"),WidgetLook())
            val view=app.widgetViews(two,5,wide,t).apply(app,parent)
            render("two-$format",view,width,470)
            val third=view.findViewById<android.view.View>(R.id.row3)
            Assert.assertEquals(android.view.View.GONE,third.visibility)
            app.widgetViews(p,5,wide,t).reapply(app,view)
            render("three-$format",view,width,470)
            Assert.assertEquals(android.view.View.VISIBLE,third.visibility)
            Assert.assertEquals("1 день",view.findViewById<android.widget.TextView>(R.id.days3).text.toString())
            Assert.assertEquals("Без сладкого",view.findViewById<android.widget.TextView>(R.id.name3).text.toString())
            Assert.assertTrue(third.hasOnClickListeners())
            if (wide) Assert.assertEquals(p.habits.last().dateLabel,view.findViewById<android.widget.TextView>(R.id.date3).text.toString())
            render("minimum-$format",view,if(wide) 750 else 330,330)
            for (id in listOf(R.id.days1,R.id.days2,R.id.days3,R.id.name1,R.id.name2,R.id.name3)) {
                val label=view.findViewById<android.widget.TextView>(id)
                Assert.assertTrue(label.text.toString(),label.lineCount==1 && label.layout.getLineEnd(0)==label.text.length)
                Assert.assertTrue(label.text.toString(),label.layout.height<=label.height+1)
            }
            app.widgetViews(two,5,wide,t).reapply(app,view)
            Assert.assertEquals(android.view.View.GONE,third.visibility)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun backdropBlurAndStorage() {
        val t=Instant.parse("2024-06-01T08:30:00Z")
        val p=demo(t)
        val bmp=android.graphics.Bitmap.createBitmap(384,192,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(bmp)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawRect(192f,0f,384f,192f,android.graphics.Paint())
        val photo=WidgetGlass.crop(bmp,true)
        val clear=WidgetGlass.render(WidgetLook(15,photo,0),true)
        val blur=WidgetGlass.render(WidgetLook(15,photo,100),true)
        fun contrast(b: android.graphics.Bitmap)=android.graphics.Color.red(b.getPixel(184,96))-android.graphics.Color.red(b.getPixel(200,96))
        Assert.assertTrue(contrast(clear)>contrast(blur)+50)
        val light=WidgetGlass.render(WidgetLook(0),false)
        val dark=WidgetGlass.render(WidgetLook(100),false)
        Assert.assertTrue(android.graphics.Color.alpha(dark.getPixel(90,90))>android.graphics.Color.alpha(light.getPixel(90,90)))
        val multi=p.configure(7,listOf("alcohol","smoke","sugar"),WidgetLook(5,photo,80))
            .configure(8,listOf("sugar"),WidgetLook(90))
        val buffer=java.io.ByteArrayOutputStream()
        runBlocking {
            PrefsSerializer.writeTo(multi,buffer)
            val loaded=PrefsSerializer.readFrom(buffer.toByteArray().inputStream())
            Assert.assertEquals(multi,loaded)
            Assert.assertEquals(3,loaded.rows(7).size)
            Assert.assertEquals(1,loaded.rows(8).size)
            Assert.assertFalse(Backup.encode(multi).decodeToString().contains(photo))
            Assert.assertEquals(multi.looks, Backup.restore(multi,p).looks)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun aboutAndNavigation() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2024-06-01T08:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        runBlocking { app.store.updateData { demo(t) } }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            fun snap(name:String) {
                ui.waitForIdle()
                screen.onActivity {
                    val v=it.window.decorView
                    render(name,v,v.width,v.height)
                }
            }
            ui.waitUntil(10000) { ui.onAllNodesWithText("Инфо").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Инфо").performClick()
            ui.onNodeWithText("Версия "+BuildConfig.VERSION_NAME).assertIsDisplayed()
            ui.onNodeWithText(BuildConfig.BUILD_DAY).assertIsDisplayed()
            ui.onNodeWithText(CONTACT).assertExists()
            snap("about")
            ui.onNodeWithText("Исходный код на GitHub").performClick()
            Assert.assertEquals(REPOSITORY,org.robolectric.Shadows.shadowOf(app).nextStartedActivity.dataString)
            ui.onNodeWithText("Обратная связь").performClick()
            val email=org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            Assert.assertTrue(email.dataString!!.startsWith("mailto:"+CONTACT))
            ui.onNodeWithText("Настройки").performClick()
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Виджеты").performScrollTo().performClick()
            ui.onNodeWithText("Закрыть").performClick()
            ui.onNodeWithText("Политика конфиденциальности").performScrollTo()
            snap("settings-scroll")
            // Exercise the hardware display-list path used by the translucent dock.
            screen.onActivity { host ->
                val window=host.window.decorView
                val node=android.graphics.RenderNode("dock-test")
                node.setPosition(0,0,window.width,window.height)
                val canvas=node.beginRecording()
                try { window.draw(canvas) } finally { node.endRecording() }
                Assert.assertTrue(node.hasDisplayList())
            }
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithContentDescription("Без сладкого").performClick()
            ui.waitUntil(10000) { runBlocking { app.store.data.first().selected }=="sugar" }
            ui.onNodeWithText("1",useUnmergedTree=true).assertIsDisplayed()
            snap("sugar")
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun adjustWidget() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2024-06-01T08:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val p=demo(t).configure(2,listOf("alcohol","smoke"),WidgetLook())
        var saved: Prefs?=null
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { host ->
                host.setContent {
                    PureHUBTheme(false,false) {
                        androidx.compose.material3.Surface {
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(horizontal=17.dp)) {
                                WidgetEditor(p,2,true,{}) { ids,style -> saved=p.configure(2,ids,style) }
                            }
                        }
                    }
                }
            }
            ui.onNodeWithText("Без сладкого").performClick()
            ui.onNodeWithText("Привычки · 3 из 3").assertExists()
            ui.onNodeWithContentDescription("Матовость стекла").performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(80f) }
            ui.onNodeWithText("80%").assertExists()
            ui.waitForIdle()
            screen.onActivity {
                val v=it.window.decorView
                render("widget-settings",v,v.width,v.height)
            }
            ui.onNodeWithText("Сохранить").performScrollTo().performClick()
            Assert.assertEquals(3,saved!!.rows(2).size)
            Assert.assertEquals(80,saved!!.looks[2]!!.frost)
        }
    }

    @Test
    @Config(qualifiers = "ru-rRU-w400dp-h860dp-xhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun animatedHabitSwitch() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2024-06-01T08:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        runBlocking { app.store.updateData { demo(t) } }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("Без сигарет").fetchSemanticsNodes().isNotEmpty() }
            ui.waitForIdle()
            ui.mainClock.autoAdvance=false
            try {
                ui.onNodeWithContentDescription("Без сигарет").performSemanticsAction(
                    androidx.compose.ui.semantics.SemanticsActions.OnClick)
                for (i in 0..16) {
                    ui.mainClock.advanceTimeBy(32)
                    ui.waitForIdle()
                    screen.onActivity {
                        val view=it.window.decorView
                        render("swipe-"+i.toString().padStart(2,'0'),view,view.width,view.height)
                    }
                    if (i==5) {
                        ui.onNodeWithText("650",useUnmergedTree=true).assertExists()
                        ui.onNodeWithText("58",useUnmergedTree=true).assertExists()
                    }
                }
            } finally { ui.mainClock.autoAdvance=true }
            ui.onNodeWithText("58",useUnmergedTree=true).assertIsDisplayed()
            ui.waitUntil(10000) { runBlocking { app.store.data.first().selected }=="smoke" }
        }
    }
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun countersUnitsTimerAndHistory() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T08:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val event=Countdown("До отпуска",t.epochSecond-52*DAY-5000,t.epochSecond+21*DAY+7695,"UTC")
        val start=demo(t).copy(countdown=event).record(listOf(Delivery(null,"Без алкоголя — 650 дней\nБез сигарет — 58 дней"),
            Delivery("smoke","Новая награда! 30 дней без сигарет")),t)
        runBlocking { app.store.updateData { start } }
        fun stored()=runBlocking { app.store.data.first() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            fun snap(name:String) {
                ui.waitForIdle()
                screen.onActivity {
                    val v=it.window.decorView
                    render(name,v,v.width,v.height)
                }
            }
            ui.waitUntil(10000) { ui.onAllNodesWithText("Месяцы").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Месяцы").performClick()
            ui.waitUntil(10000){ stored().habits.first().scale==Scale.Months }
            Assert.assertEquals(Scale.Days,stored().habits[1].scale)
            ui.onNodeWithContentDescription("Следующая фраза").performClick()
            snap("months")
            ui.onNodeWithText("Таймер").performClick()
            ui.onNodeWithText("До отпуска").assertIsDisplayed()
            ui.onNodeWithText("21").assertIsDisplayed()
            snap("timer")
            ui.onNodeWithContentDescription("История уведомлений").performClick()
            ui.onNodeWithText("Новая награда").assertIsDisplayed()
            ui.waitUntil(10000){ !stored().unread }
            snap("history")
            ui.onNodeWithText("Очистить").performClick()
            ui.onAllNodesWithText("Очистить").onLast().performClick()
            ui.waitUntil(10000){ stored().history.isEmpty() }
            ui.onNodeWithContentDescription("Назад").performClick()
            ui.onNodeWithText("Главная").performClick()
            for (name in listOf("Без кофе","Ежедневная прогулка")) {
                ui.onNodeWithContentDescription("Новый счётчик").performClick()
                ui.onNode(hasSetTextAction()).performTextInput(name)
                ui.onNodeWithText("Сохранить").performScrollTo().performClick()
                ui.waitUntil(10000) { stored().active.any { it.name==name } }
                ui.waitUntil(10000) { ui.onAllNodesWithText("Недели").fetchSemanticsNodes().isNotEmpty() }
            }
            ui.onNodeWithContentDescription("Новый счётчик").assertDoesNotExist()
            Assert.assertEquals(5,stored().active.size)
            Assert.assertEquals(event,stored().countdown)
            snap("five")
            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Счётчики · 5 из 5").assertIsDisplayed()
            snap("settings-five")
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun createTimerAndChangeWidget() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T08:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val p=demo(t).add(Habit("custom-a",true,t.epochSecond-3*DAY,name="Без кофе"))
            .add(Habit("custom-b",true,t.epochSecond-7*DAY,name="Пробежки"))
        runBlocking { app.store.updateData { p } }
        var ids=listOf<String>()
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            ui.waitUntil(10000){ ui.onAllNodesWithText("Таймер").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Таймер").performClick()
            ui.onNode(hasSetTextAction()).performTextInput("До поездки")
            ui.onNode(hasScrollAction().and(hasAnyDescendant(hasText("Создать таймер")))).performTouchInput { swipeUp() }
            ui.onNodeWithText("Создать таймер").performScrollTo().performClick()
            ui.waitUntil(10000){runBlocking { app.store.data.first().countdown?.title=="До поездки" }}
            screen.onActivity { host ->
                host.setContent {
                    PureHUBTheme(false,false) {
                        androidx.compose.material3.Surface {
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(horizontal=17.dp)) {
                                WidgetEditor(p,17,true,{}) { selection,_ -> ids=selection }
                            }
                        }
                    }
                }
            }
            ui.onNodeWithText("Привычки · 3 из 3").assertExists()
            ui.onNodeWithText("Без кофе").assertIsNotEnabled()
            ui.onNodeWithText("Без сладкого").performClick()
            ui.onNodeWithText("Без кофе").performClick()
            ui.onNodeWithText("Сохранить").performScrollTo().performClick()
            Assert.assertEquals(listOf("alcohol","smoke","custom-a"),ids)
        }
    }

    @Test
    fun actualNotificationLog() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val t=Instant.parse("2026-09-18T08:30:00Z")
        val timer=Countdown("Финиш",t.epochSecond-86400,t.epochSecond,"UTC",notify=true)
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        runBlocking {
            app.store.updateData { demo(t).copy(countdown=timer) }
            Assert.assertTrue(app.sync())
            Assert.assertTrue(app.sync())
            val p=app.store.data.first()
            Assert.assertEquals(TIMER_ID,p.history.single().id)
            Assert.assertTrue(p.unread)
        }
    }
}
