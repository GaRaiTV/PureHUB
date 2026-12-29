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

abstract class ComposeScenario {
    @get:Rule val ui = createEmptyComposeRule()

    // Robolectric's paused Android traversal clock is separate from Compose's
    // animation clock. Dispatch queued layout work after a native view change.
    protected fun nativeFrame() {
        ui.mainClock.advanceTimeByFrame()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(34))
    }

    protected fun render(name: String, view: android.view.View, w: Int, h: Int) {
        fun exact(n: Int) = android.view.View.MeasureSpec.makeMeasureSpec(n, android.view.View.MeasureSpec.EXACTLY)
        // The window manager owns an attached root. Only measure standalone
        // RemoteViews here, or we can leave a pending layout in the test looper.
        if (!view.isAttachedToWindow || !view.isLaidOut) {
            view.measure(exact(w), exact(h))
            view.layout(0,0,w,h)
        }
        val folder = java.io.File(System.getProperty("purehub.screens") ?: "build/play-screens")
        folder.mkdirs()
        val bitmap = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        folder.resolve("$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }

    protected fun demo(t: Instant) = Prefs(ready=true,theme=ThemeMode.Light,habits=listOf(
        Habit("alcohol",true,t.epochSecond-650*DAY-3600),
        Habit("smoke",true,t.epochSecond-58*DAY-3600),
        Habit("sugar",true,t.epochSecond-DAY-3600)))

    protected fun snapshot(screen:ActivityScenario<MainActivity>,name:String) {
        ui.waitForIdle()
        screen.onActivity { val v=it.window.decorView;render(name,v,v.width,v.height) }
    }
    protected fun awaitText(name:String) {
        // A new Android window or IME can have a pending Choreographer
        // traversal even when Compose is idle. Flush it before querying roots.
        nativeFrame()
        ui.waitUntil(12000) { ui.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
    }

    // performScrollTo only understands the scroll container, which now extends
    // behind the glass. Move a hidden control above the action row before tapping.
    protected fun SemanticsNodeInteraction.aboveActions(): SemanticsNodeInteraction {
        performScrollTo()
        val cancel=ui.onNodeWithText("Отмена").fetchSemanticsNode().boundsInRoot
        val limit=cancel.top-cancel.height*.4f
        val distance=fetchSemanticsNode().boundsInRoot.bottom-limit
        if(distance>0f) {
            ui.onNode(hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
                it(0f,distance+cancel.height*.2f)
            }
            ui.waitForIdle()
        }
        Assert.assertTrue("Control must be clear of the floating buttons",fetchSemanticsNode().boundsInRoot.bottom<=cancel.top)
        return assertIsDisplayed()
    }

    protected fun setupFourteen():HubApp {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T10:18:02Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val sample=galleryExample(now)
        val state=starterPrefs().copy(ready=true,selected="smoke",habits=sample.habits.take(3),
            countdown=sample.countdown).editHabit("smoke") { it.copy(journal=Journal(target=90)) }
        runBlocking { app.store.updateData { state } }
        return app
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w400dp-h860dp-xxhdpi")
class InteractivePreviewTest : ComposeScenario() {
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
            ui.waitUntil(10000) { ui.onAllNodesWithText("Настройки").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Инфо").assertDoesNotExist()
            ui.onNodeWithText("Настройки").performClick()
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("О приложении").performScrollTo().performClick()
            ui.onNodeWithText("Версия "+BuildConfig.VERSION_NAME).assertIsDisplayed()
            ui.onNodeWithText("Сборка "+BuildConfig.VERSION_CODE).assertIsDisplayed()
            ui.onNodeWithText(BuildConfig.BUILD_DAY).assertIsDisplayed()
            ui.onNodeWithText(CONTACT).assertExists()
            snap("about")
            ui.onNodeWithText("Исходный код на GitHub").performClick()
            Assert.assertEquals(REPOSITORY,org.robolectric.Shadows.shadowOf(app).nextStartedActivity.dataString)
            ui.onNodeWithText("Обратная связь").performClick()
            val email=org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            Assert.assertTrue(email.dataString!!.startsWith("mailto:"+CONTACT))
            ui.onNodeWithContentDescription("Назад").performClick()
            ui.onNodeWithText("Виджеты").performScrollTo().performClick()
            val gallery=ui.onNodeWithTag("gallery")
            ui.waitUntil(10000) { ui.onAllNodesWithTag("preview-Tiny").fetchSemanticsNodes().isNotEmpty() }
            snap("widget-gallery")
            WidgetFormat.entries.forEach { format ->
                gallery.performScrollToKey(format.name)
                ui.onNodeWithText(format.caption).assertExists()
                // Delivery is asynchronous. Advance the Android looper too, so a
                // completed preview can be attached after a LazyColumn scroll.
                ui.waitUntil(10000) {
                    nativeFrame()
                    ui.onAllNodesWithTag("preview-"+format.name,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()
                }
                ui.onNodeWithTag("preview-"+format.name,useUnmergedTree=true).assertIsDisplayed()
            }
            gallery.performScrollToKey(WidgetFormat.Quote.name)
            snap("widget-gallery-end")
            ui.onNodeWithContentDescription("Назад").performClick()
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
            nativeFrame()
            ui.onNodeWithText("80%",useUnmergedTree=true).assertExists()
            ui.waitForIdle()
            screen.onActivity {
                val v=it.window.decorView
                render("widget-settings",v,v.width,v.height)
            }
            ui.onNodeWithText("Сохранить").assertIsDisplayed().performClick()
            Assert.assertEquals(3,saved!!.rows(2).size)
            Assert.assertEquals(80,saved!!.looks[2]!!.frost)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun customizeAndReorderByDragging() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val base=demo(t).copy(habits=demo(t).habits.map { it.copy(epoch=it.epoch!!-15*3600) })
        runBlocking { app.store.updateData { base } }
        fun state()=runBlocking { app.store.data.first() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            fun snap(name:String) {
                ui.waitForIdle()
                screen.onActivity {
                    val v=it.window.decorView
                    render(name,v,v.width,v.height)
                }
            }
            ui.waitUntil(10000) { ui.onAllNodesWithText("Настройки").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Настройки").performClick()
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Персонализация").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Порядок · Без сладкого").performTouchInput {
                swipe(center,center.copy(y=center.y-height*2.05f),durationMillis=720)
            }
            Assert.assertEquals("alcohol",state().active.first().id)
            ui.onNodeWithText("Без алкоголя").performClick()
            nativeFrame()
            ui.onNodeWithContentDescription("Фиолетовый").performScrollTo().performClick()
            ui.onNodeWithText("Толстое").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Росток").performScrollTo().performClick()
            snap("style-editor")
            ui.onNodeWithText("Быстро").performScrollTo().performClick()
            ui.onNodeWithText("Фразы дня").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Прозрачность панели").aboveActions().performTouchInput {
                click(center.copy(x=width*.75f))
            }
            snap("personalize")
            Assert.assertEquals(Speed.Normal,state().appearance.speed)
            ui.onNodeWithText("Сохранить").performClick()
            ui.waitUntil(7000) { state().appearance.speed==Speed.Fast }
            Assert.assertEquals(listOf("sugar","alcohol","smoke"),state().active.map { it.id })
            Assert.assertEquals(CounterStyle(RingTone.Violet,Weight.Bold,Symbol.Sprout),state().active[1].style)
            Assert.assertFalse(state().appearance.motivation)
            Assert.assertTrue(state().appearance.transparency>60)
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("650",useUnmergedTree=true).assertIsDisplayed()
            ui.onNodeWithContentDescription("Следующая фраза").assertDoesNotExist()
            snap("styled-light")
            ui.onNodeWithText("Настройки").performClick()
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Тема").performScrollTo().performClick()
            ui.onNodeWithText("Чёрная AMOLED").performClick()
            ui.waitUntil(7000) { state().theme==ThemeMode.Amoled }
            ui.onNodeWithText("Главная").performClick()
            snap("styled-amoled")
            screen.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithText("650",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
            Assert.assertEquals(Symbol.Sprout,state().active[1].style.symbol)
            Assert.assertEquals("sugar",state().active.first().id)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun buildNineStatisticsAndSharing() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val h=Habit("smoke",true,now.epochSecond-310*DAY,
            journal=Journal(Saving(25000,MoneyUnit.RUB),100))
            .restart(now.minusSeconds(154*DAY),now,"Личная запись")
            .restart(now.minusSeconds(58*DAY+3600),now,"")
        runBlocking { app.store.updateData { Prefs(ready=true,selected=h.id).update(h) } }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Календарь")
            ui.onNodeWithText("Календарь").performClick()
            ui.onNodeWithText("Статистика").performClick()
            awaitText("Успешные дни")
            snapshot(screen,"stats")
            ui.onAllNodesWithText("Экономия")[0].performClick()
            snapshot(screen,"savings-graph")
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            val share=ui.onNodeWithText("Поделиться достижением").performScrollTo()
            Assert.assertTrue(share.fetchSemanticsNode().boundsInRoot.bottom <
                ui.onNodeWithText("Главная").fetchSemanticsNode().boundsInRoot.top)
            share.performClick()
            awaitText("Карточка достижения")
            snapshot(screen,"sharing")
            ui.onNodeWithText("9:16").performClick()
            ui.onNodeWithText("Показать привычку").performClick()
            snapshot(screen,"story")
            nativeFrame()
            ui.onNodeWithText("Поделиться").performScrollTo().performClick()
            ui.waitUntil(9000) { org.robolectric.Shadows.shadowOf(app).peekNextStartedActivity()!=null }
            val chooser=org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            Assert.assertEquals(android.content.Intent.ACTION_CHOOSER,chooser.action)
            val send=chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT,android.content.Intent::class.java)!!
            Assert.assertEquals("image/png",send.type)
            Assert.assertEquals("content",send.clipData!!.getItemAt(0).uri.scheme)
            Assert.assertTrue(send.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            for(size in ShareSize.entries) {
                val bitmap=renderCard(app,h,now,size,true)
                Assert.assertEquals(1080,bitmap.width)
                Assert.assertEquals(size.height,bitmap.height)
                val folder=java.io.File(System.getProperty("purehub.screens") ?: "build/play-screens")
                folder.mkdirs()
                folder.resolve("card-${size.name}.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
                }
                bitmap.recycle()
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w400dp-h860dp-xxhdpi")
class WindowLayoutTest : ComposeScenario() {
    private fun verifyWindow(width:Int,scale:Float,lang:Language,theme:ThemeMode,glass:Boolean,days:Int) {
        val app=setupFourteen()
        val initial=app.devicePrefs.getString("language",null)
        val oldLanguage=language
        try {
            org.robolectric.RuntimeEnvironment.setFontScale(scale)
            language=lang
            app.devicePrefs.edit().putString("language",lang.code).apply()
            val name=loc("Моя ежедневная привычка!","My daily habit at home!!","Günlük alışkanlığım evde").take(24)
            val row=Habit("custom-a",true,app.clock.instant().epochSecond-days*DAY-3600,name=name)
            runBlocking { app.store.updateData { prefs -> prefs.copy(
                selected=row.id,habits=prefs.habits+row,theme=theme,appearance=Appearance(glass=glass)) } }
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                awaitText(loc("Дни","Days","Gün"))
                screen.onActivity {
                    val config=it.resources.configuration
                    Assert.assertEquals(width,config.screenWidthDp)
                    Assert.assertEquals(scale,config.fontScale,.01f)
                }
                ui.onNodeWithContentDescription("$name, $days ",substring=true).assertIsDisplayed()
                snapshot(screen,"fifteen-$width-$days")
                val left=ui.onNodeWithText(loc("Мне трудно","I need support","Zorlanıyorum"))
                val right=ui.onNodeWithText(restartTitle)
                // A semantic scroll-to stops at the physical window edge under the
                // translucent nav bar. Exercise an actual gesture to the end instead.
                ui.onNode(SemanticsMatcher.keyIsDefined(
                    androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
                )).performTouchInput { swipeUp() }
                ui.waitForIdle()
                right.assertIsDisplayed()
                left.assertIsDisplayed()
                val a=left.fetchSemanticsNode().boundsInRoot
                val b=right.fetchSemanticsNode().boundsInRoot
                Assert.assertFalse(a.overlaps(b))
                val dock=ui.onNodeWithText(loc("Главная","Home","Ana sayfa"),ignoreCase=true).fetchSemanticsNode().boundsInRoot
                Assert.assertTrue(b.bottom<dock.top)
                snapshot(screen,"fifteen-$width-$days-actions")
            }
        } finally {
            language=oldLanguage
            app.devicePrefs.edit().putString("language",initial).apply()
            org.robolectric.RuntimeEnvironment.setFontScale(1f)
        }
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenMemoryPressureDropsSharedArtworkNotLiveImages() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val look=newLook(WidgetFormat.Ring)
        WidgetImages.clear()
        val image=WidgetImages.background(look,false,152,152)
        Assert.assertSame(image,WidgetImages.background(look.copy(caption="Other"),false,152,152))
        Assert.assertNotSame(image,WidgetImages.background(look.copy(shine=1),false,152,152))
        repeat(40) {
            WidgetImages.background(look.copy(frost=it),true,338,124)
            Assert.assertTrue(WidgetImages.bytes in 1..WidgetImages.LIMIT)
        }
        app.onTrimMemory(20)
        Assert.assertEquals(0,WidgetImages.bytes)
        Assert.assertFalse(image.isRecycled)
    }

    @Test @Config(qualifiers="ru-rRU-w320dp-h685dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow320Days10000()=verifyWindow(320,2f,Language.RU,ThemeMode.Light,true,10000)

    @Test @Config(qualifiers="ru-rRU-w360dp-h800dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow360Days0()=verifyWindow(360,1f,Language.RU,ThemeMode.Light,true,0)

    @Test @Config(qualifiers="ru-rRU-w393dp-h870dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow393Days1()=verifyWindow(393,1.3f,Language.EN,ThemeMode.Dark,false,1)

    @Test @Config(qualifiers="ru-rRU-w412dp-h892dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow412Days650()=verifyWindow(412,1.5f,Language.TR,ThemeMode.Amoled,true,650)

    @Test @Config(qualifiers="ru-rRU-w600dp-h875dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow600Days21()=verifyWindow(600,0.85f,Language.RU,ThemeMode.Light,false,21)

    @Test @Config(qualifiers="ru-rRU-w360dp-h740dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow360Days5()=verifyWindow(360,1.5f,Language.TR,ThemeMode.Light,false,5)

    @Test @Config(qualifiers="ru-rRU-w393dp-h780dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fifteenWindow393Days2()=verifyWindow(393,1f,Language.EN,ThemeMode.Dark,true,2)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w400dp-h860dp-xxhdpi")
class StartupTest : ComposeScenario() {
    private fun awardsPage() {
        ui.onNodeWithText("Поддержка").performClick()
        ui.onNodeWithText("Мои достижения").performScrollTo().performClick()
    }

    @Test fun noPersonalDefaults() {
        val app = ApplicationProvider.getApplicationContext<HubApp>()
        val date = LocalDate.of(2030,1,1)
        val zone = ZoneId.systemDefault()
        app.clock = Clock.fixed(date.atTime(12,37,26).atZone(zone).toInstant(), zone)
        runBlocking { app.store.updateData { Prefs() } }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitUntil(10000) { ui.onAllNodesWithText("Начать отсчёт").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Начать отсчёт").assertIsNotEnabled()
            ui.onAllNodesWithText(date.readable(),useUnmergedTree=true).assertCountEquals(0)
            ui.onNodeWithText("Без алкоголя").performClick()
            ui.onNodeWithText("Без сигарет").performClick()
            ui.onAllNodesWithText(date.readable(),useUnmergedTree=true).assertCountEquals(2)
            ui.onNodeWithText("Восстановить из файла").assertExists()
            ui.onNodeWithText("Начать отсчёт").performScrollTo().performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Настройки").fetchSemanticsNodes().isNotEmpty() }
            val state = runBlocking { app.store.data.first() }
            Assert.assertEquals(2,state.active.size)
            val expected = date.atTime(12,37).atZone(zone).toEpochSecond()
            Assert.assertTrue(state.active.all { it.epoch == expected && it.zone == zone.id })
            Assert.assertTrue(state.active.all { h -> h.fullDays(app.clock.instant()) == 0L })
            ui.onNodeWithText("Настройки").performClick()
            // Scroll to the end, beyond the floating navigation overlay.
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Сохранить копию").performScrollTo().assertIsDisplayed().performClick()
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
            awardsPage()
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
            ui.onNodeWithText("Поддержка").performClick()
            ui.onNodeWithText("Обратный отсчёт").performScrollTo().performClick()
            ui.onNodeWithText("До отпуска").assertIsDisplayed()
            ui.onNodeWithText("21").assertIsDisplayed()
            snap("timer")
            ui.onNodeWithContentDescription("Назад").performClick()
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
                ui.onNodeWithText("Своя привычка").performScrollTo().performClick()
                ui.onNode(hasSetTextAction()).performTextInput(name)
                ui.onNodeWithText("Сохранить").performClick()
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
            ui.waitUntil(10000){ ui.onAllNodesWithText("Поддержка").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Поддержка").performClick()
            ui.onNodeWithText("Обратный отсчёт").performScrollTo().performClick()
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
            ui.onNodeWithText("Сохранить").assertIsDisplayed().performClick()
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

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun allNineWidgetLayouts() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        val timer=Countdown("До отпуска",t.epochSecond-52*DAY,t.epochSecond+21*DAY+7200,"UTC")
        val base=demo(t)
        val data=base.update(base.active.first().copy(epoch=t.epochSecond-650*DAY-16*3600,
            style=CounterStyle(RingTone.Violet,Weight.Bold,Symbol.Sprout)))
            .add(Habit("custom-1",true,t.epochSecond-12*DAY,name="Ежедневная прогулка"))
            .add(Habit("custom-2",true,t.epochSecond-7*DAY,name="Без кофе"))
            .copy(countdown=timer)
        val ids=data.active.map { it.id }
        val parent=android.widget.FrameLayout(app)
        Assert.assertEquals(WidgetFormat.entries.toSet(),widgetTypes.values.toSet())
        for (f in WidgetFormat.entries) {
            val look=WidgetLook(format=f,text=if(f==WidgetFormat.Pair) WidgetInk.Graphite else WidgetInk.White)
            val state=data.configure(17,ids,look)
            val view=app.widgetViews(state,17,f,t).apply(app,parent)
            val width=when(f) {
                WidgetFormat.Tiny -> 216
                WidgetFormat.Pair,WidgetFormat.Ring,WidgetFormat.Square -> 480
                else -> 960
            }
            render("format-"+f.name,view,width,(width/f.ratio).toInt())
            if(f==WidgetFormat.Quote) {
                val text=view.findViewById<android.widget.TextView>(R.id.quote_text).text.toString()
                Assert.assertTrue(text in data.active.first().notes())
                Assert.assertTrue(view.findViewById<android.view.View>(R.id.row1).hasOnClickListeners())
                continue
            }
            if (f==WidgetFormat.Ring) {
                Assert.assertEquals("Без алкоголя, 650 дней",view.contentDescription)
                Assert.assertTrue(view.hasOnClickListeners())
                Assert.assertNotNull(view.findViewById<android.widget.ImageView>(R.id.progress_ring).drawable)
                continue
            }
            val count=view.findViewById<android.widget.TextView>(R.id.days1)
            val expected=when(f) {
                WidgetFormat.Tiny -> "650"
                WidgetFormat.Timer -> "71%"
                else -> "650 дней"
            }
            Assert.assertEquals(expected,count.text.toString())
            Assert.assertEquals(look.text.argb.toInt(),count.currentTextColor)
            Assert.assertTrue(view.findViewById<android.view.View>(R.id.row1).hasOnClickListeners())
            if(f==WidgetFormat.Large) {
                Assert.assertEquals("7 дней",view.findViewById<android.widget.TextView>(R.id.days5).text.toString())
                val small=state.configure(17,ids.take(2),look)
                app.widgetViews(small,17,f,t).reapply(app,view)
                Assert.assertEquals(android.view.View.GONE,view.findViewById<android.view.View>(R.id.row5).visibility)
                app.widgetViews(state,17,f,t).reapply(app,view)
                Assert.assertTrue(view.findViewById<android.view.View>(R.id.row5).hasOnClickListeners())
                Assert.assertEquals(android.view.View.VISIBLE,view.findViewById<android.view.View>(R.id.row5).visibility)
            }
            if (f==WidgetFormat.Timer) {
                app.widgetViews(state.copy(countdown=null),17,f,t).reapply(app,view)
                Assert.assertEquals("—",count.text.toString())
                app.widgetViews(state,17,f,t.plusSeconds(30*DAY)).reapply(app,view)
                Assert.assertEquals("100%",count.text.toString())
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun widgetStyleAndTimerWithoutActiveCounters() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val p=Prefs(ready=true,countdown=Countdown("До отпуска",t.epochSecond-52*DAY,t.epochSecond+21*DAY+7200,"UTC"))
        var saved: Prefs?=null
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { host ->
                host.setContent {
                    PureHUBTheme(false,false) {
                        androidx.compose.material3.Surface {
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(horizontal=17.dp)) {
                                WidgetEditor(p,9,WidgetFormat.Timer,{}) { ids,style -> saved=p.configure(9,ids,style) }
                            }
                        }
                    }
                }
            }
            ui.onNodeWithContentDescription("Мятный").performScrollTo().performClick()
            fun adjust(name:String,percent:Int) {
                ui.onNodeWithContentDescription(name).performScrollTo().performSemanticsAction(
                    androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(percent.toFloat()) }
            }
            adjust("Скругление углов",32)
            adjust("Непрозрачность",85)
            adjust("Размер цифр",120)
            ui.waitForIdle()
            screen.onActivity {
                val v=it.window.decorView
                render("widget-timer-settings",v,v.width,v.height)
            }
            ui.onNodeWithText("Сохранить").performClick()
            Assert.assertEquals(newLook(WidgetFormat.Timer).copy(text=WidgetInk.Mint,number=120,
                transparency=15,corners=32),saved!!.looks.getValue(9))
            Assert.assertTrue(saved!!.rows(9).isEmpty())
            val gone=WidgetGlass.render(WidgetLook(transparency=100),true)
            Assert.assertEquals(0,android.graphics.Color.alpha(gone.getPixel(100,90)))
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun minimumWidgetDimensions() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        val h=Habit("custom-3",true,t.epochSecond-10000*DAY-14*3600,name="Вечерняя прогулка пешком")
        val p=demo(t).add(h).add(h.copy(id="custom-4",name="Утренняя тренировка"))
            .copy(countdown=Countdown(h.name,t.epochSecond-15*DAY,t.epochSecond+2*DAY,"UTC"))
        val ids=listOf(h.id)+p.active.filterNot { it==h }.map { it.id }
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        try {
            val failures=mutableListOf<String>()
            for (f in WidgetFormat.entries) {
                val w=when(f) {
                    WidgetFormat.Tiny -> 40
                    WidgetFormat.Pair,WidgetFormat.Ring,WidgetFormat.Square -> 110
                    else -> 250
                }
                val height=when(f) {
                    WidgetFormat.Tiny,WidgetFormat.Pair,WidgetFormat.Strip -> 40
                    WidgetFormat.Large -> 180
                    else -> 110
                }
                val state=p.configure(1,ids,WidgetLook(format=f,number=130))
                val view=app.widgetViews(state,1,f,t).apply(app,android.widget.FrameLayout(app))
                render("min-"+f.name,view,w*3,height*3)
                if(f==WidgetFormat.Ring) {
                    render("ring-tall",view,354,537)
                    render("ring-wide",view,537,354)
                    Assert.assertEquals(h.label+", 10000 дней",view.contentDescription)
                    for (scale in Scale.entries) {
                        val item=h.copy(scale=scale)
                        val r=item.reading(t)
                        val layouts=ringLabels(item,r,state.looks.getValue(1),1.5f)
                        val expected=listOf(h.label,r.count.toString(),scale.unit(r.count))
                        layouts.forEachIndexed { i,label ->
                            Assert.assertEquals(expected[i],label.text.toString())
                            Assert.assertEquals(expected[i].length,label.getLineEnd(label.lineCount-1))
                            Assert.assertTrue(label.height<=listOf(41,96,38)[i])
                            Assert.assertTrue((0 until label.lineCount).all { label.getLineWidth(it)<=label.width+1f })
                        }
                    }
                    continue
                }
                for (id in listOf(R.id.name1,R.id.name2,R.id.name3,R.id.name4,R.id.name5,
                    R.id.days1,R.id.days2,R.id.days3,R.id.days4,R.id.days5,R.id.detail,
                    R.id.date1,R.id.date2,R.id.date3)) {
                    val text=view.findViewById<android.widget.TextView>(id) ?: continue
                    val layout=text.layout
                    if(text.visibility!=android.view.View.VISIBLE) continue
                    if(layout==null || layout.lineCount!=1 || layout.getLineEnd(0)!=text.text.length ||
                        layout.height>text.height+1 || layout.getLineWidth(0)>text.width+1) {
                        failures+="$f · ${text.text} (${text.width} × ${text.height}, ${layout?.getLineWidth(0)} × ${layout?.height})"
                    }
                }
            }
            Assert.assertTrue(failures.joinToString(),failures.isEmpty())
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun numberScaleActuallyChangesText() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        val p=demo(t)
        val sizes=mutableListOf<Float>()
        for (number in listOf(65,100,130)) {
            val state=p.configure(1,listOf("smoke"),WidgetLook(format=WidgetFormat.Tiny,number=number))
            val v=app.widgetViews(state,1,WidgetFormat.Tiny,t).apply(app,android.widget.FrameLayout(app))
            render("size-$number",v,246,246)
            sizes+=v.findViewById<android.widget.TextView>(R.id.days1).layout.getLineWidth(0)
        }
        Assert.assertTrue(sizes.toString(),sizes[0]<sizes[1] && sizes[1]<sizes[2])
    }

    @Test
    @Config(qualifiers = "ru-rRU-w320dp-h640dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun smallestScreenWithLongCustomName() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-18T15:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val h=Habit("custom-5",true,t.epochSecond-10000*DAY-14*3600,name="Вечерняя прогулка пешком",
            style=CounterStyle(RingTone.Mint,Weight.Bold,Symbol.Heart))
        runBlocking { app.store.updateData { demo(t).add(h) } }
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                ui.waitUntil(10000) { ui.onAllNodesWithText("10000",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithText("10000",useUnmergedTree=true).assertIsDisplayed()
                ui.onNodeWithText(h.label,useUnmergedTree=true).assertIsDisplayed()
                ui.waitForIdle()
                screen.onActivity {
                    val v=it.window.decorView
                    render("tiny-styled",v,v.width,v.height)
                }
                ui.onNodeWithText("Настройки").performClick()
                ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
                ui.onNodeWithText("Персонализация").performScrollTo().performClick()
                ui.onNodeWithText(h.label).performScrollTo().performClick()
                ui.onNodeWithText("Сохранить").assertIsDisplayed()
                ui.onNodeWithContentDescription("Луна").performScrollTo().performClick()
                ui.onNodeWithText("Сохранить").performClick()
                ui.waitUntil(7000) { runBlocking { app.store.data.first() }.active.last().style.symbol==Symbol.Moon }
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun newFeatureJournalAndGoals() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-26T15:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val restart=t.minusSeconds(9*DAY+5*3600)
        val h=Habit("smoke",true,restart.epochSecond-300*DAY,
            journal=Journal(target=100,seen=true,notified=true).withNote(LocalDate.of(2026,9,10),"Долгая прогулка"))
            .restart(restart,t,"Пропустил вечернюю прогулку")
        runBlocking { app.store.updateData { Prefs(ready=true,appearance=Appearance(showSavings=true),selected=h.id).update(h) } }
        fun habit()=runBlocking { app.store.data.first().active.single() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            fun snap(name:String) {
                ui.waitForIdle()
                screen.onActivity {
                    val v=it.window.decorView
                    render(name,v,v.width,v.height)
                }
            }
            fun tap(text:String) { ui.onNodeWithText(text).performClick() }
            fun waitFor(text:String) = ui.waitUntil(10000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            waitFor("Личная цель")
            tap("Учёт экономии")
            ui.onNode(hasSetTextAction()).performTextInput("250")
            ui.onNodeWithText("За все серии · 309 дней").assertExists()
            tap("Сохранить")
            ui.waitUntil(7000) { habit().journal.saving==Saving(25000,MoneyUnit.RUB) }
            tap("Личная цель")
            tap("30")
            tap("Сохранить")
            ui.waitUntil(7000) { habit().journal.target==30 }
            waitFor("Сэкономлено за 309 дней")
            snap("journal-home")
            tap("Календарь")
            snap("calendar-start")
            ui.onNodeWithContentDescription("Предыдущий месяц").performClick()
            ui.onNodeWithContentDescription("Следующий месяц").performClick()
            ui.onNodeWithContentDescription("25 сентября 2026, Успешный день").performClick()
            ui.onNode(hasSetTextAction()).performTextInput("Помогла прогулка после работы")
            snap("journal-note")
            tap("Сохранить")
            ui.waitUntil(7000) { habit().journal.notes.size==2 }
            ui.onNodeWithContentDescription("25 сентября 2026, Успешный день, заметка").assertExists()
            snap("calendar")
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Отменить последний срыв").performScrollTo()
            snap("journal-history")
            ui.onNodeWithText("Отметить срыв").performScrollTo().performClick()
            ui.onAllNodes(hasSetTextAction())[0].performTextInput("Тест")
            ui.onAllNodes(hasSetTextAction())[1].performTextInput("Завтра попробую снова")
            snap("journal-restart")
            tap("Начать заново")
            ui.waitUntil(7000) { habit().journal.runs.last().reason=="Тест" }
            Assert.assertEquals("Завтра попробую снова",habit().journal.runs.last().comment)
            Assert.assertEquals(Streaks(0,300,309,2),habit().streaks(t))
            ui.onNode(hasScrollAction()).performScrollToNode(hasText("Отменить последний срыв"))
            tap("Отменить последний срыв")
            tap("Восстановить серию")
            ui.waitUntil(7000) { habit().journal.runs.size==1 }
            Assert.assertEquals(Streaks(9,300,309,1),habit().streaks(t))
            Assert.assertEquals(2,habit().journal.notes.size)
            tap("Главная")
            tap("Личная цель")
            ui.onNode(hasSetTextAction()).performTextReplacement("5")
            tap("Сохранить")
            waitFor("Цель достигнута!")
            tap("Продолжить")
            ui.waitUntil(7000) { habit().journal.seen }
            awardsPage()
            ui.onNodeWithText("Цель достигнута!").assertDoesNotExist()
            ui.onNodeWithText("Цель достигнута").assertDoesNotExist()
            ui.onNodeWithText("Предстоящие награды").assertExists()
            ui.onNodeWithText("Сэкономлено за 309 дней").assertDoesNotExist()
            snap("personal-award")
        }
    }

    @Test
    @Config(qualifiers="ru-rRU-w320dp-h640dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun newFeatureSmallDarkScreen() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val t=Instant.parse("2026-09-26T15:30:00Z")
        app.clock=Clock.fixed(t,ZoneOffset.UTC)
        val h=Habit("sugar",true,t.epochSecond-58*DAY,style=CounterStyle(RingTone.Mint),
            journal=Journal(Saving(25000,MoneyUnit.TRY),100))
        runBlocking { app.store.updateData { Prefs(ready=true,appearance=Appearance(showSavings=true),selected=h.id,theme=ThemeMode.Amoled).update(h) } }
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                fun snap(name:String) {
                    ui.waitForIdle()
                    screen.onActivity { val v=it.window.decorView; render(name,v,v.width,v.height) }
                }
                ui.waitUntil(10000) { ui.onAllNodesWithText("Личная цель").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithText("Личная цель").performScrollTo()
                snap("journal-small")
                ui.onNodeWithText("Календарь").performClick()
                ui.onNodeWithText("Статистика").assertIsDisplayed()
                snap("calendar-small")
                ui.onNode(hasScrollAction()).performScrollToNode(hasText("Отметить срыв"))
                ui.onNodeWithText("Отметить срыв").performScrollTo().performClick()
                ui.onNodeWithText("Начать заново").assertIsDisplayed()
                ui.onNodeWithText("Отмена").performClick()
                ui.onNodeWithText("Главная").performClick()
                // Scroll past the floating dock, just as a user would on a compact phone.
                ui.onNodeWithText("Дни").performTouchInput { swipe(center,center.copy(y=center.y-780f),durationMillis=380) }
                val savings=ui.onNodeWithText("Сэкономлено за 58 дней").performScrollTo()
                snapshot(screen,"eleven-small-savings")
                Assert.assertTrue(savings.fetchSemanticsNode().boundsInRoot.center.y <
                    ui.onNodeWithText("Главная").fetchSemanticsNode().boundsInRoot.top)
                savings.performClick()
                ui.onNodeWithText("Отключить расчёт").performScrollTo().performClick()
                ui.waitUntil(7000) { runBlocking { app.store.data.first().active.single().journal.saving==null } }
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun buildNineLanguagesAndLock() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T11:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { demo(now).copy(selected="smoke") } }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                awaitText("Настройки")
                ui.onNodeWithText("Настройки").performClick()
                ui.onNodeWithText("Язык").performClick()
                ui.onNodeWithText("English").performClick()
                awaitText("Language")
                ui.onNodeWithText("Home").performClick()
                ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("Smoke-free, 58",substring=true).fetchSemanticsNodes().isNotEmpty() }
                snapshot(screen,"english")
                ui.onNodeWithText("Settings").performClick()
                ui.onNodeWithText("Language").performClick()
                ui.onNodeWithText("Türkçe").performClick()
                awaitText("Dil")
                ui.onNodeWithText("Ana sayfa").performClick()
                ui.waitUntil(10000) { ui.onAllNodesWithContentDescription("Sigarasız, 58",substring=true).fetchSemanticsNodes().isNotEmpty() }
                snapshot(screen,"turkish")
            }
            app.devicePrefs.edit().putBoolean("lock",true).apply()
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                awaitText("Kilidi aç")
                ui.onNodeWithContentDescription("Sigarasız",substring=true).assertDoesNotExist()
                screen.onActivity {
                    Assert.assertTrue(it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE!=0)
                }
            }
        } finally { app.devicePrefs.edit().remove("language").remove("lock").apply(); language=Language.RU }
    }

    @Test
    @Config(qualifiers="ru-rRU-w400dp-h860dp-xhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun buildTenFlowAndCalendarSelection() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T11:00:46Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { glassDemo(now) } }
        fun state()=runBlocking { app.store.data.first() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            ui.onNodeWithText("Дни").assertIsSelected()
            ui.onAllNodesWithContentDescription("Без сигарет").assertCountEquals(1)
            snapshot(screen,"glass-home")
            ui.mainClock.autoAdvance=false
            try {
                for (scale in listOf(Scale.Weeks,Scale.Months,Scale.Years,Scale.Days)) {
                    ui.onNodeWithText(scale.title).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                    ui.waitUntil(5000) { state().active.first().scale==scale }
                    for(i in 0..18) {
                        ui.mainClock.advanceTimeBy(32)
                        if(System.getProperty("purehub.screens")!=null && (i==4 || System.getenv("PUREHUB_FRAMES")=="1"))
                            snapshot(screen,"scale-"+scale.ordinal+"-"+i.toString().padStart(2,'0'))
                    }
                    ui.onNodeWithText(scale.title).assertIsSelected()
                }
            } finally { ui.mainClock.autoAdvance=true }
            ui.onNodeWithText("Месяцы").performClick()
            ui.waitUntil(7000) { state().active.first().scale==Scale.Months }
            ui.onNodeWithContentDescription("Без сигарет").performClick()
            ui.waitUntil(7500) { state().selected=="smoke" }
            ui.onNodeWithText("Дни").assertIsSelected()
            snapshot(screen,"glass-goal")
            ui.onNodeWithText("Статистика").assertDoesNotExist()
            ui.onNodeWithText("Календарь").performClick()
            ui.onNodeWithText("Статистика").performClick()
            awaitText("Успешные дни")
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("Дни").performTouchInput {
                swipe(center,center.copy(y=center.y-520f),durationMillis=380)
            }
            ui.onNodeWithText("Отметить срыв").assertIsDisplayed().performClick()
            ui.onNodeWithText("Отмена").performClick()
            Assert.assertTrue(state().active[1].journal.runs.isEmpty())
            ui.onNodeWithText("Календарь").performClick()
            awaitText("Рекорд")
            ui.onNodeWithText("Без сигарет").performClick()
            ui.onNodeWithText("Без алкоголя").performClick()
            ui.waitUntil(7500) { state().selected=="alcohol" }
            snapshot(screen,"glass-calendar")
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("Месяцы").assertIsSelected()
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun buildTenEditGlassInDarkMode() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T11:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { demo(now).copy(theme=ThemeMode.Dark) } }
        fun look()=runBlocking { app.store.data.first().appearance }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Настройки")
            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Персонализация").performScrollTo().performClick()
            ui.onNodeWithText("Жидкое стекло").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Фиолетовый").aboveActions().performClick()
            ui.onNodeWithText("Тонкая настройка").aboveActions().performClick()
            ui.onNodeWithContentDescription("Размытие под панелью").aboveActions().performTouchInput { click(center.copy(x=width*.25f)) }
            ui.onNodeWithContentDescription("Блики").aboveActions().performTouchInput { click(center.copy(x=width*.77f)) }
            ui.onNodeWithText("Упростить эффекты").assertDoesNotExist()
            ui.onNodeWithContentDescription("Блики").assertExists()
            snapshot(screen,"glass-editor")
            Assert.assertFalse(look().glass)
            ui.onNodeWithText("Сохранить").performClick()
            ui.waitUntil(7000) { look().glass }
            Assert.assertEquals(RingTone.Violet,look().tint)
            Assert.assertTrue(look().frost in 15..35 && look().shine>70 && !look().reducedEffects)
            ui.onNodeWithText("Главная").performClick()
            snapshot(screen,"glass-dark")
            awardsPage()
            snapshot(screen,"glass-awards")
            ui.onNodeWithText("Настройки").performClick()
            snapshot(screen,"glass-settings")
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Поддержать автора").assertIsDisplayed().performClick()
            snapshot(screen,"glass-support")
            ui.onNodeWithText("Закрыть").performScrollTo().performClick()
        }
    }

    @Test
    @Config(qualifiers="ru-rRU-w360dp-h780dp-xhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun verifyDockRespectsSystemInsets() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val p=demo(now).copy(appearance=Appearance(glass=true))
        runBlocking { app.store.updateData { p } }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Главная")
            val y=mutableListOf<Float>()
            for(inset in listOf(0,24,48)) {
                var maxY=0
                screen.onActivity { activity ->
                    val view=activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
                    val px=(inset*view.resources.displayMetrics.density).toInt()
                    val bars=android.view.WindowInsets.Type.navigationBars()
                    val bottom=android.graphics.Insets.of(0,0,0,px)
                    val window=android.view.WindowInsets.Builder()
                        .setInsets(bars,bottom).setInsetsIgnoringVisibility(bars,bottom)
                        .setVisible(bars,inset>0).build()
                    view.dispatchApplyWindowInsets(window)
                    maxY=view.height-px
                }
                ui.waitForIdle()
                for (tab in Tab.entries) {
                    val box=ui.onNodeWithText(tab.label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    Assert.assertTrue(tab.label+" at "+box.bottom+" below "+maxY,box.bottom<=maxY+.5f)
                }
                y+=ui.onNodeWithText("Главная").fetchSemanticsNode().boundsInRoot.bottom
                snapshot(screen,"inset-"+inset)
            }
            Assert.assertEquals(48f,y[0]-y[1],1.5f)
            Assert.assertEquals(48f,y[1]-y[2],1.5f)

            ui.onNodeWithText("Настройки").performClick()
            ui.onNodeWithText("Персонализация").performScrollTo().performClick()
            fun bounds(label:String)=ui.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val nav=bounds("Настройки")
            val actions=bounds("Отмена")
            Assert.assertTrue(actions.bottom<=nav.top)
            val scroll=ui.onNode(hasScrollAction())
            val viewport=scroll.fetchSemanticsNode().boundsInRoot
            Assert.assertTrue("Scroll must extend past the fixed dock",viewport.bottom>nav.bottom)
            scroll.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f,10000f) }
            ui.waitForIdle()
            Assert.assertEquals(nav,bounds("Настройки"))
            Assert.assertEquals(actions,bounds("Отмена"))
            val speed=ui.onNodeWithText("Быстро").assertIsDisplayed()
            Assert.assertTrue(speed.fetchSemanticsNode().boundsInRoot.bottom<actions.top)
            snapshot(screen,"twelve-dock")
        }
    }

    private fun glassDemo(now:Instant)=demo(now).copy(appearance=Appearance(glass=true))
        .editHabit("smoke") { it.copy(style=CounterStyle(RingTone.Orange),journal=Journal(Saving(20000,MoneyUnit.RUB),100)) }

    @Test
    @Config(qualifiers="ru-rRU-w400dp-h860dp-xhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun oneIndicatorAcrossSwipesAndTabChanges() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T11:00:46Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { glassDemo(now) } }
        fun selectedId()=runBlocking { app.store.data.first().selected }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            fun animate(node:SemanticsNodeInteraction, name:String) {
                ui.waitForIdle()
                ui.mainClock.autoAdvance=false
                try {
                    node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                    for(i in 0..19) {
                        ui.mainClock.advanceTimeBy(32)
                        if(name=="move" && i in listOf(0,5,11)) {
                            ui.onAllNodesWithContentDescription("Без сигарет").assertCountEquals(1)
                        }
                        if(System.getProperty("purehub.screens")!=null && System.getenv("PUREHUB_FRAMES")=="1") {
                            snapshot(screen,name+"-"+i.toString().padStart(2,'0'))
                        }
                    }
                } finally { ui.mainClock.autoAdvance=true }
            }
            animate(ui.onNodeWithContentDescription("Без сигарет"),"move")
            ui.waitUntil(7000) { selectedId()=="smoke" }
            ui.onNodeWithText("58",useUnmergedTree=true).assertIsDisplayed()
            animate(ui.onNodeWithText("Календарь"),"dock")
            awaitText("Статистика")
            ui.onNodeWithText("Без сигарет").assertIsDisplayed()
            ui.onNodeWithText("Главная").performClick()
            ui.onNodeWithText("58",useUnmergedTree=true).performTouchInput { swipeRight() }
            ui.waitUntil(7000) { selectedId()=="alcohol" }
            ui.onNodeWithText("650",useUnmergedTree=true).assertIsDisplayed()
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun elevenNewCounterStyleGoalAndGuard() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { demo(now) } }
        fun data()=runBlocking { app.store.data.first() }
        fun tap(text:String) { ui.onNodeWithText(text).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            val dock=ui.onNodeWithText("Главная").fetchSemanticsNode().boundsInRoot
            ui.onNodeWithContentDescription("Новый счётчик").performClick()
            tap("Своя привычка")
            ui.onNodeWithText("Сохранить").assertIsNotEnabled()
            ui.onNode(hasSetTextAction()).performTextInput("Чтение")
            tap("Значок и кольцо")
            ui.onNodeWithContentDescription("Книга").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Мята").performScrollTo().performClick()
            ui.onNodeWithText("Тонкое").performScrollTo().performClick()
            snapshot(screen,"eleven-style")
            Assert.assertEquals(dock,ui.onNodeWithText("Главная").fetchSemanticsNode().boundsInRoot)
            tap("Поддержка")
            tap("Продолжить правку")
            ui.onNodeWithText("Личная цель").performScrollTo().performClick()
            tap("100")
            ui.onAllNodesWithText("Сохранить").onLast().performClick()
            Assert.assertEquals(3,data().active.size)
            screen.recreate()
            awaitText("Чтение")
            ui.onNodeWithContentDescription("Книга").assertIsSelected()
            tap("Сохранить")
            ui.waitUntil(10000) { data().active.size==4 }
            val added=data().active.last()
            Assert.assertEquals("Чтение",added.label)
            Assert.assertEquals(100,added.journal.target)
            Assert.assertEquals(CounterStyle(RingTone.Mint,Weight.Thin,Symbol.Book),added.style)
            awaitText("Дни")
            ui.onNodeWithText(added.dateLabel).performClick()
            ui.onNodeWithText("Сохранить").assertIsNotEnabled()
            ui.onNode(hasSetTextAction()).performTextReplacement("Другое")
            ui.onNodeWithContentDescription("Назад").performClick()
            tap("Не сохранять")
            awaitText("Дни")
            Assert.assertEquals("Чтение",data().active.last().name)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun elevenAppearancePreviewAndCancel() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { glassDemo(now).copy(selected="smoke",appearance=Appearance(glass=true,showSavings=true)) } }
        fun data()=runBlocking { app.store.data.first() }
        fun tap(text:String) { ui.onNodeWithText(text).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            snapshot(screen,"eleven-home")
            tap("Настройки")
            tap("Персонализация")
            ui.onNodeWithText("Сохранить").assertIsNotEnabled()
            ui.onNodeWithContentDescription("Молочный").aboveActions().performClick()
            ui.onNodeWithText("Личная цель").aboveActions().performClick()
            snapshot(screen,"eleven-milk")
            tap("Отмена")
            Assert.assertNull(data().appearance.neutral)
            Assert.assertTrue(data().appearance.showGoal)
            tap("Персонализация")
            ui.onNodeWithContentDescription("Графитовый").aboveActions().performClick()
            ui.onNodeWithText("Экономия").aboveActions().performClick()
            tap("Сохранить")
            ui.waitUntil(7000) { data().appearance.neutral==Neutral.Graphite }
            tap("Главная")
            ui.onNodeWithText("Личная цель").assertExists()
            ui.onNodeWithText("Сэкономлено за",substring=true).assertDoesNotExist()
            Assert.assertNotNull(data().active[1].journal.saving)
            ui.onNodeWithText("Мне трудно").performScrollTo().performClick()
            tap("Подышать · 5 минут")
            tap("Завершить")
            ui.onNodeWithText("Мне стало легче").assertExists()
            tap("Мне стало легче")
            Assert.assertTrue(data().active[1].journal.runs.isEmpty())
            ui.onNodeWithText("Мои достижения").performScrollTo().performClick()
            ui.onNodeWithText("Предстоящие награды").assertExists()
            ui.onNodeWithText("Личная цель").assertDoesNotExist()
            ui.onNodeWithText("Статистика").assertDoesNotExist()
            snapshot(screen,"eleven-awards")
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun elevenKeepMoodWithoutNoteAndRememberScroll() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { glassDemo(now).copy(selected="smoke",theme=ThemeMode.Dark,
            appearance=Appearance(glass=true,neutral=Neutral.Black)) } }
        fun habit()=runBlocking { app.store.data.first().active[1] }
        fun tap(text:String) { ui.onNodeWithText(text).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            tap("Календарь")
            ui.onNodeWithContentDescription("26 декабря 2026, Успешный день").performClick()
            ui.onNodeWithText("Сохранить").assertIsNotEnabled()
            ui.onNodeWithContentDescription("Хорошо").performClick()
            snapshot(screen,"eleven-day")
            tap("Сохранить")
            ui.waitUntil(7000) { habit().journal.moods["2026-12-26"]==Mood.Good }
            ui.onNodeWithContentDescription("26 декабря 2026, Успешный день, Хорошо").performClick()
            ui.onNodeWithContentDescription("Хорошо").assertIsSelected()
            ui.onNode(hasSetTextAction()).performTextInput("Прогулка")
            tap("Поддержка")
            tap("Не сохранять")
            Assert.assertTrue(habit().journal.notes.isEmpty())
            tap("Календарь")
            snapshot(screen,"eleven-calendar")
            tap("Статистика")
            ui.onNodeWithText("100%").assertExists()
            snapshot(screen,"eleven-stats")
            ui.onNodeWithText("Поделиться достижением").performScrollTo()
            val pos=ui.onNodeWithText("Поделиться достижением").fetchSemanticsNode().boundsInRoot.top
            tap("Главная")
            tap("Календарь")
            Assert.assertEquals(pos,ui.onNodeWithText("Поделиться достижением").fetchSemanticsNode().boundsInRoot.top,2f)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun twelveHabitSymbolsAndGlassPreview() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T07:55:46Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val base=glassDemo(now).copy(selected="smoke",habits=listOf(
            Habit("alcohol",true,now.epochSecond-650*DAY-28000,style=CounterStyle(RingTone.Mint,symbol=Symbol.Sprout)),
            Habit("smoke",true,now.epochSecond-60*DAY-28546,style=CounterStyle(RingTone.Orange),
                journal=Journal(target=90,saving=Saving(20000,MoneyUnit.RUB))),
            Habit("sugar",true,now.epochSecond-9*DAY,style=CounterStyle(RingTone.Pink))))
        fun state()=runBlocking { app.store.data.first() }
        runBlocking { app.store.updateData { base } }
        fun tap(label:String) { ui.onNodeWithText(label).performClick() }
        fun icon(name:String)=ui.onNodeWithTag("habit-icon-"+name,useUnmergedTree=true).assertIsDisplayed()
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            icon("smoke-Smoke")
            snapshot(screen,"twelve-home")
            tap("Календарь")
            icon("smoke-Smoke")
            tap("Без сигарет")
            ui.onNode(hasText("Без сигарет").and(isSelected())).assertIsDisplayed()
            icon("alcohol-Sprout")
            icon("sugar-Cake")
            tap("Без алкоголя")
            ui.waitUntil(7000) { state().selected=="alcohol" }
            ui.waitForIdle()
            icon("alcohol-Sprout")
            snapshot(screen,"twelve-calendar")
            tap("Статистика")
            icon("alcohol-Sprout")
            awardsPage()
            icon("alcohol-Sprout")
            tap("Без алкоголя")
            tap("Без сигарет")
            ui.waitUntil(7000) { state().selected=="smoke" }
            snapshot(screen,"twelve-awards")
            for (tone in Neutral.entries) {
                val before=state().appearance
                tap("Настройки")
                tap("Персонализация")
                ui.onNodeWithContentDescription(tone.label).aboveActions().performClick()
                ui.onNodeWithContentDescription(tone.label).assertIsSelected()
                Assert.assertEquals(before,state().appearance)
                if(tone==Neutral.Silver) snapshot(screen,"twelve-settings")
                tap("Сохранить")
                ui.waitUntil(7000) { state().appearance.neutral==tone }
                tap("Главная")
                awaitText("Дни")
                icon("smoke-Smoke")
                snapshot(screen,"twelve-"+tone.name)
            }
            screen.recreate()
            awaitText("Дни")
            icon("smoke-Smoke")
            Assert.assertEquals(Neutral.Black,state().appearance.neutral)
        }
    }

    @Test
    fun twelveSoftTapRespectsSwitchEvenForExistingGestureCallback() {
        val calls=mutableListOf<Int>()
        val enabled=androidx.compose.runtime.mutableStateOf(true)
        lateinit var initialTap:()->Unit
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { host ->
                val detector=object:android.view.View(host) {
                    override fun performHapticFeedback(feedbackConstant:Int):Boolean {
                        calls.add(feedbackConstant)
                        // A device that cannot reproduce a soft tick may decline.
                        return false
                    }
                }
                host.setContent {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalView provides detector) {
                        PureHUBTheme(false,enabled.value) {
                            val savedTap=pulse()
                            androidx.compose.runtime.DisposableEffect(Unit) {
                                initialTap=savedTap
                                onDispose {}
                            }
                        }
                    }
                }
            }
            ui.runOnIdle {
                initialTap()
                initialTap()
                Assert.assertEquals(listOf(android.view.HapticFeedbackConstants.SEGMENT_FREQUENT_TICK),calls)
                enabled.value=false
            }
            ui.waitForIdle()
            org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(200))
            ui.runOnIdle {
                initialTap()
                Assert.assertEquals(1,calls.size)
                enabled.value=true
            }
            ui.waitForIdle()
            ui.runOnIdle {
                initialTap()
                Assert.assertEquals(listOf(touchEffect(),touchEffect()),calls)
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun thirteenHomeCalendarAndEconomy() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T10:18:02Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val state=glassDemo(now).copy(selected="smoke",appearance=Appearance().switchStyle(true))
            .editHabit("alcohol") { it.copy(journal=Journal(saving=Saving(550,MoneyUnit.USD))) }
        runBlocking {app.store.updateData {state}}
        fun tap(label:String) { ui.onNodeWithText(label).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            ui.onNodeWithText("Сэкономлено за",substring=true).assertDoesNotExist()
            snapshot(screen,"thirteen-home")
            ui.onNodeWithContentDescription("Без сигарет,",substring=true).performTouchInput { longClick() }
            awaitText("Счётчик")
            tap("Отмена")
            awaitText("Дни")
            tap("Календарь")
            ui.onNodeWithText("Сегодня").assertDoesNotExist()
            ui.onNodeWithContentDescription("Предыдущий месяц").performClick()
            ui.onNodeWithText("Сегодня").assertIsDisplayed()
            snapshot(screen,"thirteen-month")
            tap("Сегодня")
            ui.onNodeWithText("Сегодня").assertDoesNotExist()
            ui.onNodeWithContentDescription("Следующий месяц").assertIsNotEnabled()
            tap("Статистика")
            ui.onNodeWithText("Поделиться достижением").performScrollTo()
            ui.onNode(hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f,10000f) }
            ui.onNodeWithText("По всем активным счётчикам").assertIsDisplayed()
            ui.onNodeWithText(Saving(20000,MoneyUnit.RUB).amount(365)).assertIsDisplayed()
            snapshot(screen,"thirteen-savings")
            tap("Экономия за всё время")
            ui.onNodeWithText("Прежние траты в день").assertExists()
            tap("Отмена")
            ui.onNode(hasText("Календарь").and(hasAnySibling(hasText("Поддержка")))).performClick()
            ui.onNodeWithText("Успешные дни за всё время").assertIsDisplayed()
            tap("Без сигарет")
            tap("Без сладкого")
            awaitText("Без сладкого")
            if(ui.onAllNodesWithText("Учёт экономии").fetchSemanticsNodes().isEmpty()) tap("Статистика")
            awaitText("Учёт экономии")
            ui.onNode(hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f,10000f) }
            ui.onNodeWithText("Учёт экономии").assertIsDisplayed().performClick()
            awaitText("Прежние траты в день")
            ui.onNode(hasSetTextAction()).performTextInput("15")
            tap("Сохранить")
            ui.waitUntil(8000) {runBlocking {app.store.data.first()}.active.last().journal.saving?.minor==1500L}
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun thirteenStyleFeedbackAndRestore() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T10:18:02Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking {app.store.updateData {glassDemo(now).copy(selected="smoke")}}
        fun data()=runBlocking {app.store.data.first()}
        fun tap(label:String) { ui.onNodeWithText(label).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            tap("Настройки")
            tap("Виброотклик")
            tap("Обычный")
            ui.waitUntil(8000) {data().feedback==Feedback.Normal}
            tap("Персонализация")
            ui.onNodeWithContentDescription("Чистый белый").aboveActions().performClick()
            ui.onNodeWithContentDescription("Прозрачность панели").assertDoesNotExist()
            ui.onNodeWithText("Тонкая настройка").aboveActions().performClick()
            ui.onNodeWithContentDescription("Прозрачность панели").aboveActions()
            ui.onNodeWithText("65%").assertIsDisplayed()
            snapshot(screen,"thirteen-tuning")
            ui.onNodeWithContentDescription("Блики").aboveActions()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(31f) }
            ui.onNodeWithContentDescription("Графитовый").aboveActions().performClick()
            ui.onNodeWithContentDescription("Чистый белый").aboveActions().performClick()
            ui.onNodeWithText("31%").assertExists()
            tap("Сохранить")
            ui.waitUntil(8000) { data().appearance.shine==31 }
            screen.recreate()
            awaitText("Персонализация")
            tap("Персонализация")
            ui.onNodeWithText("Тонкая настройка").aboveActions().performClick()
            ui.onNodeWithText("Сбросить настройки оттенка").aboveActions().performClick()
            ui.onNodeWithText("75%").assertExists()
            ui.onNodeWithText("Сбросить оформление").aboveActions().performClick()
            tap("Сбросить")
            ui.onNodeWithText("Классика").assertIsSelected()
            tap("Отмена")
            Assert.assertEquals(31,data().appearance.shine)
            ui.onNodeWithText("О приложении").performScrollTo()
            ui.onNode(hasText("Настройки").and(isSelected())).performClick()
            ui.onNodeWithText("Уведомления").assertIsDisplayed()
        }
    }

    @Test fun thirteenDeviceSessionAcrossActivitiesAndLocks() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T10:18:02Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking {app.store.updateData {glassDemo(now)}}
        val manager=app.getSystemService(android.app.KeyguardManager::class.java)
        val keyguard=org.robolectric.Shadows.shadowOf(manager)
        keyguard.setIsDeviceSecure(true)
        app.devicePrefs.edit().putBoolean("lock",true).apply()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                awaitText("Разблокировать")
                screen.onActivity {
                    Assert.assertTrue(it.guard.locked)
                    Assert.assertTrue(it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE!=0)
                    app.session.grant(app.session.epoch)
                }
                awaitText("Дни")
                screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                awaitText("Дни")
                screen.recreate()
                awaitText("Дни")
                screen.onActivity { Assert.assertFalse(it.guard.locked) }
                screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                keyguard.setIsDeviceLocked(true)
                screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                awaitText("Разблокировать")
                keyguard.setIsDeviceLocked(false)
                screen.onActivity { app.session.grant(app.session.epoch) }
                awaitText("Дни")
                app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_USER_PRESENT))
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                awaitText("Разблокировать")
            }
        } finally {
            keyguard.setIsDeviceLocked(false)
            app.devicePrefs.edit().remove("lock").apply()
            app.session.revoke()
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenCatalogue() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-28T10:18:02Z")
        val old=language
        try {
        for(lang in Language.entries) {
        language=lang
        val sample=galleryExample(now)
        for(f in WidgetFormat.entries) {
            val look=newLook(f)
            val data=sample.configure(14,sample.sampleRows(f),look)
            val size=f.normalSize()
            val v=app.widgetViews(data,14,f,now).apply(app,android.widget.FrameLayout(app))
            render((if(lang==Language.RU) "catalog-" else "catalog-"+lang.code+"-")+f.name,v,size.width*3,size.height*3)
            Assert.assertEquals(look.showCaption,v.findViewById<android.view.View>(R.id.widget_label).isShown ||
                v.findViewById<android.view.View>(R.id.widget_label).visibility==android.view.View.VISIBLE)
        }
        }
        } finally { language=old }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenHubJournalAndPractice() {
        val app=setupFourteen()
        fun smoke()=runBlocking { app.store.data.first().active[1] }
        val previous=smoke()
        fun tap(s:String) { ui.onNodeWithText(s).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            snapshot(screen,"fourteen-home")
            ui.onNodeWithText("Мне трудно").performScrollTo().performClick()
            ui.onNodeWithText("Переждать тягу").assertIsDisplayed()
            ui.onNodeWithText("Без сигарет").assertExists()
            snapshot(screen,"fourteen-support")
            tap("Переждать тягу")
            tap("3")
            tap("Начать · 3 мин")
            tap("Пауза")
            tap("Продолжить")
            tap("Завершить")
            tap("Сделать запись")
            ui.onNodeWithContentDescription("Хорошо").performClick()
            ui.onNode(hasSetTextAction()).performTextInput("Помогла прогулка")
            tap("Сохранить")
            ui.waitUntil(7000) { smoke().journal.notes["2026-12-28"]=="Помогла прогулка" }
            Assert.assertEquals(previous.epoch,smoke().epoch)
            Assert.assertTrue(smoke().journal.runs.isEmpty())
            Assert.assertEquals(Mood.Good,smoke().journal.moods["2026-12-28"])
            tap("Дневник")
            ui.onNodeWithText("Помогла прогулка").assertExists()
            tap("Отмена")
            tap("Подышать · 5 минут")
            snapshot(screen,"fourteen-breath")
            tap("Завершить")
            tap("Мне стало легче")
            tap("Мой прогресс")
            tap("Открыть статистику")
            ui.onNodeWithText("100%").assertExists()
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenReasonsAndLetter() {
        val app=setupFourteen()
        fun personal()=runBlocking { app.store.data.first().active[1].support }
        fun tap(s:String) { ui.onNodeWithText(s).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            tap("Поддержка")
            tap("Мои причины")
            tap("Добавить причину")
            ui.onNode(hasSetTextAction()).performTextInput("Свобода выбора")
            tap("Добавить причину")
            ui.onAllNodes(hasSetTextAction()).onLast().performTextInput("Больше времени")
            ui.onNodeWithContentDescription("Выше 2").performClick()
            snapshot(screen,"fourteen-reasons")
            tap("Сохранить")
            ui.waitUntil(7000) { personal().reasons.size==2 }
            Assert.assertEquals("Больше времени",personal().reasons.first())
            tap("Письмо себе")
            ui.onNode(hasSetTextAction()).performTextInput("Вспомни, как ты начал.")
            tap("Главная")
            tap("Сохранить и выйти")
            awaitText("Дни")
            ui.waitUntil(7000) { personal().letter.isNotBlank() }
            tap("Поддержка")
            tap("Письмо себе")
            ui.onNodeWithText("Вспомни, как ты начал.").assertExists()
            tap("Изменить")
            ui.onNode(hasSetTextAction()).performTextReplacement("Черновик")
            tap("Отмена")
            Assert.assertEquals("Вспомни, как ты начал.",personal().letter)
            tap("Без сигарет")
            tap("Без алкоголя")
            ui.waitUntil(7000) { runBlocking { app.store.data.first().selected }=="alcohol" }
            tap("Письмо себе")
            ui.onNodeWithText("Вспомни, как ты начал.").assertDoesNotExist()
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenYearGalleryAndConstructor() {
        setupFourteen()
        fun tap(s:String) { ui.onNodeWithText(s).performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Дни")
            tap("Календарь")
            tap("Год")
            snapshot(screen,"fourteen-year")
            ui.onNodeWithText("Ноя",substring=true).performClick()
            ui.onNodeWithText("Ноябрь 2026").assertExists()
            tap("Сегодня")
            snapshot(screen,"fourteen-calendar")
            tap("Настройки")
            tap("Виджеты")
            ui.waitUntil(10000) { ui.onAllNodesWithTag("preview-Pair").fetchSemanticsNodes().isNotEmpty() }
            snapshot(screen,"fourteen-gallery")
            Assert.assertTrue(ui.onAllNodesWithText("Добавить").fetchSemanticsNodes().size in 1..8)
            ui.onNodeWithTag("gallery").performScrollToKey("Square")
            ui.onNodeWithTag("add-Square").performClick()
            ui.onNodeWithText("Привычки · 3 из 3").assertExists()
            snapshot(screen,"fourteen-setup")
            ui.onNodeWithText("Подпись под стеклом").performScrollTo().performClick()
            ui.onNodeWithText("Сбросить").performScrollTo().performClick()
            ui.onNodeWithText("Отмена").performClick()
            ui.onNodeWithTag("add-Square").assertIsDisplayed()
            ui.onNodeWithTag("gallery").performScrollToIndex(0)
            ui.onNodeWithText("Все дизайны · 9").assertExists()
        }
    }

    @Test fun fourteenOpenOldEventAndNewNotificationActions() {
        val app=setupFourteen()
        fun open(id:String,dest:Extra?,title:String) {
            val intent=org.robolectric.Shadows.shadowOf(app.openPage(id,dest)).savedIntent
            ActivityScenario.launch<MainActivity>(intent).use {
                awaitText(title)
                ui.onNodeWithText(title).assertExists()
            }
        }
        open(TIMER_ID,null,"До отпуска")
        open("alcohol",Extra.Achievements,"Полученные награды")
        open("smoke",Extra.Motivation,"Следующая")
        open("not-a-habit",Extra.Motivation,"Счётчик недоступен")
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenOverflowAndCaption() {
        val app=setupFourteen()
        val now=app.clock.instant()
        val sample=galleryExample(now)
        val f=WidgetFormat.Large
        val p=sample.configure(42,sample.sampleRows(f),newLook(f).copy(showCaption=true,caption="Мой путь"))
        fun views(w:Int,h:Int)=app.widgetViews(p,42,f,now,size=WidgetSize(w,h))
        val row=views(250,110).apply(app,android.widget.FrameLayout(app))
        Assert.assertEquals("Мой путь",row.findViewById<android.widget.TextView>(R.id.widget_label).text.toString())
        val overflow=row.findViewById<android.widget.TextView>(R.id.overflow_rows)
        Assert.assertTrue(overflow.text.startsWith("+") && overflow.hasOnClickListeners())
        render("fourteen-compact",row,750,330)
        views(300,230).reapply(app,row)
        Assert.assertEquals(android.view.View.GONE,overflow.visibility)
        Assert.assertEquals(android.view.View.VISIBLE,row.findViewById<android.view.View>(R.id.row5).visibility)
        val cleared=p.copy(habits=emptyList())
        Assert.assertNotNull(app.widgetViews(cleared,42,f,now).apply(app,android.widget.FrameLayout(app)).findViewById<android.view.View>(R.id.pick))
    }


    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenWidgetsAtBootAndAfterDeletion() {
        val app=setupFourteen()
        val manager=android.appwidget.AppWidgetManager.getInstance(app)
        val host=org.robolectric.Shadows.shadowOf(manager)
        val a=host.createWidget(Wide::class.java,R.layout.empty_widget)
        val b=host.createWidget(Wide::class.java,R.layout.empty_widget)
        val q=host.createWidget(QuoteWidget::class.java,R.layout.empty_widget)
        val settings=newLook(WidgetFormat.Wide)
        val state=runBlocking {
            app.sync { it.configure(a,listOf("alcohol"),settings.copy(caption="A"))
                .configure(b,listOf("smoke","sugar"),settings.copy(caption="B"))
                .configure(q,listOf("smoke"),newLook(WidgetFormat.Quote)) }
            app.store.data.first()
        }
        fun label(id:Int,view:Int=R.id.widget_label)=host.getViewFor(id).findViewById<android.widget.TextView>(view).text.toString()
        Assert.assertEquals("A",label(a))
        Assert.assertEquals("B",label(b))
        Assert.assertEquals("Без сигарет",label(b,R.id.name1))
        Assert.assertTrue(label(q,R.id.quote_text) in state.active[1].notes())
        listOf(android.content.Intent.ACTION_BOOT_COMPLETED,android.content.Intent.ACTION_TIMEZONE_CHANGED,
            android.content.Intent.ACTION_DATE_CHANGED).forEach { action ->
            Wake().onReceive(app,android.content.Intent(action))
        }
        runBlocking { Assert.assertTrue(app.sync()) }
        Assert.assertEquals(state.widgets,runBlocking { app.store.data.first() }.widgets)
        val first=app.rendered[b]
        runBlocking { app.sync { p -> p.editHabit("smoke") { it.copy(support=PersonalSupport(letter="Текст")) } } }
        Assert.assertSame(first,app.rendered[b])
        Assert.assertFalse(label(q,R.id.quote_text).contains("Текст"))
        Wide().onDeleted(app,intArrayOf(a))
        ui.waitUntil(5000) { runBlocking { a !in app.store.data.first().looks } }
        Assert.assertEquals("B",label(b))
        Assert.assertEquals(state.looks[b],runBlocking { app.store.data.first() }.looks[b])
    }

    @Test @Config(qualifiers="ru-rRU-w320dp-h640dp-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun fourteenNarrowSupportAndReducedMotion() {
        val app=setupFourteen()
        runBlocking { app.store.updateData { p -> p.copy(theme=ThemeMode.Amoled,
            appearance=p.appearance.copy(reducedEffects=true)) } }
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                awaitText("Дни")
                ui.onNodeWithText("Поддержка").performClick()
                ui.onNodeWithText("Подышать · 5 минут").assertIsDisplayed()
                ui.onNodeWithText("Переждать тягу").assertIsDisplayed()
                snapshot(screen,"fourteen-narrow")
                ui.onNodeWithText("Подышать · 5 минут").performClick()
                ui.onNodeWithText("Пауза").performScrollTo().performClick()
                screen.recreate()
                awaitText("Продолжить")
                ui.onNodeWithText("Продолжить").performScrollTo().performClick()
                ui.onNodeWithText("Пауза").assertExists()
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }
}


// The first launch opens an unconfigured picker, unlike the existing-user
// scenarios. Isolate the new-task window, keyboard and notification state.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w400dp-h860dp-xxhdpi")
class FirstRunTest : ComposeScenario() {
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun buildNinePickerSettingsAndNotifications() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        runBlocking { app.store.updateData { Prefs() } }
        fun state()=runBlocking { app.store.data.first() }
        fun tap(text:String) { ui.onNodeWithText(text).performClick() }
        fun back() { ui.onNodeWithContentDescription("Назад").performClick() }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            awaitText("Выбери привычки")
            snapshot(screen,"first-choice")
            tap("Своя привычка")
            ui.onNode(hasSetTextAction()).performTextInput("Ходьба")
            ui.onNodeWithText("Начать отсчёт").performScrollTo().performClick()
            awaitText("Настройки")
            Assert.assertEquals("Ходьба",state().active.single().label)
            tap("Настройки")
            snapshot(screen,"preferences")
            tap("Счётчики · 1 из 5")
            snapshot(screen,"manager")
            back()
            tap("Уведомления")
            snapshot(screen,"alerts")
            tap("Привычки")
            tap("Ходьба")
            tap("Напоминание")
            tap("Понедельник")
            snapshot(screen,"individual")
            back();back()
            tap("Поздравления")
            tap("Получать поздравления")
            tap("Ходьба")
            tap("7 дней")
            snapshot(screen,"congratulations")
            back();back()
            tap("Ежедневная сводка")
            tap("Включить сводку")
            tap("Ходьба")
            Assert.assertFalse(state().daily || state().awards || state().active.single().alerts.reminder)
            tap("Сохранить")
            ui.waitUntil(8000) { state().daily }
            Assert.assertTrue(state().awards && state().summary.isEmpty())
            val options=state().active.single().alerts
            Assert.assertTrue(options.reminder && 1 !in options.weekdays && 1 in options.disabled)
            ui.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            ui.onNodeWithText("Ежедневная копия").performScrollTo().performClick()
            tap("Отмена")
            Assert.assertFalse(app.devicePrefs.contains("auto-folder"))
            ui.onNodeWithText("Поддержать автора").performScrollTo().performClick()
            ui.onNodeWithText("BNB Smart Chain").assertExists()
            ui.onNodeWithText("Написать автору").assertDoesNotExist()
            snapshot(screen,"support")
            ui.onNodeWithContentDescription("QR-код адреса кошелька").assertIsDisplayed()
            ui.onNodeWithText("0x8af434C1d2483b71D53b63a5190B350fc3690F85").assertExists()
            ui.onNodeWithText("Копировать адрес").performScrollTo().performClick()
            ui.onNodeWithText("Скопировано").assertExists()
            val clip=app.getSystemService(android.content.ClipboardManager::class.java)
            Assert.assertEquals(TIP_ADDRESS,clip.primaryClip!!.getItemAt(0).text.toString())
            ui.onNodeWithText("Поделиться реквизитами").performScrollTo().performClick()
            val chooser=org.robolectric.Shadows.shadowOf(app).nextStartedActivity
            Assert.assertEquals(android.content.Intent.ACTION_CHOOSER,chooser.action)
            val share=requireNotNull(chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT,android.content.Intent::class.java))
            Assert.assertEquals(android.content.Intent.ACTION_SEND,share.action)
            Assert.assertEquals(TIP_ADDRESS,share.getStringExtra(android.content.Intent.EXTRA_TEXT)!!.lines()[1])
            ui.onNodeWithText("Закрыть").performScrollTo().performClick()
        }
    }
}
