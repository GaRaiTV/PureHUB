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

val DockSpace = 88.dp

// The scene is recorded once, then only its bottom edge is replayed with blur.
// All navigation controls are drawn afterwards so their labels stay sharp.
@Composable
fun NavigationSurface(selected: Tab, change: (Tab) -> Unit, content: @Composable BoxScope.() -> Unit) {
    val scene = rememberGraphicsLayer()
    val mist = rememberGraphicsLayer()
    val surface = MaterialTheme.colorScheme.background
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
    val speed = LocalAppearance.current.speed
    val lift by animateFloatAsState(if (scrolling) 1f else 0f, tween(speed.duration(if (scrolling) 150 else 420)), label=loc("Облако","Cloud","Bulut"))
    val blur = with(LocalDensity.current) { 12.dp.toPx() }
    val effect = remember(blur) { if (Build.VERSION.SDK_INT >= 31) BlurEffect(blur,blur,TileMode.Clamp) else null }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().nestedScroll(observer).drawWithContent {
            val h = (112.dp.toPx() + 30.dp.toPx()*lift).coerceAtMost(size.height)
            val top = size.height - h
            val hw = effect != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated
            if (hw && size.width > 0 && h > 0) {
                scene.record {
                    // Make the blurred copy opaque so fine text behind it cannot bleed through.
                    drawRect(surface)
                    this@drawWithContent.drawContent()
                }
                drawLayer(scene)
                mist.renderEffect = effect
                mist.clip = true
                mist.record(size=IntSize(size.width.toInt(), h.toInt())) {
                    translate(top = -top) { drawLayer(scene) }
                }
                val canvas = drawContext.canvas
                canvas.saveLayer(Rect(0f,top,size.width,size.height), Paint())
                translate(top=top) { drawLayer(mist) }
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black),
                    startY=top, endY=size.height-66.dp.toPx()), blendMode=BlendMode.DstIn)
                canvas.restore()
            } else drawContent()
            drawRect(Brush.verticalGradient(
                0f to surface.copy(alpha=0f),
                .42f to surface.copy(alpha=(if (hw) .23f else .65f) + .10f*lift),
                1f to surface.copy(alpha=.86f), startY=top, endY=size.height))
        }, content=content)
        Box(Modifier.align(Alignment.BottomCenter)) { Dock(selected,change) }
    }
}

@Composable
fun Dock(selected: Tab, change: (Tab) -> Unit, preview: Boolean = false) {
    val tap = pulse()
    val prefs = LocalAppearance.current
    val opacity = 1f - prefs.transparency.coerceIn(0,100)/100f
    val gradient = minOf(.11f,opacity,1f-opacity)
    val position by animateFloatAsState(selected.ordinal.toFloat(), spring(.79f, 390f*prefs.speed.factor*prefs.speed.factor), label=loc("Вкладка","Tab","Sekme"))
    val dark = ink.luminance() > .5f
    val shape = CircleShape
    val base = if (LocalAmoled.current) Color.Black else if (dark) Color(0xFF292930) else Color(0xFFF6F7FB)
    val edge = Brush.verticalGradient(listOf(Color.White.copy(if(dark) .26f else .94f), ink.copy(.10f)))
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom=10.dp)
        .shadow(8.dp, shape, clip=false, ambientColor=Color.Black.copy(.24f),spotColor=Color.Black.copy(.25f))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(base.copy(opacity-gradient),base.copy(opacity+gradient))))
        .border(1.dp,edge,shape).padding(5.dp)) {
        val step = maxWidth / Tab.entries.size
        val labelSize = with(LocalDensity.current) { minOf(13.sp.toDp(),step/5.8f).toSp() }
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset { IntOffset((step*position).roundToPx(),0) }.fillMaxHeight().width(step)
                .background(if (dark) Color.White.copy(.11f) else accent.copy(.09f),shape)
                .border(.7.dp,Color.White.copy(if (dark) .09f else .58f),shape))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Tab.entries.forEach { tab ->
                val active = selected == tab
                val color by animateColorAsState(if (active) accent else ink, tween(prefs.speed.duration(190)),label=tab.label)
                Column(Modifier.weight(1f).heightIn(min=52.dp).clip(shape)
                    .selectable(active, enabled=!preview, role=Role.Tab) { if (!active) { tap(); change(tab) } }
                    .padding(vertical=4.dp), horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.Center) {
                    Glyph(tab.icon,22.dp,color,active && tab==Tab.Home)
                    Text(tab.label,fontSize=labelSize,lineHeight=labelSize*1.24f,fontWeight=FontWeight.Medium,
                        color=color,maxLines=1,softWrap=false)
                }
            }
        }
    }
}
