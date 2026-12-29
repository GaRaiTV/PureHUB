package local.purehub.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

// Ink, system icons, floating controls and the canvas must change contrast together.
internal fun Appearance.darkScene(themeDark:Boolean) =
    themeDark || (glass && (neutral==Neutral.Black || neutral==Neutral.Graphite))

@Immutable
internal data class GlassColors(
    val ground:Color, val upper:Color, val lower:Color, val sheet:Color, val edge:Color
)

internal fun glassColors(look:Appearance,dark:Boolean,amoled:Boolean):GlassColors {
    fun palette(bg:Long,top:Long,low:Long,panel:Long,rim:Long) =
        GlassColors(Color(bg),Color(top),Color(low),Color(panel),Color(rim))
    val colors=when(look.neutral) {
        Neutral.White -> if(dark)
            palette(0xFF191D25,0xFF495362,0xFF2D3542,0xFF4B5260,0xFFE4EDFF)
            else palette(0xFFFFFFFF,0xFFE1EBF6,0xFFF1F5FD,0xFFFFFFFF,0xFF92A6BE)
        Neutral.Milk -> if(dark)
            palette(0xFF211C19,0xFF594634,0xFF43342E,0xFF483931,0xFFFFDDB5)
            else palette(0xFFFFF8EE,0xFFF6DDBD,0xFFF2E0D5,0xFFFFF9F2,0xFFBD875A)
        Neutral.Silver -> if(dark)
            palette(0xFF141E29,0xFF3F566C,0xFF263949,0xFF304357,0xFFACD5FF)
            else palette(0xFFE2E8EE,0xFFB0C4D9,0xFFC2CEDC,0xFFE2EBF5,0xFF536E90)
        Neutral.Graphite -> if(dark)
            palette(0xFF15161A,0xFF393B44,0xFF252831,0xFF30323A,0xFFBCC2D2)
            else palette(0xFF282A30,0xFF474C58,0xFF343740,0xFF3C404A,0xFFDADEEC)
        Neutral.Black -> if(dark)
            palette(0xFF000000,0xFF101114,0xFF07080A,0xFF121316,0xFF9798A3)
            else palette(0xFF050507,0xFF1C1D22,0xFF111216,0xFF19191D,0xFFA4A4B0)
        null -> {
            val base=if(dark) Color(0xff080F1A) else Color(0xffF2F7FF)
            val tint=Color(if(dark) look.tint.dark else look.tint.light)
            val second=if(look.tint==RingTone.Mint) RingTone.Sky else RingTone.Mint
            GlassColors(base,lerp(base,tint,if(dark) .32f else .26f),
                lerp(base,Color(if(dark) second.dark else second.light),.16f),
                if(dark) Color(0xff152333) else Color.White,tint)
        }
    }
    return if(!amoled) colors else colors.copy(ground=Color.Black,
        sheet=lerp(Color.Black,colors.sheet,.59f))
}

internal val LocalGlass=compositionLocalOf { glassColors(Appearance(),false,false) }

// Animate surfaces and lights together, switching contrast synchronously with text.
@Composable
internal fun animatedPalette(target:GlassColors,look:Appearance,dark:Boolean):GlassColors = key(dark,look.glass) {
    val spec=tween<Color>(if(look.reducedEffects || !look.glass) 0 else look.speed.duration(300))
    GlassColors(
        animateColorAsState(target.ground,spec,label="Canvas").value,
        animateColorAsState(target.upper,spec,label="Upper light").value,
        animateColorAsState(target.lower,spec,label="Lower light").value,
        animateColorAsState(target.sheet,spec,label="Glass").value,
        animateColorAsState(target.edge,spec,label="Edge").value)
}

// Keep the canvas full-bleed, including the system gesture area.
@Composable
fun Modifier.backdrop():Modifier {
    val look=LocalAppearance.current
    if(!look.glass || LocalAmoled.current) return this
    val (main,upper,lower)=LocalGlass.current
    return drawWithCache {
        val field=Brush.linearGradient(listOf(lerp(main,upper,.25f),main,lerp(main,lower,.49f)))
        val radius=maxOf(size.width,size.height*.52f).coerceAtLeast(1f)
        fun light(color:Color,x:Float,y:Float,r:Float)=Brush.radialGradient(
            listOf(color,color.copy(0f)),Offset(size.width*x,size.height*y),radius*r)
        val sky=light(upper,.95f,.16f,.94f)
        val dew=light(lower,.04f,.64f,.82f)
        val dusk=light(lerp(main,upper,.63f),.82f,1.04f,.72f)
        onDrawBehind {
            drawRect(field)
            if(!look.reducedEffects) { drawRect(sky);drawRect(dew);drawRect(dusk) }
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
fun Modifier.lens(shape:Shape,dock:Boolean=false,popup:Boolean=false):Modifier {
    val look=LocalAppearance.current
    val dark=ink.luminance()>.5f
    val pure=LocalAmoled.current
    val light=if(look.reducedEffects) 0f else look.shine/100f
    val palette=LocalGlass.current
    val base=palette.sheet
    val shade=palette.edge
    val transparency=if(dock) look.transparency else look.glassTransparency
    val opacity=1f-transparency.coerceIn(0,100)/100f
    // Popup windows have no backdrop blur. Keep the list legible over the screen.
    val alpha=when {
        popup -> .95f+.05f*opacity
        dock -> .33f+.65f*opacity
        look.neutral==Neutral.Milk -> .37f+.63f*opacity
        else -> .19f+.81f*opacity
    }
    val fill=remember(base,shade,alpha,light,pure,dark,popup,look.neutral) {
        val specular=if(pure) .025f else if(dark) .093f else .65f
        val low=if(look.neutral==Neutral.Silver) .13f else if(dark) .036f else .055f
        Brush.linearGradient(listOf(
            lerp(base,Color.White,specular*light).copy((alpha+.16f*light).coerceAtMost(1f)),
            base.copy(alpha),
            lerp(base,shade,low).copy(if(popup) alpha else alpha*(1f-.14f*light))))
    }
    val rim=remember(shade,light,dark) {
        Brush.linearGradient(listOf(
            Color.White.copy(if(dark) .12f+.41f*light else .45f+.55f*light),
            shade.copy(if(dark) .12f else .23f),Color.White.copy(.08f+light*.24f),shade.copy(.21f)))
    }
    val surface=if(!dock && !popup && !pure && !look.reducedEffects)
        shadow(3.dp,shape,clip=false,ambientColor=Color.Black.copy(.07f),spotColor=Color.Black.copy(.09f)) else this
    return surface.clip(shape).background(fill).border(1.dp,rim,shape)
}
