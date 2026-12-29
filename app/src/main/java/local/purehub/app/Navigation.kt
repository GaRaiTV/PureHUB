package local.purehub.app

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val DockSpace:Dp
    @Composable get() = 86.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()

// Scroll content spans the full window. Only controls use safe-area insets.
internal val LocalDockOverlay = staticCompositionLocalOf { 0.dp }

@Composable
internal fun Modifier.frostedEdge(extra: Dp = 0.dp): Modifier {
    val look=LocalAppearance.current
    val cost=LocalDrawCost.current
    val insets=WindowInsets.safeDrawing
    val blur=with(LocalDensity.current) { (if(look.glass) (look.frost*.2f).dp else 12.dp).toPx() }
    // Cheap path: a translucent fade instead of a repeated drawing of the scene.
    // No scroll observer, offscreen buffers or blur on constrained devices.
    if (look.reducedEffects || cost!=DrawCost.Full || blur<=0f) {
        val glass=LocalGlass.current
        val baseColor=if(look.glass && !LocalAmoled.current)
            lerp(glass.ground,glass.lower,.42f) else MaterialTheme.colorScheme.background
        return drawWithCache {
            val end=(size.height-insets.getBottom(this)-extra.toPx()-62.dp.toPx()).coerceAtLeast(1f)
            val top=(end-38.dp.toPx()).coerceAtLeast(0f)
            val fade=Brush.verticalGradient(listOf(baseColor.copy(0f),baseColor.copy(.48f),
                baseColor.copy(if(look.glass) .87f else .97f)),top,end)
            onDrawWithContent {
                drawContent()
                drawRect(fade,Offset(0f,top),Size(size.width,(size.height-top).coerceAtLeast(0f)))
            }
        }
    }
    val scene=rememberGraphicsLayer()
    val mist=rememberGraphicsLayer()
    val scope=rememberCoroutineScope()
    var scrolling by remember { mutableStateOf(false) }
    val observer=remember(scope) {
        object:NestedScrollConnection {
            private var until=0L
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource):Offset {
                if(consumed.y!=0f) {
                    until=android.os.SystemClock.uptimeMillis()+130L
                    if(!scrolling) {
                        scrolling=true
                        scope.launch {
                            do {
                                delay((until-android.os.SystemClock.uptimeMillis()).coerceAtLeast(1))
                            } while (android.os.SystemClock.uptimeMillis()<until)
                            scrolling=false
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
    val lift by animateFloatAsState(if(scrolling) 1f else 0f,
        tween(look.speed.duration(if(scrolling) 150 else 420)),label="Scroll mist")
    // The blur is a low-pass filter. Halving both axes quarters the effect buffer.
    val effect=remember(blur) { BlurEffect(blur*.5f,blur*.5f,TileMode.Clamp) }
    val system=WindowInsets.navigationBars
    return nestedScroll(observer).drawWithCache {
        val base=(size.height-insets.getBottom(this)).coerceAtLeast(1f)
        val cut=(base-extra.toPx()).coerceAtLeast(1f)
        val top=(cut-(94.dp.toPx()+18.dp.toPx()*lift)).coerceAtLeast(0f)
        val end=(cut-66.dp.toPx()).coerceAtLeast(top+1f)
        // Do not allocate a texture for the part obscured by an open keyboard.
        val bottom=minOf(size.height,base+system.getBottom(this))
        val rect=Rect(0f,top,size.width,bottom)
        val edge=Brush.verticalGradient(listOf(Color.Transparent,Color.Black),startY=top,endY=end)
        val fade=Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.67f),Color.Black),
            startY=top,endY=base.coerceAtLeast(top+1f))
        // Dim only the scrolled content. Painting a flat tint over the canvas
        // would leave a visible rectangle at the horizontal margins of the dock.
        val veil=Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.52f),Color.Black.copy(.8f)),
            startY=top,endY=end)
        val dim=if(look.glass) veil else fade
        val weakBlur=if(look.glass) (1f-look.frost/30f).coerceIn(0f,1f) else 1f
        val layerPaint=Paint()
        onDrawWithContent {
            val canvas=drawContext.canvas
            if(rect.height<1f || size.width<1f) {
                drawContent()
            } else if (!canvas.nativeCanvas.isHardwareAccelerated) {
                // Software rendering (including RemoteViews previews) has no RenderEffect.
                canvas.saveLayer(Rect(Offset.Zero,size),layerPaint)
                drawContent()
                drawRect(dim,rect.topLeft,rect.size,blendMode=BlendMode.DstOut)
                canvas.restore()
            } else {
                // Record once, then blend only the strip behind the floating controls.
                scene.record { this@onDrawWithContent.drawContent() }
                clipRect(bottom=top) { drawLayer(scene) }
                canvas.saveLayer(rect,layerPaint)
                clipRect(top=top,bottom=bottom) { drawLayer(scene) }
                mist.renderEffect=effect
                mist.clip=true
                mist.record(size=IntSize(kotlin.math.ceil(size.width*.5f).toInt(),
                    kotlin.math.ceil(rect.height*.5f).toInt())) {
                    scale(.5f,.5f,pivot=Offset.Zero) { translate(top= -top) { drawLayer(scene) } }
                }
                drawRect(edge,blendMode=BlendMode.DstOut)
                canvas.saveLayer(rect,layerPaint)
                translate(top=top) { scale(2f,2f,pivot=Offset.Zero) { drawLayer(mist) } }
                drawRect(edge,blendMode=BlendMode.DstIn)
                canvas.restore()
                if(weakBlur>0f) drawRect(dim,alpha=weakBlur,blendMode=BlendMode.DstOut)
                canvas.restore()
            }
        }
    }
}

// Bind only the visible tab. Retain the individual scroll positions on tab changes.
private class Reselect { var action:(()->Unit)?=null }
private val LocalReselect=staticCompositionLocalOf<Reselect?> { null }

@Composable
internal fun OnReselect(block:suspend ()->Unit) {
    val tab=LocalReselect.current ?: return
    val scope=rememberCoroutineScope()
    val action by rememberUpdatedState(block)
    DisposableEffect(tab) {
        val run:()->Unit={ scope.launch { action() }; Unit }
        tab.action=run
        onDispose { if(tab.action===run) tab.action=null }
    }
}

@Composable
internal fun tabScroll(state:ScrollState=rememberScrollState()):ScrollState {
    val look=LocalAppearance.current
    OnReselect {
        if(look.reducedEffects) state.scrollTo(0)
        else state.animateScrollTo(0,tween(look.speed.duration(360),easing=FastOutSlowInEasing))
    }
    return state
}

@Composable
fun NavigationSurface(selected: Tab, change: (Tab) -> Unit, nested:Boolean=false,
                      form:Boolean=false, content: @Composable BoxScope.() -> Unit) {
    val look=LocalAppearance.current
    val speed=look.speed
    val insets=WindowInsets.safeDrawing
    val full=LocalDrawCost.current==DrawCost.Full
    val reselect=remember(selected,nested) { Reselect() }
    val previous=remember { mutableStateOf(selected) }
    val enter=remember(selected) { Animatable(if(look.reducedEffects) 0f else (previous.value.ordinal-selected.ordinal).coerceIn(-1,1).toFloat()) }
    LaunchedEffect(selected) {
        previous.value=selected
        if(look.reducedEffects || enter.value==0f) enter.snapTo(0f) else enter.animateTo(0f,tween(speed.duration(265),easing=FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize()) {
        val overlay=if(nested && look.glass) DockSpace else 0.dp
        val edge=if(form || nested && !look.glass) Modifier else Modifier.frostedEdge()
        CompositionLocalProvider(LocalDockOverlay provides overlay,LocalReselect provides reselect) {
            Box(Modifier.fillMaxSize().then(edge)) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha=if(full) 1f-.45f*kotlin.math.abs(enter.value) else 1f
                    translationX= -enter.value*18.dp.toPx()
                },content=content)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom))) {
            Dock(selected,{ next ->
                if(next==selected && !nested) reselect.action?.invoke() else change(next)
            },allowReselect=true)
        }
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
        .shadow(if(LocalDrawCost.current!=DrawCost.Full || prefs.reducedEffects) 0.dp else 7.dp,shape,clip=false,
            ambientColor=Color.Black.copy(.16f),spotColor=Color.Black.copy(.18f))
        .then(finish).padding(4.dp)
        .drawBehind { flow.draw(this,tint,gleam=gleam) }) {
        val step=maxWidth/Tab.entries.size
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Tab.entries.forEach { tab ->
                val active=selected==tab
                val color by animateColorAsState(if(active) accent else ink,tween(prefs.speed.duration(210)),label=tab.label)
                val zoom by animateFloatAsState(if(active && !prefs.reducedEffects) 1.09f else 1f,
                    if(prefs.reducedEffects) snap() else spring(.9f,390f*prefs.speed.factor*prefs.speed.factor),label="Icon")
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
