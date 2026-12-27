package local.purehub.app

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

// Static washes sit underneath the whole window, including its system insets.
@Composable
fun Modifier.backdrop():Modifier {
    val look=LocalAppearance.current
    if (!look.glass || LocalAmoled.current) return this
    val dark=ink.luminance()>.5f
    val neutral=look.neutral
    val tint=neutral?.let { Color(it.argb) } ?: look.tint.tint
    val second=if(neutral!=null) Color(0xff84858b) else if (look.tint==RingTone.Mint) RingTone.Sky.tint else RingTone.Mint.tint
    return drawWithCache {
        val base=when {
            neutral!=null -> if(dark) Color(0xFF0F0F12) else Color(0xFFEEEEF2)
            dark -> Color(0xFF080F1A)
            else -> Color(0xFFF2F7FF)
        }
        val tone=if(neutral!=null) lerp(base,tint,if(dark) .46f else .57f) else tint
        val wash=Brush.linearGradient(listOf(lerp(base,tone,if(dark) .12f else .085f),base,lerp(base,second,.09f)))
        val radius=maxOf(size.width,size.height*.52f).coerceAtLeast(1f)
        val blue=Brush.radialGradient(listOf(tone.copy(if(dark) .27f else .20f),tone.copy(0f)),
            Offset(size.width*.94f,size.height*.18f),radius*.89f)
        val dew=Brush.radialGradient(listOf(second.copy(if(dark) .16f else .15f),second.copy(0f)),
            Offset(size.width*.05f,size.height*.66f),radius*.78f)
        val dusk=Brush.radialGradient(listOf(tone.copy(.16f),tone.copy(0f)),
            Offset(size.width*.8f,size.height*1.04f),radius*.66f)
        onDrawBehind {
            drawRect(wash)
            if (!look.reducedEffects) { drawRect(blue);drawRect(dew);drawRect(dusk) }
        }
    }
}

@Composable
fun Modifier.panelMaterial(shape:Shape=RoundedCornerShape(18.dp)):Modifier {
    if(LocalAppearance.current.glass) return lens(shape)
    val panel=clip(shape).background(plate)
    return if(LocalAmoled.current) panel.border(1.dp,track,shape) else panel
}

@Composable
fun Modifier.lens(shape:Shape, dock:Boolean=false):Modifier {
    val look=LocalAppearance.current
    val dark=ink.luminance()>.5f
    val pure=LocalAmoled.current
    val light=if(look.reducedEffects) 0f else look.shine/100f
    val base=when {
        pure -> Color.Black
        dark && look.neutral!=null -> Color(0xFF17171A)
        dark -> Color(0xFF172332)
        else -> Color.White
    }
    val opacity=1f-(if(dock) look.transparency else look.glassTransparency).coerceIn(0,100)/100f
    val alpha=if (dock) .19f+.76f*opacity else .23f+.61f*opacity
    val shade=look.neutral?.let { Color(it.argb) } ?: look.tint.tint
    val fill=remember(base,shade,alpha,light,pure,dark) {
        Brush.linearGradient(listOf(
            lerp(base,Color.White,if(pure) 0f else .09f*light).copy((alpha+.12f*light).coerceAtMost(1f)),
            base.copy(alpha),
            lerp(base,shade,if(pure) 0f else .06f).copy(alpha*.86f)))
    }
    val rim=remember(shade,light,dark) {
        val white=Color.White
        Brush.linearGradient(listOf(
            white.copy(if(dark) .13f+.38f*light else .45f+.55f*light),
            shade.copy(.14f),white.copy(.08f+light*.23f),shade.copy(.19f)))
    }
    val shadow=if(!dock && !pure && !look.reducedEffects)
        shadow(2.dp,shape,clip=false,ambientColor=Color.Black.copy(.06f),spotColor=Color.Black.copy(.07f)) else this
    return shadow.clip(shape).background(fill).border(1.dp,rim,shape)
}
