package local.purehub.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.Instant
import kotlin.math.*

private enum class Tool { Goal, Saving }

@Composable
private fun RowScope.ToolButton(mark: Mark, name: String, onClick: ()->Unit) {
    val tap=pulse()
    val compact=LocalDensity.current.fontScale>1.18f
    BoxWithConstraints(Modifier.weight(1f).clip(CircleShape).background(accent.copy(.08f))
        .clickable(role=Role.Button) { tap(); onClick() }.heightIn(min=44.dp),
        contentAlignment=Alignment.Center) {
        val stack=compact || maxWidth<99.dp
        if (stack) Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(vertical=5.dp)) {
            Glyph(mark,18.dp,accent)
            Fitted(name,this@BoxWithConstraints.maxWidth-6.dp,23.dp,14.sp,FontWeight.Medium,ink)
        } else Row(verticalAlignment=Alignment.CenterVertically) {
            Glyph(mark,18.dp,accent)
            Spacer(Modifier.width(5.dp))
            Text(name,fontSize=14.sp,maxLines=1,fontWeight=FontWeight.Medium)
        }
    }
}

@Composable
fun CounterTools(h: Habit, now: Instant, save: Save, calendar: ()->Unit, visible: Boolean) {
    var open by rememberSaveable(h.id) { mutableStateOf<Tool?>(null) }
    val days=h.fullDays(now)
    val journal=h.journal
    val target=journal.target
    val saving=journal.saving
    fun update(f:(Journal)->Journal) {
        save { state -> state.editHabit(h.id) { it.copy(journal=f(it.journal)) } }
        open=null
    }
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        ToolButton(Mark.Target,"Цель") { open=Tool.Goal }
        ToolButton(Mark.Wallet,"Экономия") { open=Tool.Saving }
        ToolButton(Mark.Calendar,"Календарь",calendar)
    }
    if (target!=null) {
        Spacer(Modifier.height(6.dp))
        PersonalBar(h,days,target) { open=Tool.Goal }
    }
    if (saving!=null) {
        Spacer(Modifier.height(8.dp))
        val stats=remember(journal.runs,days) { h.streaks(now) }
        SavingCard(saving,stats) { open=Tool.Saving }
    }
    when (open) {
        Tool.Goal -> GoalEditor(h,days,{open=null}) { next -> update { it.setTarget(next) } }
        Tool.Saving -> SavingEditor(h,h.streaks(now),{open=null}) { next -> update { it.copy(saving=next) } }
        null -> if (visible && target!=null && days>=target && !journal.seen) {
            Celebration(h,target) {
                save { state -> state.editHabit(h.id) {
                    if(it.epoch==h.epoch && it.journal.target==target) it.copy(journal=it.journal.copy(seen=true)) else it
                } }
            }
        }
    }
}

@Composable
private fun PersonalBar(h:Habit,days:Long,target:Int,edit:()->Unit) {
    val reached=days>=target
    val fraction=(days.toFloat()/target).coerceIn(0f,1f)
    val progress by animateFloatAsState(fraction,tween(LocalAppearance.current.speed.duration(450)),label="Личная цель")
    Panel(onClick=edit) {
        Column(Modifier.fillMaxWidth().padding(15.dp,13.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Glyph(if(reached) Mark.Medal else Mark.Target,26.dp,h.tint)
                Spacer(Modifier.width(10.dp))
                Text(if(reached) "Цель достигнута" else "Личная цель",Modifier.weight(1f),fontSize=18.sp,
                    fontWeight=FontWeight.Bold)
                Text("${(days.coerceAtMost(target.toLong())*100)/target}%",fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            }
            Box(Modifier.padding(vertical=9.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(track)
                .semantics { progressBarRangeInfo=ProgressBarRangeInfo(fraction,0f..1f) }) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(CircleShape).background(h.tint))
            }
            Text(if(reached) "${daysText(target.toLong())} · Выбрать новую цель"
                else "$days из $target ${plural(target.toLong(),"дня","дней","дней")} · ${remaining(target-days)}",fontSize=14.sp,color=secondary)
        }
    }
}

@Composable
private fun SavingCard(rate: Saving, stats: Streaks, edit:()->Unit) {
    Panel(onClick=edit) {
        Row(Modifier.fillMaxWidth().padding(15.dp,12.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Color(0xff00ad81).copy(.14f),CircleShape),contentAlignment=Alignment.Center) {
                Glyph(Mark.Wallet,24.dp,if(ink.luminance()>.5f) Color(0xff53e5bc) else Color(0xff00765b))
            }
            Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                Text("Сэкономлено за ${daysText(stats.total)}",fontSize=14.sp,lineHeight=18.sp,color=secondary)
                Text(rate.amount(stats.total),fontSize=23.sp,lineHeight=29.sp,fontWeight=FontWeight.Bold)
            }
            Glyph(Mark.Right,18.dp,secondary)
        }
    }
}

@Composable
private fun Choices(labels:List<String>,selected:Int,action:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical=8.dp),
        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { index,label ->
            val checked=index==selected
            BoxWithConstraints(Modifier.weight(1f).height(43.dp).clip(CircleShape)
                .background(if(checked) accent else ink.copy(.07f)).selectable(checked,role=Role.RadioButton) { action(index) },
                contentAlignment=Alignment.Center) {
                Fitted(label,maxWidth-6.dp,31.dp,16.sp,FontWeight.SemiBold,
                    if(checked) MaterialTheme.colorScheme.onPrimary else ink)
            }
        }
    }
}

@Composable
private fun GoalEditor(h:Habit,days:Long,cancel:()->Unit,apply:(Int?)->Unit) {
    val before=h.journal.target
    var raw by rememberSaveable(h.id) { mutableStateOf(before?.toString().orEmpty()) }
    val target=raw.toIntOrNull()?.takeIf { it in 1..MAX_GOAL }
    val options=listOf(30,100,365,1000)
    AlertDialog(onDismissRequest=cancel, title={ Text("Личная цель") },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("${h.label} · ${daysText(days)}",color=secondary)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(raw,{ if(it.length<=5 && it.all { c -> c in '0'..'9' }) raw=it },
                label={ Text("Количество дней") },singleLine=true,modifier=Modifier.fillMaxWidth(),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=raw.isNotEmpty() && target==null)
            Choices(options.map { it.toString() },options.indexOf(target)) { raw=options[it].toString() }
            Text(when {
                target==null -> "Выбери срок или введи от 1 до 99 999 дней."
                days>=target -> "Этот рубеж уже пройден. Отсчёт продолжится."
                else -> "${remaining(target-days)} · ${h.at(requireNotNull(h.epoch)+target*DAY).toLocalDate().readable()}"
            },fontSize=15.sp,color=secondary)
            if(before!=null) TextButton(onClick={apply(null)}) { Text("Убрать цель") }
        }
    },confirmButton={TextButton(enabled=target!=null,onClick={apply(target)}) { Text("Сохранить") }},
        dismissButton={TextButton(onClick=cancel) { Text("Отмена") }})
}

@Composable
private fun SavingEditor(h:Habit,stats:Streaks,cancel:()->Unit,apply:(Saving?)->Unit) {
    val before=h.journal.saving
    var raw by rememberSaveable(h.id) { mutableStateOf(before?.input().orEmpty()) }
    var unit by rememberSaveable(h.id) { mutableStateOf(before?.unit ?: MoneyUnit.RUB) }
    val rate=parseRate(raw)?.let { Saving(it,unit) }
    AlertDialog(onDismissRequest=cancel,title={Text("Экономия")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(h.label,color=secondary)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(raw,{ if(it.length<=12) raw=it },singleLine=true,modifier=Modifier.fillMaxWidth(),
                label={Text("Прежние траты в день")},isError=raw.isNotEmpty() && rate==null,
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            Choices(MoneyUnit.entries.map { it.symbol },unit.ordinal) { unit=MoneyUnit.entries[it] }
            if (rate!=null) {
                Text(rate.amount(stats.total),fontSize=24.sp,fontWeight=FontWeight.Bold)
                Text("За все серии · ${daysText(stats.total)}",color=secondary)
                if (stats.restarts>0) Text("За текущую серию · ${rate.amount(stats.current)}")
                Spacer(Modifier.height(8.dp))
                Text("За 30 дней · ${rate.amount(30)}")
                Text("За 365 дней · ${rate.amount(365)}")
            } else if (raw.isNotEmpty()) Text("Введи сумму от 0,01 до 9 999 999,99.",color=MaterialTheme.colorScheme.error)
            Text("Оценка за полные сутки всех серий. При изменении суммы или валюты пересчитаем весь период без конвертации.",
                modifier=Modifier.padding(top=10.dp),fontSize=14.sp,lineHeight=19.sp,color=secondary)
            if(before!=null) TextButton(onClick={apply(null)}) { Text("Отключить расчёт") }
        }
    },confirmButton={TextButton(enabled=rate!=null,onClick={apply(rate)}) { Text("Сохранить") }},
        dismissButton={TextButton(onClick=cancel) { Text("Отмена") }})
}

@Composable
private fun Celebration(h:Habit,target:Int,close:()->Unit) {
    val t=remember { Animatable(0f) }
    val tone=h.tint
    val tap=pulse()
    val speed=LocalAppearance.current.speed
    LaunchedEffect(Unit) {
        tap()
        t.animateTo(1f,tween(speed.duration(960),easing=LinearEasing))
    }
    AlertDialog(onDismissRequest=close,icon={
        Box(Modifier.size(132.dp),contentAlignment=Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val p=t.value
                val radius=size.minDimension/2
                drawCircle(tone.copy(.14f),radius*minOf(.72f,p*1.6f))
                repeat(16) { i ->
                    val phase=(p*1.3f-.12f*(i%3)).coerceIn(0f,1f)
                    val angle=i*PI/8
                    val distance=radius*(.37f+.6f*phase)
                    val at=center+Offset(cos(angle).toFloat(),sin(angle).toFloat())*distance
                    drawCircle(tone.copy(alpha=1-phase),radius*.052f,at)
                }
            }
            Box(Modifier.graphicsLayer {
                val p=(t.value*1.9f).coerceAtMost(1f)
                val size=1-(1-p).pow(2)*cos(6*p)
                scaleX=size;scaleY=size
                rotationZ=-17f*(1-p)
            }) { Glyph(Mark.Cup,56.dp,tone) }
        }
    },title={Text("Цель достигнута!",textAlign=TextAlign.Center)},text={
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
            Text(h.label,fontSize=17.sp,textAlign=TextAlign.Center)
            Text(daysText(target.toLong()),fontSize=26.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold)
            Text("Серия продолжается",color=secondary)
        }
    },confirmButton={TextButton(onClick=close) { Text("Продолжить") }})
}
