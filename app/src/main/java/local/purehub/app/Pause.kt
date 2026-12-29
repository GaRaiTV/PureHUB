package local.purehub.app

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Locale

@Composable
fun SupportActions(open:()->Unit,restart:()->Unit) {
    val tap=pulse()
    val help:@Composable ()->Unit={
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(accent.copy(.10f))
            .clickable(role=Role.Button) { tap();open() }.heightIn(min=48.dp).padding(8.dp),
            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
            Glyph(Mark.Heart,19.dp,accent)
            Spacer(Modifier.width(7.dp))
            Text(loc("Мне трудно","I need support","Zorlanıyorum"),color=accent,fontSize=16.sp,
                textAlign=TextAlign.Center,fontWeight=FontWeight.SemiBold)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth<340.dp || LocalDensity.current.fontScale>1.08f || language==Language.TR) {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) { help(); ResetButton(restart) }
        } else {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(.92f)) { help() }
                Box(Modifier.weight(1.08f)) { ResetButton(restart) }
            }
        }
    }
}

const val PAUSE_MS=300_000L
data class Breath(val seconds:Long,val inhale:Boolean,val scale:Float)
fun breath(elapsed:Long):Breath {
    val ms=elapsed.coerceIn(0,PAUSE_MS)
    val phase=ms%10000
    val inhale=phase<4000
    val fraction=if(inhale) phase/4000f else (10000-phase)/6000f
    return Breath((PAUSE_MS-ms+999)/1000,inhale,.64f+.36f*fraction*fraction*(3-2*fraction))
}


/** One session per task. Its clock is independent of wall time, time zones and frame rate. */
data class Practice(val habitId:String?,val breathing:Boolean,val duration:Long,
                    val started:Long?,val accrued:Long=0L) {
    fun elapsed(now:Long)=(accrued+(started?.let { (now-it).coerceAtLeast(0) } ?: 0L)).coerceAtMost(duration)
    fun pause(now:Long)=copy(accrued=elapsed(now),started=null)
    fun resume(now:Long)=if(started==null && accrued<duration) copy(started=now) else this
    fun finish()=copy(accrued=duration,started=null)
}

internal val breatheLabel get()=loc("Подышать · 5 минут","Breathe · 5 minutes","Nefes molası · 5 dakika")
internal val waitLabel get()=loc("Переждать тягу","Ride out a craving","İsteğin geçmesini bekle")
internal val noteLabel get()=loc("Сделать запись","Write a note","Not yaz")

@Composable
fun PracticePage(session:Practice,h:Habit?,set:(Practice)->Unit,back:()->Unit,close:(Boolean)->Unit) {
    val owner=LocalLifecycleOwner.current
    val reduced=LocalAppearance.current.reducedEffects
    val elapsed=remember(session) { mutableLongStateOf(session.elapsed(SystemClock.elapsedRealtime())) }
    LaunchedEffect(owner,session,reduced) {
        if(session.started!=null) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while(true) {
                elapsed.longValue=session.elapsed(SystemClock.elapsedRealtime())
                if(elapsed.longValue>=session.duration) break
                delay(if(reduced || !session.breathing) 200L else 32L)
            }
        }
    }
    val seconds by remember(session) { derivedStateOf { (session.duration-elapsed.longValue+999)/1000 } }
    val inhale by remember(session) { derivedStateOf { breath(elapsed.longValue).inhale } }
    val tint=if(h!=null) h.tint else accent
    val paused=session.started==null
    TopBar(back=back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=DockSpace),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
        if(h!=null) HabitTitle(h,weight=FontWeight.SemiBold,size=20.sp)
        if(seconds==0L) {
            Spacer(Modifier.height(28.dp))
            Glyph(Mark.Lotus,72.dp,tint)
            Heading(loc("Как ты сейчас?","How do you feel?","Şimdi nasılsın?"))
            Primary(loc("Мне стало легче","I feel better","Daha iyiyim")) { close(false) }
            Panel {
                Option(Mark.Refresh,loc("Попробовать другое","Try something else","Başka bir şey dene"),action={close(false)})
                if(h!=null) { Rule();Option(Mark.Note,noteLabel,action={close(true)}) }
            }
        } else {
            val caption=when {
                paused -> loc("Пауза","Paused","Duraklatıldı")
                !session.breathing -> loc("Осталось","Remaining","Kalan")
                inhale -> loc("Вдох","Inhale","Nefes al")
                else -> loc("Выдох","Exhale","Nefes ver")
            }
            Box(Modifier.size(242.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val extent=size.minDimension*.49f
                    val r=extent*(if(reduced || !session.breathing) 1f else breath(elapsed.longValue).scale)
                    drawCircle(tint.copy(.07f),extent)
                    drawCircle(Brush.radialGradient(listOf(tint.copy(.04f),tint.copy(.21f)),radius=r),r)
                    drawCircle(tint.copy(.7f),r,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(caption,fontWeight=FontWeight.Medium)
                    Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),fontSize=32.sp,
                        lineHeight=40.sp,fontWeight=FontWeight.Bold)
                }
            }
            Text(if(session.breathing) loc("Дыши в удобном для тебя ритме.","Breathe at a comfortable pace.","Kendi ritminde nefes al.")
                else loc("Оглянись вокруг. Найди три предмета одного цвета.","Look around. Find three things of the same colour.","Etrafına bak. Aynı renkte üç nesne bul."),
                color=secondary,textAlign=TextAlign.Center)
            Primary(if(paused) loc("Продолжить","Resume","Devam et") else loc("Пауза","Pause","Duraklat")) {
                val now=SystemClock.elapsedRealtime()
                set(if(paused) session.resume(now) else session.pause(now))
            }
            TextButton(onClick={ set(session.finish()) }) { Text(loc("Завершить","Finish","Bitir")) }
        }
    }
}
