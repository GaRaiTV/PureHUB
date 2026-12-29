package local.purehub.app

import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File
import java.time.*

/** JVM comparison only. Run this class alone in a fresh worker for each build. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="ru-rRU-w400dp-h860dp-xxhdpi")
class PairedComparisonTest {
    @get:Rule val ui=createEmptyComposeRule()
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun sameDeviceProfile() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val time=Instant.parse("2026-12-28T10:18:02Z")
        app.clock=Clock.fixed(time,ZoneOffset.UTC)
        val entries=listOf("alcohol","smoke","sugar","custom-a","custom-b")
        val formats=listOf(WidgetFormat.Wide,WidgetFormat.Square,WidgetFormat.Large,WidgetFormat.Timer,WidgetFormat.Ring)
        val base=Prefs(ready=true,appearance=Appearance(glass=true),habits=entries.mapIndexed { i,id ->
            Habit(id,true,time.epochSecond-listOf(652,60,14,7,3)[i]*DAY-3600,name=if(i>=3) "Тест $i" else "")
        },countdown=Countdown("Событие",time.epochSecond-DAY*20,time.epochSecond+DAY*15,"UTC"))
        val p=formats.foldIndexed(base) { i,s,f -> s.configure(i+20,entries,WidgetLook(format=f)) }
        runBlocking { app.store.updateData { p } }
        val runtimes=mutableListOf<Long>()
        val heaps=mutableListOf<Long>()
        val renders=mutableListOf<Long>()
        val preparation=mutableListOf<Long>()
        val application=mutableListOf<Long>()
        val runtime=Runtime.getRuntime()
        val parent=FrameLayout(app)
        repeat(18) {
            val before=System.nanoTime()
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.waitUntil(15000) { ui.onAllNodesWithText("Дни").fetchSemanticsNodes().isNotEmpty() }
                ui.waitForIdle()
                runtimes+=(System.nanoTime()-before)/1000000
                System.gc()
                heaps+=(runtime.totalMemory()-runtime.freeMemory())/1048576
                val start=System.nanoTime()
                val views=formats.mapIndexed { i,f -> app.widgetViews(p,i+20,f,time) }
                val ready=System.nanoTime()
                views.forEach { view -> view.apply(app,parent) }
                val end=System.nanoTime()
                renders+=(end-start)/1000
                preparation+=(ready-start)/1000
                application+=(end-ready)/1000
            }
        }
        val alerts=mutableListOf<Instant>()
        var instant=time
        var state=p
        while(alerts.size<200) {
            val transaction=plan(state,state,instant,ZoneOffset.UTC,false)
            state=transaction.prefs
            instant=transaction.wake ?: break
            if(instant>time.plusSeconds(DAY)) break
            alerts.add(instant)
        }
        Assert.assertTrue(alerts.size<200)
        System.getProperty("purehub.screens")?.let { path ->
            val folder=File(path).apply {mkdirs()}
            folder.resolve("paired.txt").writeText(
                "activity_ms=$runtimes\nheap_mib=$heaps\nfive_views_us=$renders\nwakes=$alerts\nprep_us=$preparation\napply_us=$application\n")
        }
    }
}
