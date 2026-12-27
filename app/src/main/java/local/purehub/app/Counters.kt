package local.purehub.app

import androidx.compose.animation.core.*
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.selection.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlin.math.absoluteValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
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
    val now by produceState(clock.instant(), visible, owner, clock) {
        if (visible) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = clock.instant()
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }
    return now
}

@Composable
fun Home(prefs: Prefs, clock: Clock, save: Save, select: (String) -> Unit, edit: (String) -> Unit, calendar: (String)->Unit, awards: (String) -> Unit) {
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
        val speed = prefs.appearance.speed
        val glide = remember(speed) { tween<Float>(speed.duration(430), easing = FastOutSlowInEasing) }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), pageSpacing = 0.dp,
            flingBehavior = PagerDefaults.flingBehavior(state=pager, snapAnimationSpec=glide),
            verticalAlignment = Alignment.Top) { page ->
            val habit = pages[page]
            val now = liveTime(clock, page == pager.currentPage)
            val progress = remember(habit, now.epochSecond) { habit.progress(now) }
            Column(Modifier.fillMaxSize().graphicsLayer {
                val offset = (pager.currentPage-page + pager.currentPageOffsetFraction).coerceIn(-1f,1f)
                val travel = offset.absoluteValue
                // Compress the outgoing page towards its outside edge. The incoming
                // page expands into the free space at the same rate, tracking the finger.
                scaleX = (1f-travel).coerceAtLeast(.001f)
                scaleY = 1f - .20f * travel
                translationX = size.width * .5f * offset
                alpha = (1f - travel*travel).coerceIn(0f,1f)
            }.verticalScroll(rememberScrollState()).padding(top=8.dp, bottom=DockSpace),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp, BiasAlignment.Vertical(-.5f))) {
                Ring(habit,now)
                if (pages.size > 1) {
                    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                        pages.forEachIndexed { i, h ->
                            Box(Modifier.size(29.dp).clickable {
                                scope.launch { pager.animateScrollToPage(i, animationSpec=glide) }
                            }.semantics {
                                contentDescription = h.label
                                selected = page == i
                            }, contentAlignment = Alignment.Center) {
                                val weight = 1f - (pager.currentPage + pager.currentPageOffsetFraction - i)
                                    .absoluteValue.coerceAtMost(1f)
                                Box(Modifier.size((8f+10f*weight).dp,8.dp)
                                    .background(lerp(ink.copy(.18f),accent,weight),CircleShape))
                            }
                        }
                    }
                } else Spacer(Modifier.height(14.dp))
                ScalePicker(habit,save)
                Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = loc("Изменить дату и время","Change date and time","Tarih ve saati değiştir")) {
                    tap(); edit(habit.id)
                }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Mark.Calendar, 23.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(habit.dateLabel, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
                }
                CounterTools(habit,now,save,{ calendar(habit.id) },page==pager.settledPage && !pager.isScrollInProgress)
                if (habit.journal.target==null) {
                    Spacer(Modifier.height(6.dp))
                    Panel(onClick = { awards(habit.id) }) { GoalLine(habit,progress,true) }
                }
                if (prefs.appearance.motivation) {
                    Spacer(Modifier.height(12.dp))
                    Motivation(habit,now)
                }
            }
        }
    }
}

@Composable
private fun ScalePicker(h: Habit,save: Save) {
    val tap = pulse()
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(plate).padding(3.dp)
        .selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
        Scale.entries.forEach { scale ->
            val chosen=scale==h.scale
            val bg by animateColorAsState(if(chosen) accent else Color.Transparent,tween(LocalAppearance.current.speed.duration(190)),label=loc("Единица","Unit","Birim"))
            BoxWithConstraints(Modifier.weight(1f).heightIn(min=36.dp).clip(CircleShape)
                .background(bg).selectable(chosen,role=Role.RadioButton) {
                    if(!chosen) {
                        tap()
                        save { p -> p.habits.find { it.id==h.id }?.let { p.update(it.copy(scale=scale)) } ?: p }
                    }
                },contentAlignment=Alignment.Center) {
                Text(scale.title, maxLines=1, fontWeight=FontWeight.Medium,
                    fontSize=with(LocalDensity.current){minOf(15.sp.toDp(),maxWidth/4.55f).toSp()},
                    color=if(chosen) MaterialTheme.colorScheme.onPrimary else ink)
            }
        }
    }
}

@Composable
fun Arc(fraction: Float, fg: Color = lime, weight: Weight = Weight.Regular) {
    val bg=track
    Canvas(Modifier.fillMaxSize()) {
        val thickness=size.minDimension*weight.ratio
        val stroke=Stroke(thickness,cap=StrokeCap.Round)
        val inset=thickness/2+1f
        val r=size.minDimension/2-inset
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
           tint: Color, lines: Int = 1, digits: Boolean = false) {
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
    Text(text,Modifier.width(width),style=style,color=tint,fontSize=size,maxLines=lines,softWrap=lines>1)
}

@Composable
fun Ring(habit: Habit, now: Instant, preview: Boolean = false) {
    val reading=habit.reading(now)
    val n=reading.count
    val unit=habit.scale.unit(n)
    BoxWithConstraints(Modifier.widthIn(max=if(preview) 182.dp else 354.dp).fillMaxWidth(if(preview) 1f else .82f).aspectRatio(1f)
        .clearAndSetSemantics {
            contentDescription="${habit.label}, $n $unit, ${reading.detail}"
            progressBarRangeInfo=ProgressBarRangeInfo(reading.fraction,0f..1f)
        },contentAlignment=Alignment.Center) {
        val d=maxWidth
        Arc(if (preview) .74f else reading.fraction,habit.tint,habit.style.weight)
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            val marked=habit.style.symbol!=Symbol.Default
            Row(verticalAlignment=Alignment.CenterVertically) {
                if (marked) {
                    Glyph(habit.mark,d*.078f,habit.tint)
                    Spacer(Modifier.width(d*.016f))
                }
                Fitted(habit.label,d*(if(marked) .525f else .65f),d*.128f,(d.value*.072f).sp,
                    FontWeight.Medium,secondary,lines=2)
            }
            Spacer(Modifier.height(d*.018f))
            Fitted(n.toString(),d*.82f,d*.393f,(d.value*.345f).sp,FontWeight.Black,ink,digits=true)
            Fitted(unit,d*.69f,d*.11f,(d.value*.083f).sp,FontWeight.SemiBold,ink)
            Spacer(Modifier.height(d*.017f))
            Fitted(reading.detail,d*.59f,d*.09f,(d.value*.069f).sp,FontWeight.Medium,secondary,digits=true)
        }
    }
}

@Composable
private fun Motivation(h: Habit, now: Instant) {
    val day=now.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    val notes=h.notes()
    var shift by rememberSaveable(h.id) { mutableIntStateOf(0) }
    val index=Math.floorMod(day+shift+(if(h.custom) h.id.hashCode() else 0),notes.size.toLong()).toInt()
    Panel(onClick={ shift=(shift+1)%notes.size }) {
        Row(Modifier.fillMaxWidth().heightIn(min=72.dp).padding(horizontal=14.dp,vertical=11.dp),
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
fun Awards(prefs: Prefs, clock: Clock, select: (String) -> Unit, save:Save, more:(Extra,String)->Unit, calendar:(String)->Unit) {
    val now = liveTime(clock, true)
    val habit = prefs.active.firstOrNull { it.id == prefs.selected } ?: prefs.active.first()
    val progress = habit.progress(now)
    val days = habit.fullDays(now)
    var menu by remember { mutableStateOf(false) }
    val tap = pulse()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=DockSpace)) {
        Heading(loc("Награды","Awards","Ödüller"))
        Box {
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(plate)
                .clickable(role = Role.Button) { tap(); menu = true }.heightIn(min = 48.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(habit.label, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Glyph(Mark.Down, 21.dp)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = plate) {
                prefs.active.forEach { h ->
                    DropdownMenuItem(text = { Text(h.label, color = if (h == habit) accent else ink) },
                        onClick = { tap(); menu = false; select(h.id) })
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        CounterTools(habit,now,save,{ calendar(habit.id) },true)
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
            Option(Mark.Chart,loc("Статистика","Statistics","İstatistikler"),action={more(Extra.Statistics,habit.id)})
            Rule()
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
    }
}
