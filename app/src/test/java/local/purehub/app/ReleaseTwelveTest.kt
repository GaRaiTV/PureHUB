package local.purehub.app

import android.view.HapticFeedbackConstants
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ReleaseTwelveTest {
    private val now=Instant.parse("2026-12-28T07:00:00Z")
    private val h=Habit("smoke",true,now.epochSecond-60*DAY,zone="UTC")
    private val custom=h.copy(style=CounterStyle(RingTone.Mint,symbol=Symbol.Sprout))

    @Test fun softFeedbackHonorsPreferenceAndFiltersDuplicateTaps() {
        val taps=TouchGate()
        assertEquals(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK,touchEffect())
        assertFalse(taps.accept(false,0))
        assertTrue(taps.accept(true,0))
        assertFalse(taps.accept(true,1))
        assertFalse(taps.accept(true,89))
        assertTrue(taps.accept(true,90))
        assertFalse(taps.accept(false,200))
        assertTrue(taps.accept(true,201))
    }

    @Test fun builtInAndPersonalIconsUseTheSameResolver() {
        assertEquals(Mark.Smoke,h.mark)
        assertEquals(Mark.Glass,h.copy(id="alcohol").mark)
        assertEquals(Mark.Cake,h.copy(id="sugar").mark)
        assertEquals(Mark.Star,h.copy(id="custom-a").mark)
        assertEquals(Mark.Sprout,custom.mark)
        Symbol.entries.filter { it!=Symbol.Default }.forEach {
            val named=h.copy(style=CounterStyle(symbol=it))
            assertEquals(it.name,named.mark.name)
        }
    }

    @Test fun neutralGlassKeepsContrastInBothThemes() {
        for (dark in listOf(false,true)) {
            val colors=Neutral.entries.map { choice ->
                val look=Appearance(glass=true,neutral=choice)
                val palette=glassColors(look,dark,false)
                assertEquals(dark,look.copy(glass=false).darkScene(dark))
                for (shade in listOf(palette.ground,palette.sheet,palette.upper,palette.lower)) {
                    val ratio=if(look.darkScene(dark)) 1.05f/(shade.luminance()+.05f)
                              else (shade.luminance()+.05f)/.05f
                    assertTrue("$choice $dark $shade $ratio",ratio>=4.5f)
                }
                assertEquals(Color.Black,glassColors(look,true,true).ground)
                palette
            }
            assertEquals(5,colors.distinctBy { it.ground }.size)
            assertEquals(5,colors.distinctBy { it.sheet }.size)
        }
    }

    @Test fun currentFormatPreservesToneSymbolGlassAndFeedback() {
        val state=Prefs(ready=true,haptic=false,selected=h.id,
            appearance=Appearance(glass=true,neutral=Neutral.Graphite,frost=28))
            .update(custom).configure(7,listOf(h.id),WidgetLook(format=WidgetFormat.Pair))
        val bytes=Backup.encode(state)
        assertTrue(bytes.decodeToString().contains("PureHUB/8"))
        val restored=Backup.restore(state,Backup.decode(bytes.inputStream(),now))
        assertEquals(state.appearance,restored.appearance)
        assertFalse(restored.haptic)
        assertEquals(custom.style,restored.rows(7).single().style)
        assertEquals(Mark.Sprout,restored.active.single().mark)
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun privateExportHidesTheChosenHabitIconToo() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val alternative=h.copy(style=h.style.copy(symbol=Symbol.Heart))
        for(show in listOf(false,true)) {
            val a=renderCard(app,h,now,ShareSize.Square,show)
            val b=renderCard(app,alternative,now,ShareSize.Square,show)
            assertEquals(!show,a.sameAs(b))
            a.recycle()
            b.recycle()
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun changingIconUpdatesReusedWidgetRows() {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val f=WidgetFormat.Square
        val p=Prefs(ready=true).update(h).configure(2,listOf(h.id),WidgetLook(format=f))
        val view=app.widgetViews(p,2,f,now).apply(app,android.widget.FrameLayout(app))
        val image=view.findViewById<android.widget.ImageView>(R.id.habit_icon1)
        fun graphic()=(image.drawable as android.graphics.drawable.BitmapDrawable).bitmap
        val previous=graphic()
        app.widgetViews(p.update(custom),2,f,now).reapply(app,view)
        assertFalse(previous.sameAs(graphic()))
        assertTrue(custom.artwork(false).sameAs(graphic()))
        assertEquals(h.label,view.findViewById<android.widget.TextView>(R.id.name1).text.toString())
    }
}
