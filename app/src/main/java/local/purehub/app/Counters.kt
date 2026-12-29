package local.purehub.app

import androidx.compose.animation.core.*
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.absoluteValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

@Composable
fun liveTime(clock: Clock, visible: Boolean): Instant {
    val owner = LocalLifecycleOwner.current
    val now by produceState(remember(clock) {clock.instant()}, visible, owner, clock) {
        if (visible) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = clock.instant()
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }
    return now
}

// Wall-clock boundaries for content that has no seconds display. Calendar dates
// follow the original time zone while elapsed days always last 24 hours.
internal fun nextSummary(now:Instant,habits:List<Habit>,zone:ZoneId,awards:Boolean):Instant {
    fun midnight(z:ZoneId)=now.atZone(z).toLocalDate().plusDays(1).atStartOfDay(z).toInstant()
    var next=midnight(zone)
    for(h in habits) {
        if(!h.active) continue
        next=minOf(next,h.nextDay(now),midnight(ZoneId.of(h.zone)))
        if(awards) {
            val goal=h.progress(now).next.at
            val diff=goal.epochSecond-now.epochSecond
            val boundary=goal.minusSeconds(((diff-1)/DAY)*DAY)
            next=minOf(next,boundary)
        }
    }
    return next
}

@Composable
internal fun summaryTime(clock:Clock,habits:List<Habit>,visible:Boolean=true,awards:Boolean=false):Instant {
    val owner=LocalLifecycleOwner.current
    val app=androidx.compose.ui.platform.LocalContext.current.applicationContext as HubApp
    val revision=app.wallRevision.intValue
    val now by produceState(remember(clock) { clock.instant() },owner,clock,habits,visible,awards,revision) {
        if(visible) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while(true) {
                val current=clock.instant()
                value=current
                val next=nextSummary(current,habits,ZoneId.systemDefault(),awards)
                delay((next.toEpochMilli()-current.toEpochMilli()).coerceAtLeast(1L))
            }
        }
    }
    return now
}

// Only this scope subscribes to one-second ticks on the home page.
@Composable
private fun LiveRing(h:Habit,clock:Clock,visible:Boolean,diameter:Dp,edit:()->Unit) {
    Ring(h,liveTime(clock,visible),diameter=diameter,onEdit=edit)
}

@Composable
fun Home(prefs: Prefs, clock: Clock, save: Save, select: (String) -> Unit, edit: (String) -> Unit, more: (Extra,String)->Unit, scroll:ScrollState) {
    val pages = prefs.active
    val tap = pulse()
    val scope = rememberCoroutineScope()
    key(pages.map { it.id }) {
        val pager = rememberPagerState(initialPage = pages.indexOfFirst { it.id == prefs.selected }.coerceAtLeast(0)) { pages.size }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.drop(1).collect { index ->
                tap()
                select(pages[index].id)
            }
        }
        val look=LocalAppearance.current
        val speed = look.speed
        val glide = remember(speed,look.reducedEffects) {
            tween<Float>(if(look.reducedEffects) 0 else speed.duration(380), easing=FastOutSlowInEasing)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val strip = if (pages.size>1) 48.dp else 12.dp
            // Keep the same ring size on adjacent pages. Reserve room for the
            // tallest card stack, but allow scrolling instead of shrinking text.
            val cards=pages.maxOf { h ->
                val goal=look.showGoal && h.journal.target!=null
                val saving=look.showSavings && h.journal.saving!=null
                (if(goal) 94 else 0)+(if(saving) 72 else 0)+
                    (if((look.showGoal && !goal) || (look.showSavings && !saving)) 58 else 0)
            }
            val split=supportSplit(maxWidth)
            val stacked=split==null
            val reserve=DockSpace+strip+(8+45+48+cards+(if(look.motivation) 74 else 0)+
                (if(stacked) 114 else 58)).dp
            val diameter = minOf(332.dp, maxWidth*(if(look.showSavings) .815f else .84f),
                (maxHeight*(if(look.showSavings) .42f else .445f)).coerceAtLeast(206.dp),
                (maxHeight-reserve).coerceAtLeast(218.dp))
            // The dot strip is anchored to the ring's bounds, outside the compressed pages.
            HomeScroll(scroll) {
                HorizontalPager(state=pager, modifier=Modifier.fillMaxWidth(), key={ pages[it].id },
                    flingBehavior=PagerDefaults.flingBehavior(state=pager, snapAnimationSpec=glide),
                    verticalAlignment=Alignment.Top) { page ->
                    val stored=pages[page]
                    // Begin the transition on touch, without waiting for disk and widget updates.
                    var period by remember(stored.id) { mutableStateOf(stored.scale) }
                    val habit=remember(stored,period) { stored.copy(scale=period) }
                    val focused=page==pager.currentPage
                    val now=summaryTime(clock,listOf(stored),focused)
                    Column(Modifier.fillMaxWidth().graphicsLayer {
                        val offset = (pager.currentPage-page + pager.currentPageOffsetFraction).coerceIn(-1f,1f)
                        val travel = if(look.reducedEffects) 0f else offset.absoluteValue
                        // Compress the outgoing page towards its outside edge. The incoming
                        // page expands into the free space at the same rate, tracking the finger.
                        scaleX = (1f-travel).coerceAtLeast(.001f)
                        scaleY = 1f - .20f * travel
                        translationX = if(look.reducedEffects) 0f else size.width * .5f * offset
                        alpha = (1f - travel*travel).coerceIn(0f,1f)
                    },horizontalAlignment=Alignment.CenterHorizontally) {
                        LiveRing(habit,clock,focused,diameter) { tap(); edit(habit.id) }
                        Spacer(Modifier.height(strip))
                        ScalePicker(period) { next ->
                            period=next
                            save { it.editHabit(habit.id) { current -> current.copy(scale=next) } }
                        }
                        Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = loc("Изменить дату и время","Change date and time","Tarih ve saati değiştir")) {
                            tap(); edit(habit.id)
                        }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(Mark.Calendar, 23.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(habit.dateLabel, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
                        }
                        HomeCards(habit,now,save,page==pager.settledPage && !pager.isScrollInProgress)
                        if (prefs.appearance.motivation) {
                            Spacer(Modifier.height(12.dp))
                            Motivation(habit,now)
                        }
                        Spacer(Modifier.height(10.dp))
                        SupportActions(split,{more(Extra.Help,habit.id)}) { more(Extra.Restart,habit.id) }
                    }
                }
                if (pages.size>1) Box(Modifier.align(Alignment.TopCenter).padding(top=diameter)) {
                    HabitDots(pager,pages,strip) { index ->
                        scope.launch { pager.animateScrollToPage(index,animationSpec=glide) }
                    }
                }
            }
        }
    }
}

@Composable
fun Arc(value: Float, fg: Color = lime, weight: Weight = Weight.Regular, sweep: State<Float>? = null) {
    val look=LocalAppearance.current
    val bg=if(look.glass) ink.copy(if(ink.luminance()>.5f) .16f else .11f) else track
    val glow=LocalDrawCost.current==DrawCost.Full && look.glass && !look.reducedEffects && look.shine>0
    Canvas(Modifier.fillMaxSize()) {
        val fraction=sweep?.value ?: value
        val thickness=size.minDimension*weight.ratio
        val stroke=Stroke(thickness,cap=StrokeCap.Round)
        val inset=thickness/2+1f
        val r=size.minDimension/2-inset
        if (glow && fraction>0f) {
            for (i in 1..3) drawArc(fg.copy(alpha=look.shine*.00086f),-90f,360f*fraction,false,
                topLeft=androidx.compose.ui.geometry.Offset(inset,inset),
                size=androidx.compose.ui.geometry.Size(2*r,2*r),
                style=Stroke(thickness*(1f+.43f*i),cap=StrokeCap.Round))
        }
        drawCircle(bg,radius=r,style=stroke)
        if(fraction>=1f) drawCircle(fg,radius=r,style=stroke)
        else if(fraction>0f) drawArc(fg,-90f,360f*fraction,false,
            topLeft=androidx.compose.ui.geometry.Offset(inset,inset),
            size=androidx.compose.ui.geometry.Size(2*r,2*r),style=stroke)
    }
}

// Measure the device's actual glyph metrics, including its accessibility font scale.
// A large or unusually wide system face shrinks only when it would exceed its slot.
@Composable
fun Fitted(text: String, width: Dp, height: Dp, desired: TextUnit, weight: FontWeight,
           tint: Color, lines: Int = 1, digits: Boolean = false, compact: Boolean = false) {
    val density=LocalDensity.current
    val measure=rememberTextMeasurer()
    val style=TextStyle(fontFamily=FontFamily.Default,fontWeight=weight,textAlign=TextAlign.Center,
        platformStyle=PlatformTextStyle(includeFontPadding=false),
        fontFeatureSettings=if(digits) "tnum" else null)
    val maxW=with(density){width.roundToPx()}
    val maxH=with(density){height.roundToPx()}
    val size=remember(text,style,maxW,maxH,density,measure,desired,lines) {
        var candidate=desired.value
        for(i in 0..35) {
            val result=measure.measure(text,style.copy(fontSize=candidate.sp),maxLines=lines,
                softWrap=lines>1,constraints=Constraints(maxWidth=maxW))
            if(!result.hasVisualOverflow && result.size.height<=maxH) break
            candidate*=.94f
        }
        candidate.sp
    }
    Text(text,if(compact) Modifier.widthIn(max=width) else Modifier.width(width),style=style,color=tint,fontSize=size,maxLines=lines,softWrap=lines>1)
}

@Composable
fun Ring(habit: Habit, now: Instant, preview: Boolean = false, diameter: Dp? = null, onEdit:(()->Unit)?=null) {
    val reading=remember(habit,now) { habit.reading(now) }
    val detail=reading.detail
    val n=reading.count
    val unit=habit.scale.unit(n)
    val bounds=if (diameter!=null) Modifier.size(diameter) else Modifier.widthIn(max=if(preview) 182.dp else 354.dp).fillMaxWidth(if(preview) 1f else .82f).aspectRatio(1f)
    // Keep the gesture alive across second ticks. Pager movement cancels a pending long press.
    val edit by rememberUpdatedState(onEdit)
    val editLabel=loc("Изменить счётчик","Edit counter","Sayacı düzenle")
    val gesture=if(onEdit==null) Modifier else Modifier.pointerInput(habit.id) {
        detectTapGestures(onLongPress={ edit?.invoke() })
    }
    BoxWithConstraints(bounds.then(gesture).clearAndSetSemantics {
            if(onEdit!=null) onLongClick(label=editLabel) { onEdit(); true }
            contentDescription="${habit.label}, $n $unit, ${detail}"
            progressBarRangeInfo=ProgressBarRangeInfo(reading.fraction,0f..1f)
        },contentAlignment=Alignment.Center) {
        val d=maxWidth
        val look=LocalAppearance.current
        val speed=look.speed
        val transition=updateTransition(habit.scale,label="Period")
        val sweep=transition.animateFloat(transitionSpec={
            if(initialState==targetState || look.reducedEffects) snap() else tween(speed.duration(410),easing=FastOutSlowInEasing)
        },label="Period progress") { scale ->
            if (preview) .74f else if (scale==habit.scale) reading.fraction else habit.copy(scale=scale).reading(now).fraction
        }
        Arc(reading.fraction,habit.tint,habit.style.weight,sweep)
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                HabitSymbol(habit, d*.079f, d*.023f)
                Fitted(habit.label,d*.54f,d*.128f,(d.value*.072f).sp,
                    FontWeight.Medium,secondary,lines=2,compact=true)
            }
            Spacer(Modifier.height(d*.018f))
            transition.PeriodLine(look,digits=true) { scale ->
                val display=if(scale==habit.scale) reading else habit.copy(scale=scale).reading(now)
                Fitted(display.count.toString(),d*.82f,d*.393f,(d.value*.345f).sp,FontWeight.Black,ink,digits=true)
            }
            transition.PeriodLine(look) { scale ->
                val count=if(scale==habit.scale) n else habit.copy(scale=scale).reading(now).count
                Fitted(scale.unit(count),d*.69f,d*.11f,(d.value*.083f).sp,FontWeight.SemiBold,ink)
            }
            Spacer(Modifier.height(d*.017f))
            transition.PeriodLine(look) { scale ->
                val display=if(scale==habit.scale) reading else habit.copy(scale=scale).reading(now)
                Fitted(if(scale==habit.scale) detail else display.detail,d*.59f,d*.09f,(d.value*.069f).sp,FontWeight.Medium,secondary,digits=true)
            }
        }
    }
}

// Each line rolls in its own slot. A ticking clock changes the text without restarting the transition.
@Composable
private fun Transition<Scale>.PeriodLine(look:Appearance,digits:Boolean=false,content:@Composable (Scale)->Unit) {
    val speed=look.speed
    // Feather the slot edges only while rolling. At rest no offscreen layer is needed.
    val slot=Modifier.drawWithCache {
        val paint=Paint()
        val bounds=Rect(Offset.Zero,size)
        val fade=Brush.verticalGradient(0f to Color.Transparent,.23f to Color.Black,
            .77f to Color.Black,1f to Color.Transparent)
        onDrawWithContent {
            if (!this@PeriodLine.isRunning || look.reducedEffects) drawContent()
            else {
                val canvas=drawContext.canvas
                canvas.saveLayer(bounds,paint)
                canvas.save()
                canvas.clipRect(bounds)
                drawContent()
                drawRect(fade,blendMode=BlendMode.DstIn)
                canvas.restore()
                canvas.restore()
            }
        }
    }
    AnimatedContent(slot,transitionSpec={
        if(look.reducedEffects) fadeIn(snap()) togetherWith fadeOut(snap())
        else {
            val dir=if(targetState.ordinal>initialState.ordinal) 1 else -1
            val travel=tween<IntOffset>(speed.duration(375),easing=FastOutSlowInEasing)
            val zoom=tween<Float>(speed.duration(355),easing=FastOutSlowInEasing)
            val distance=if(digits) .72f else .92f
            (fadeIn(tween(speed.duration(235),delayMillis=speed.duration(80))) +
                scaleIn(zoom,initialScale=if(digits) .86f else 1f) +
                slideInVertically(travel) { (dir*it*distance).toInt() }) togetherWith
                (fadeOut(tween(speed.duration(190))) +
                    scaleOut(zoom,targetScale=if(digits) .86f else 1f) +
                    slideOutVertically(travel) { (-dir*it*distance).toInt() })
        }
    },contentAlignment=Alignment.Center) { content(it) }
}

@Composable
private fun Motivation(h: Habit, now: Instant) {
    val day=now.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    val notes=h.notes()
    var shift by rememberSaveable(h.id) { mutableIntStateOf(0) }
    val index=Math.floorMod(day+shift+(if(h.custom) h.id.hashCode() else 0),notes.size.toLong()).toInt()
    Panel(onClick={ shift=(shift+1)%notes.size }) {
        Row(Modifier.fillMaxWidth().heightIn(min=62.dp).padding(horizontal=14.dp,vertical=9.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph(Mark.Sun,32.dp)
            Spacer(Modifier.width(12.dp))
            Crossfade(notes[index],modifier=Modifier.weight(1f),animationSpec=tween(LocalAppearance.current.speed.duration(230)),label=loc("Фраза дня","Daily inspiration","Günün sözü")) { line ->
                Text(line,fontSize=16.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.semantics { contentDescription=loc("Следующая фраза","Next message","Sonraki söz") }) { Glyph(Mark.Refresh,18.dp,secondary) }
        }
    }
}

@Composable
private fun GoalLine(habit: Habit, progress: Progress, arrow: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 83.dp).padding(16.dp, 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Glyph(Mark.Cup, 40.dp, habit.tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(habit.target(progress.next), fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(remaining(progress.left), color = secondary, fontSize = 16.sp, lineHeight = 20.sp)
        }
        if (arrow) Glyph(Mark.Right, 20.dp)
    }
}

@Composable
fun HabitChooser(choices:List<Habit>, habit:Habit, select:(String)->Unit) {
    var menu by remember { mutableStateOf(false) }
    val tap = pulse()
    val look = LocalAppearance.current
    val rotation by animateFloatAsState(if(menu) 180f else 0f,
        if(look.reducedEffects) snap() else tween(look.speed.duration(210)), label="Habit menu")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val menuWidth = maxWidth
        Row(Modifier.fillMaxWidth().panelMaterial(CircleShape)
            .clickable(role=Role.Button) { tap(); menu=true }
            .heightIn(min=50.dp).padding(horizontal=17.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            HabitSymbol(habit,23.dp,11.dp)
            Text(habit.label,Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Medium)
            Glyph(Mark.Down,21.dp,modifier=Modifier.graphicsLayer { rotationZ=rotation })
        }
        val shape = RoundedCornerShape(22.dp)
        DropdownMenu(expanded=menu,onDismissRequest={ menu=false },
            modifier=Modifier.width(menuWidth).then(if(look.glass) Modifier.lens(shape,popup=true) else Modifier),
            shape=shape, containerColor=if(look.glass) Color.Transparent else plate,
            tonalElevation=0.dp, shadowElevation=if(look.reducedEffects) 0.dp else 7.dp,
            offset=DpOffset(0.dp,5.dp)) {
            choices.forEach { h ->
                val chosen=h.id==habit.id
                Row(Modifier.padding(horizontal=7.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if(chosen) accent.copy(.12f) else Color.Transparent)
                    .clickable(role=Role.Button) { menu=false; if(!chosen) { tap(); select(h.id) } }
                    .semantics { selected=chosen }
                    .heightIn(min=50.dp).padding(horizontal=10.dp,vertical=7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    HabitSymbol(h,23.dp,11.dp)
                    Text(h.label,Modifier.weight(1f),fontSize=17.sp,color=ink,
                        fontWeight=if(chosen) FontWeight.SemiBold else FontWeight.Normal)
                    if(chosen) Glyph(Mark.Check,20.dp,accent)
                }
            }
        }
    }
}

@Composable
fun Awards(prefs: Prefs, clock: Clock, select: (String) -> Unit, more:(Extra,String)->Unit) {
    val habit = prefs.active.firstOrNull { it.id == prefs.selected } ?: prefs.active.first()
    val now=summaryTime(clock,listOf(habit),awards=true)
    val progress = remember(habit,now.epochSecond) { habit.progress(now,showUpcoming=true) }
    val days = habit.fullDays(now)
    Column(Modifier.fillMaxSize().verticalScroll(tabScroll()).padding(bottom=DockSpace)) {
        Heading(achievementsLabel)
        HabitChooser(prefs.active,habit,select)
        Spacer(Modifier.height(10.dp))
        Panel {
            GoalLine(habit, progress, false)
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.percent / 100f).clip(CircleShape).background(habit.tint))
                }
                Spacer(Modifier.width(12.dp))
                Text("${progress.percent}%", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(loc("$days из ${progress.total} ","$days of ${progress.total} ","$days / ${progress.total} ") + plural(progress.total, loc("дня","days","gün"), loc("дней","days","gün"), loc("дней","days","gün")), color = secondary, fontSize = 15.sp,
                modifier = Modifier.padding(start = 16.dp, bottom = 14.dp))
        }
        Spacer(Modifier.height(10.dp))
        Panel {
            Option(Mark.Share,loc("Поделиться достижением","Share achievement","Başarıyı paylaş"),action={more(Extra.Share,habit.id)})
        }
        Text(loc("Полученные награды","Earned awards","Kazanılan ödüller"), fontWeight = FontWeight.Bold, fontSize = 22.sp,
            lineHeight = 27.sp, modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 12.dp).semantics { heading() })
        if (progress.earned.isEmpty()) Text(loc("Первая награда откроется через 24 часа после старта.","Your first award unlocks 24 hours after you start.","İlk ödül başlangıçtan 24 saat sonra açılır."),
            color = secondary, modifier = Modifier.padding(8.dp))
        val columns = if (LocalDensity.current.fontScale > 1.5f) 1 else 2
        progress.earned.chunked(columns).forEach { goals ->
            Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                goals.forEach { goal ->
                    Panel(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 100.dp).padding(9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Glyph(badges[goal.badge], 45.dp, habit.tint)
                            Spacer(Modifier.height(4.dp))
                            Text(goal.label, fontWeight = FontWeight.Medium, fontSize = 17.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
                if (goals.size < columns) Spacer(Modifier.weight(1f))
            }
        }

        Section(loc("Предстоящие награды","Upcoming awards","Yaklaşan ödüller"))
        Panel {
            progress.upcoming.forEachIndexed { index,goal ->
                if(index>0) Rule()
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=15.dp,vertical=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Glyph(badges[goal.badge],26.dp,secondary)
                    Spacer(Modifier.width(12.dp))
                    Text(goal.label,Modifier.weight(1f),fontWeight=FontWeight.Medium)
                    Glyph(Mark.Lock,17.dp,secondary)
                }
            }
        }
    }
}
