package local.purehub.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*

/** A single moving lens. Its trailing edge catches up when the selection settles.
 *  Both positions are read at draw time, so the labels don't need to be remeasured. */
internal class FlowPill(private val lead:State<Float>, private val tail:State<Float>, private val count:Int) {
    fun draw(scope:DrawScope, color:Color, mask:Boolean=false, gleam:Float=0f) = with(scope) {
        val step=size.width/count
        val delta=lead.value-tail.value
        val stretch=min(abs(delta),.62f)
        val width=step*(1f+stretch)
        val height=size.height*(1f-.18f*stretch)
        val midpoint=lead.value-delta.sign*stretch*.5f+.5f
        val x=if(layoutDirection==LayoutDirection.Ltr) midpoint*step else size.width-midpoint*step
        val left=(x-width/2f).coerceIn(0f,(size.width-width).coerceAtLeast(0f))
        val start=Offset(left,(size.height-height)/2f)
        val bounds=Size(width,height)
        val radius=CornerRadius(height/2f)
        drawRoundRect(color,start,bounds,radius,blendMode=if(mask) BlendMode.SrcIn else BlendMode.SrcOver)
        if(gleam>0f && !mask) {
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(.33f*gleam),Color.Transparent),
                endY=height*.65f),start,bounds,radius)
        }
    }
}

@Composable
internal fun flowPill(index:Int, count:Int):FlowPill {
    val look=LocalAppearance.current
    val k=look.speed.factor
    val lead=animateFloatAsState(index.toFloat(),if(look.reducedEffects) snap() else spring(.94f,395f*k*k),label="Leading edge")
    val tail=animateFloatAsState(index.toFloat(),if(look.reducedEffects) snap() else spring(.92f,175f*k*k),label="Trailing edge")
    return remember(lead,tail,count,look.reducedEffects) { FlowPill(lead,if(look.reducedEffects) lead else tail,count) }
}

@Composable
fun ScalePicker(period:Scale, choose:(Scale)->Unit) {
    val tap=pulse()
    val flow=flowPill(period.ordinal,Scale.entries.size)
    val tint=accent
    val activeText=MaterialTheme.colorScheme.onPrimary
    val look=LocalAppearance.current
    val gleam=if(look.glass && !look.reducedEffects) look.shine/100f else 0f
    BoxWithConstraints(Modifier.fillMaxWidth().panelMaterial(CircleShape).padding(3.dp)
        .drawBehind { flow.draw(this,tint,gleam=gleam) }) {
        val width=maxWidth/Scale.entries.size
        // Recolour just the covered part of each glyph, even between two options.
        val mask=LocalDrawCost.current==DrawCost.Full && !look.reducedEffects
        val textMask=if(!mask) Modifier else Modifier.drawWithContent {
            val canvas=drawContext.canvas
            canvas.saveLayer(Rect(Offset.Zero,size),Paint())
            drawContent()
            flow.draw(this,activeText,mask=true)
            canvas.restore()
        }
        Row(Modifier.fillMaxWidth().selectableGroup().then(textMask)) {
            Scale.entries.forEach { scale ->
                val chosen=scale==period
                Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                    .selectable(chosen,role=Role.RadioButton) {
                        if(!chosen) {
                            tap()
                            choose(scale)
                        }
                    },contentAlignment=Alignment.Center) {
                    Fitted(scale.title,width-4.dp,25.dp,15.sp,FontWeight.Medium,if(!mask && chosen) activeText else ink)
                }
            }
        }
    }
}

@Composable
fun HabitDots(pager:PagerState,pages:List<Habit>,strip:Dp,go:(Int)->Unit) {
    val tint=accent
    val muted=ink.copy(.21f)
    val reduce=LocalAppearance.current.reducedEffects
    Row(Modifier.height(strip).selectableGroup().drawBehind {
        val step=size.width/pages.size
        val y=size.height/2f
        for (i in pages.indices) drawCircle(muted,3.8.dp.toPx(),Offset((i+.5f)*step,y))
        val at=(pager.currentPage+pager.currentPageOffsetFraction).coerceIn(0f,pages.lastIndex.toFloat())
        val position=if(layoutDirection==LayoutDirection.Ltr) at else pages.lastIndex-at
        val t=position-floor(position)
        val spread=if(reduce) 0f else t*(1f-t)
        val half=8.8.dp.toPx()+spread*step
        val r=4.dp.toPx()*(1f-.6f*spread)
        drawRoundRect(tint,Offset((position+.5f)*step-half,y-r),Size(2*half,2*r),CornerRadius(r))
    }) {
        pages.forEachIndexed { i,h ->
            Box(Modifier.size(strip).clip(CircleShape).selectable(pager.settledPage==i,role=Role.RadioButton) {
                go(i)
            }.semantics { contentDescription=h.label })
        }
    }
}
