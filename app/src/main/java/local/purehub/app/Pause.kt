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
fun SupportActions(h:Habit,now:Instant,restart:()->Unit) {
    var visible by rememberSaveable(h.id) { mutableStateOf(false) }
    val tap=pulse()
    val help:@Composable ()->Unit={
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(accent.copy(.10f))
            .clickable(role=Role.Button) { tap();visible=true }.heightIn(min=48.dp).padding(8.dp),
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
    if(visible) PauseSheet(h,now) { visible=false }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PauseSheet(h:Habit,now:Instant,close:()->Unit) {
    val owner=LocalLifecycleOwner.current
    var start by rememberSaveable { mutableLongStateOf(-1L) }
    val reduced=LocalAppearance.current.reducedEffects
    val elapsed=remember { mutableLongStateOf(0L) }
    LaunchedEffect(owner,start,reduced) {
        if(start>=0) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while(true) {
                elapsed.longValue=(SystemClock.elapsedRealtime()-start).coerceIn(0L,PAUSE_MS)
                if(elapsed.longValue>=PAUSE_MS) break
                delay(if(reduced) 250L else 32L)
            }
        }
    }
    val phrase=remember(h.id) {
        val phrases=h.notes()
        phrases[Math.floorMod(h.fullDays(now),phrases.size.toLong()).toInt()]
    }
    val seconds by remember { derivedStateOf { breath(elapsed.longValue).seconds } }
    val inhale by remember { derivedStateOf { breath(elapsed.longValue).inhale } }
    val running=start>=0 && seconds>0
    val tint=h.tint
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=MaterialTheme.colorScheme.surface,contentColor=ink) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=10.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Text(h.label,fontWeight=FontWeight.SemiBold,fontSize=21.sp,textAlign=TextAlign.Center)
            Text(if(h.fullDays(now)>0) daysText(h.fullDays(now)) else h.timer(now),
                fontWeight=FontWeight.Bold,fontSize=28.sp,lineHeight=36.sp)
            Text(phrase,Modifier.padding(vertical=12.dp),textAlign=TextAlign.Center,color=secondary)
            if(running) {
                Box(Modifier.size(168.dp),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.matchParentSize()) {
                        val extent=size.minDimension*.5f
                        val r=extent*(if(reduced) 1f else breath(elapsed.longValue).scale)
                        drawCircle(tint.copy(.08f),extent)
                        drawCircle(Brush.radialGradient(listOf(tint.copy(.08f),tint.copy(.30f)),radius=r),r)
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(if(inhale) loc("Вдох","Inhale","Nefes al") else loc("Выдох","Exhale","Nefes ver"),fontWeight=FontWeight.Medium)
                        Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),fontSize=20.sp)
                    }
                }
                Text(loc("Дыши в удобном для тебя ритме.","Breathe at a comfortable pace.","Kendi ritminde nefes al."),
                    Modifier.padding(top=8.dp),color=secondary,fontSize=14.sp,textAlign=TextAlign.Center)
            } else {
                if(start>=0) Text(loc("Пять минут прошли. Как ты сейчас?","Five minutes are up. How do you feel?","Beş dakika geçti. Nasıl hissediyorsun?"))
                Button(onClick={ elapsed.longValue=0; start=SystemClock.elapsedRealtime() },
                    modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)) {
                    Text(loc("Подышать · 5 минут","Breathe · 5 minutes","Nefes molası · 5 dakika"))
                }
            }
            TextButton(onClick=close,modifier=Modifier.fillMaxWidth().padding(top=6.dp,bottom=10.dp)) {
                Text(loc("Мне стало легче","I feel better","Daha iyiyim"))
            }
        }
    }
}
