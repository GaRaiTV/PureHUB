package local.purehub.app

import androidx.compose.animation.core.*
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

val phrases = listOf("У тебя получается.", "Сегодня ты выбрал себя.",
    "Каждый день имеет значение.", "Твой ритм. Твой результат.",
    "Сегодня в твою пользу.", "Замечай даже маленькие победы.",
    "Дай себе время.")

@Composable
private fun liveTime(clock: Clock, visible: Boolean): Instant {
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
fun Home(prefs: Prefs, clock: Clock, select: (String) -> Unit, edit: (String) -> Unit, awards: (String) -> Unit) {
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
        val glide = remember { tween<Float>(390, easing = FastOutSlowInEasing) }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), pageSpacing = 4.dp,
            flingBehavior = PagerDefaults.flingBehavior(state=pager, snapAnimationSpec=glide),
            verticalAlignment = Alignment.Top) { page ->
            val habit = pages[page]
            val now = liveTime(clock, page == pager.currentPage)
            val progress = remember(habit, now.epochSecond) { habit.progress(now) }
            Column(Modifier.fillMaxSize().graphicsLayer {
                val offset = (pager.currentPage-page + pager.currentPageOffsetFraction).coerceIn(-1f,1f)
                val travel = offset.absoluteValue
                alpha = 1f - .68f*travel
                scaleX = 1f - .115f*travel
                scaleY = scaleX
                translationX = size.width * .055f * offset
            }.verticalScroll(rememberScrollState()).padding(top=8.dp, bottom=DockSpace),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp, BiasAlignment.Vertical(-.5f))) {
                Box(Modifier.graphicsLayer {
                    translationX = size.width * .09f * (pager.currentPage - page + pager.currentPageOffsetFraction)
                }, contentAlignment=Alignment.Center) { Ring(habit, now, progress) }
                if (pages.size > 1) {
                    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                        pages.forEachIndexed { i, h ->
                            Box(Modifier.size(29.dp).clickable {
                                scope.launch { pager.animateScrollToPage(i, animationSpec=glide) }
                            }.semantics {
                                contentDescription = h.kind.label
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
                Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Изменить дату и время") {
                    tap(); edit(habit.id)
                }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Mark.Calendar, 23.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(habit.dateLabel, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(14.dp))
                Panel(onClick = { awards(habit.id) }) {
                    GoalLine(habit, progress, true)
                }
                Spacer(Modifier.height(12.dp))
                val day = now.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
                Panel {
                    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(16.dp, 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Mark.Sun, 39.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(phrases[Math.floorMod(day.toInt(), phrases.size)], fontSize = 17.sp,
                            lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Ring(habit: Habit, now: Instant, progress: Progress) {
    val bg = track
    val fg = lime
    val days = habit.fullDays(now)
    val time = habit.timer(now)
    BoxWithConstraints(Modifier.fillMaxWidth(.84f).widthIn(max = 370.dp).aspectRatio(1f)
        .clearAndSetSemantics {
            contentDescription = "${habit.kind.label}, ${daysText(days)}, $time"
            progressBarRangeInfo = ProgressBarRangeInfo(progress.percent / 100f, 0f..1f)
        }, contentAlignment = Alignment.Center) {
        val d = maxWidth.value
        val density = LocalDensity.current
        val scale = min(density.fontScale, 1.12f)
        fun spAt(factor: Float) = with(density) { (factor * d * scale).dp.toSp() }
        val fraction = habit.elapsed(now).toFloat() / (progress.next.at.epochSecond - habit.start.toEpochSecond())
        Canvas(Modifier.fillMaxSize().padding((d * .023f).dp)) {
            val stroke = Stroke(size.width * .04f, cap = StrokeCap.Round)
            drawCircle(bg, style = stroke)
            if (fraction > 0f) drawArc(fg, -90f, fraction.coerceIn(0f,1f) * 360, false, style = stroke)
        }
        val digits = days.toString().length
        val large = spAt(min(.33f, 1.19f / digits) / scale)
        val text = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false), textAlign = TextAlign.Center)
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (d * .012f).dp)) {
            Text(habit.kind.label, style = text, fontWeight = FontWeight.Medium, color = secondary, fontSize = spAt(.072f))
            Box(contentAlignment = Alignment.Center) {
                Text(days.toString(), style = text, fontSize = large,
                    fontFamily = androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(R.font.counter)),
                    letterSpacing = (-.042).em, maxLines = 1, softWrap = false)
            }
            Text(unitDays(days), style = text, fontWeight = FontWeight.Bold, fontSize = spAt(.087f))
            Spacer(Modifier.height((d * .022f).dp))
            Text(time, style = text.copy(fontFeatureSettings = "tnum"), color = secondary,
                fontSize = spAt(.074f), fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun GoalLine(habit: Habit, progress: Progress, arrow: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 83.dp).padding(16.dp, 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Glyph(Mark.Cup, 40.dp, lime)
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
fun Awards(prefs: Prefs, clock: Clock, select: (String) -> Unit) {
    val now = liveTime(clock, true)
    val habit = prefs.active.firstOrNull { it.id == prefs.selected } ?: prefs.active.first()
    val progress = habit.progress(now)
    val days = habit.fullDays(now)
    var menu by remember { mutableStateOf(false) }
    val tap = pulse()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=DockSpace)) {
        Heading("Награды")
        Box {
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(plate)
                .clickable(role = Role.Button) { tap(); menu = true }.heightIn(min = 48.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(habit.kind.label, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Glyph(Mark.Down, 21.dp)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = plate) {
                prefs.active.forEach { h ->
                    DropdownMenuItem(text = { Text(h.kind.label, color = if (h == habit) accent else ink) },
                        onClick = { tap(); menu = false; select(h.id) })
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Panel {
            GoalLine(habit, progress, false)
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.percent / 100f).clip(CircleShape).background(lime))
                }
                Spacer(Modifier.width(12.dp))
                Text("${progress.percent}%", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("$days из ${progress.total} " + plural(progress.total, "дня", "дней", "дней"), color = secondary, fontSize = 15.sp,
                modifier = Modifier.padding(start = 16.dp, bottom = 14.dp))
        }
        Text("Полученные награды", fontWeight = FontWeight.Bold, fontSize = 22.sp,
            lineHeight = 27.sp, modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 12.dp).semantics { heading() })
        if (progress.earned.isEmpty()) Text("Первая награда откроется через 24 часа после старта.",
            color = secondary, modifier = Modifier.padding(8.dp))
        val columns = if (LocalDensity.current.fontScale > 1.5f) 1 else 2
        progress.earned.chunked(columns).forEach { goals ->
            Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                goals.forEach { goal ->
                    Panel(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 100.dp).padding(9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Glyph(badges[goal.badge], 45.dp, lime)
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
