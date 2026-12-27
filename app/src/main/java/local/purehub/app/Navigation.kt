package local.purehub.app

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*

val DockSpace:Dp
    @Composable get() = 86.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()

// The scene is recorded once, then only its bottom edge is replayed with blur.
// All navigation controls are drawn afterwards so their labels stay sharp.
@Composable
fun NavigationSurface(selected: Tab, change: (Tab) -> Unit, nested:Boolean=false, content: @Composable BoxScope.() -> Unit) {
    val scene = rememberGraphicsLayer()
    val mist = rememberGraphicsLayer()
    val events = remember { Channel<Unit>(Channel.CONFLATED) }
    val observer = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) events.trySend(Unit)
                return Offset.Zero
            }
        }
    }
    var scrolling by remember { mutableStateOf(false) }
    LaunchedEffect(events) {
        events.receiveAsFlow().collectLatest {
            scrolling = true
            delay(130)
            scrolling = false
        }
    }
    val look=LocalAppearance.current
    val speed=look.speed
    val lift by animateFloatAsState(if (scrolling && !look.reducedEffects) 1f else 0f,
        tween(speed.duration(if(scrolling) 150 else 420)),label="Scroll mist")
    val blur=with(LocalDensity.current) {
        (if(look.glass) (look.frost*.2f).dp else 12.dp).toPx()
    }
    val effect=remember(blur,look.reducedEffects) {
        if(Build.VERSION.SDK_INT>=31 && !look.reducedEffects && blur>0f) BlurEffect(blur,blur,TileMode.Clamp) else null
    }
    val insets=WindowInsets.safeDrawing
    val previous=remember { mutableStateOf(selected) }
    val enter=remember(selected) { Animatable((previous.value.ordinal-selected.ordinal).coerceIn(-1,1).toFloat()) }
    LaunchedEffect(selected) {
        previous.value=selected
        if(look.reducedEffects) enter.snapTo(0f) else enter.animateTo(0f,tween(speed.duration(265),easing=FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().nestedScroll(observer).drawWithContent {
            if(nested) {
                // Fixed form buttons end above the dock and must never be blurred.
                drawContent()
                return@drawWithContent
            }
            val bottom=(size.height-insets.getBottom(this)).coerceAtLeast(1f)
            val top=(bottom-106.dp.toPx()-28.dp.toPx()*lift).coerceAtLeast(0f)
            val h=size.height-top
            val end=(bottom-63.dp.toPx()).coerceAtLeast(top+1f)
            val hw=effect!=null && drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                size.width>=1f && h>=1f
            val canvas=drawContext.canvas
            if(hw) {
                // Keep offscreen buffers confined to the bottom strip. The text is recorded once.
                scene.record { this@drawWithContent.drawContent() }
                clipRect(bottom=top) { drawLayer(scene) }
                canvas.saveLayer(Rect(0f,top,size.width,size.height),Paint())
                clipRect(top=top) { drawLayer(scene) }
                mist.renderEffect=effect
                mist.clip=true
                mist.record(size=IntSize(size.width.toInt(),h.toInt())) {
                    translate(top= -top) { drawLayer(scene) }
                }
                val edge=Brush.verticalGradient(listOf(Color.Transparent,Color.Black),startY=top,endY=end)
                drawRect(edge,blendMode=BlendMode.DstOut)
                canvas.saveLayer(Rect(0f,top,size.width,size.height),Paint())
                translate(top=top) { drawLayer(mist) }
                drawRect(edge,blendMode=BlendMode.DstIn)
                canvas.restore()
            } else {
                // Explicit isolation is needed for software canvases, including Android previews.
                canvas.saveLayer(Rect(Offset.Zero,size),Paint())
                drawContent()
            }
            drawRect(Brush.verticalGradient(
                0f to Color.Transparent,
                .40f to Color.Black.copy(if(hw) .23f else .69f),
                .78f to Color.Black.copy(if(hw) .61f else .94f),
                1f to Color.Black, startY=top,endY=bottom.coerceAtLeast(top+1f)),blendMode=BlendMode.DstOut)
            canvas.restore()
        }) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha=1f-.45f*kotlin.math.abs(enter.value)
                translationX= -enter.value*18.dp.toPx()
            },content=content)
        }
        Box(Modifier.align(Alignment.BottomCenter)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom))) { Dock(selected,change,allowReselect=nested) }
    }
}

@Composable
fun Dock(selected: Tab, change: (Tab) -> Unit, preview: Boolean = false, allowReselect:Boolean=false) {
    val tap=pulse()
    val prefs=LocalAppearance.current
    val opacity=1f-prefs.transparency.coerceIn(0,100)/100f
    val gradient=minOf(.11f,opacity,1f-opacity)
    val flow=flowPill(selected.ordinal,Tab.entries.size)
    val dark=ink.luminance()>.5f
    val shape=CircleShape
    val base=if(LocalAmoled.current) Color.Black else if(dark) Color(0xFF292930) else Color(0xFFF6F7FB)
    val edge=Brush.verticalGradient(listOf(Color.White.copy(if(dark) .26f else .94f),ink.copy(.10f)))
    val finish=if(prefs.glass) Modifier.lens(shape,dock=true) else Modifier.clip(shape)
        .background(Brush.verticalGradient(listOf(base.copy(opacity-gradient),base.copy(opacity+gradient))))
        .border(1.dp,edge,shape)
    val tint=if(dark) accent.copy(.21f) else accent.copy(.105f)
    val gleam=if(prefs.glass && !prefs.reducedEffects) prefs.shine/100f else 0f
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom=7.dp)
        .shadow(if(prefs.reducedEffects) 0.dp else 7.dp,shape,clip=false,
            ambientColor=Color.Black.copy(.16f),spotColor=Color.Black.copy(.18f))
        .then(finish).padding(4.dp)
        .drawBehind { flow.draw(this,tint,gleam=gleam) }) {
        val step=maxWidth/Tab.entries.size
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Tab.entries.forEach { tab ->
                val active=selected==tab
                val color by animateColorAsState(if(active) accent else ink,tween(prefs.speed.duration(210)),label=tab.label)
                val zoom by animateFloatAsState(if(active && !prefs.reducedEffects) 1.09f else 1f,
                    spring(.7f,390f*prefs.speed.factor*prefs.speed.factor),label="Icon")
                Column(Modifier.weight(1f).height(52.dp).clip(shape)
                    .selectable(active,enabled=!preview,role=Role.Tab) { if(!active || allowReselect) { tap(); change(tab) } },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.graphicsLayer { scaleX=zoom;scaleY=zoom }) {
                        Glyph(tab.icon,21.dp,color,active && tab==Tab.Home)
                    }
                    Spacer(Modifier.height(1.dp))
                    Fitted(tab.label,step-2.dp,18.dp,12.sp,FontWeight.Medium,color)
                }
            }
        }
    }
}
