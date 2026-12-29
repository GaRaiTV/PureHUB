package local.purehub.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.Clock
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class LayoutDraft(val look:Appearance,val order:List<String>,val styles:Map<String,CounterStyle>) {
    constructor(prefs:Prefs):this(prefs.appearance,prefs.active.map { it.id },prefs.active.associate { it.id to it.style })
    fun applyTo(p:Prefs):Prefs {
        val ordered=p.reorder(order)
        return ordered.copy(appearance=look,habits=ordered.habits.map { h ->
            styles[h.id]?.let { h.copy(style=it) } ?: h
        })
    }
}

@Composable
fun Personalize(prefs: Prefs, clock: Clock, save: Save, preview:(Appearance?)->Unit, back: () -> Unit) {
    val initial=remember { LayoutDraft(prefs) }
    var layout by draft(initial)
    val look=layout.look
    val active=remember(prefs,layout) { layout.applyTo(prefs).active }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val habit=active.find { it.id==editing }
    val scroll=rememberScrollState()
    DisposableEffect(Unit) { onDispose { preview(null) } }
    SideEffect { preview(look) }
    val dirty=layout!=initial
    val leave=guardedBack(dirty,back)
    fun change(f:(Appearance)->Appearance) { layout=layout.copy(look=f(layout.look)) }
    TopBar(back=leave)
    FormViewport(actions={
        EditActions(dirty,back) {
            val result=layout
            save { result.applyTo(it) }
            back()
        }
    }) { space ->
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom=space+8.dp)) {
            Heading(loc("Персонализация","Personalisation","Kişiselleştirme"))
            if (active.isNotEmpty()) {
                Section(loc("Счётчики","Counters","Sayaçlar"))
                CounterList(active,{ editing=if(editing==it) null else it },{ order -> layout=layout.copy(order=order) })
                if(habit!=null) key(habit.id) {
                    StyleChoices(habit,clock) { style ->
                        layout=layout.copy(styles=layout.styles+(habit.id to style))
                    }
                } else {
                    Text(loc("Нажми на имя для настройки кольца. Потяни за полоски, чтобы изменить порядок.",
                        "Tap a name to style its ring. Drag the handle to reorder.",
                        "Halkayı düzenlemek için ada dokun. Sırayı değiştirmek için çizgileri sürükle."),
                        Modifier.padding(8.dp),fontSize=14.sp,lineHeight=19.sp,color=secondary)
                }
            }
            DesignControls(look,::change)
            Section(loc("Главная","Home","Ana sayfa"))
            Panel {
                Option(Mark.Target,loc("Личная цель","Personal goal","Kişisel hedef"),checked=look.showGoal,
                    toggle={ on -> change { it.copy(showGoal=on) } })
                Rule()
                Option(Mark.Wallet,loc("Экономия","Savings","Tasarruf"),checked=look.showSavings,
                    toggle={ on -> change { it.copy(showSavings=on) } })
                Rule()
                Option(Mark.Sun,loc("Фразы дня","Daily messages","Günün sözleri"),checked=look.motivation,
                    toggle={ on -> change { it.copy(motivation=on) } })
            }
            Section(loc("Скорость анимации","Animation speed","Animasyon hızı"))
            Segments(Speed.entries,look.speed,{ it.label }) { speed -> change { it.copy(speed=speed) } }
        }
    }
}

@Composable
private fun DesignControls(look:Appearance,change:((Appearance)->Appearance)->Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    val tap=pulse()
    Section(loc("Стиль интерфейса","Interface style","Arayüz stili"))
    Segments(listOf(false,true),look.glass,{
        if(it) loc("Жидкое стекло","Liquid glass","Sıvı cam") else loc("Классика","Classic","Klasik")
    }) { glass -> change { it.switchStyle(glass) } }
    Spacer(Modifier.height(12.dp))
    Panel {
        if(look.glass) {
            Column(Modifier.padding(horizontal=12.dp,vertical=6.dp)) {
                Text(loc("Оттенок · ","Tint · ","Renk · ")+(look.neutral?.label ?: look.tint.label),
                    fontSize=16.sp,modifier=Modifier.padding(vertical=8.dp))
                ColorChoices(RingTone.entries,look.tint.takeIf { look.neutral==null },{ it.label },{ it.tint }) { tint ->
                    change { it.selectShade(tint) }
                }
                ColorChoices(Neutral.entries,look.neutral,{ it.label },{ Color(it.argb) }) { tint ->
                    change { it.selectShade(neutralColor=tint) }
                }
            }
            Rule()
            val state=if(expanded) loc("Развернуто","Expanded","Açık") else loc("Свернуто","Collapsed","Kapalı")
            Row(Modifier.fillMaxWidth().semantics { stateDescription=state }
                .clickable(role=Role.Button) { tap(); expanded=!expanded }
                .heightIn(min=51.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Gear,23.dp)
                Spacer(Modifier.width(14.dp))
                Text(loc("Тонкая настройка","Fine tuning","İnce ayarlar"),Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Medium)
                Box(Modifier.rotate(if(expanded) -90f else 90f)) { Glyph(Mark.Right,18.dp) }
            }
        }
        androidx.compose.animation.AnimatedVisibility(!look.glass || expanded) {
            Column(Modifier.padding(horizontal=14.dp,vertical=6.dp)) {
                if(look.glass) {
                    SliderLevel(loc("Прозрачность стекла","Glass transparency","Cam saydamlığı"),look.glassTransparency) { value ->
                        change { it.copy(glassTransparency=value) }
                    }
                    if (!look.reducedEffects) {
                        SliderLevel(loc("Блики","Highlights","Parlaklık"),look.shine) { value -> change { it.copy(shine=value) } }
                        if(android.os.Build.VERSION.SDK_INT>=31) {
                            SliderLevel(loc("Размытие под панелью","Blur behind bar","Çubuk arkasında bulanıklık"),look.frost) { value ->
                                change { it.copy(frost=value) }
                            }
                        }
                    }
                }
                SliderLevel(loc("Прозрачность панели","Bar transparency","Çubuk saydamlığı"),look.transparency) { value ->
                    change { it.copy(transparency=value) }
                }
                if(look.glass) TextButton(onClick={change { it.restoreShade() }},enabled=look.currentGlass!=look.preset) {
                    Text(loc("Сбросить настройки оттенка","Reset this tint","Bu rengi sıfırla"))
                }
            }
        }
        if(look.glass) {
            Rule()
            Option(Mark.Bolt,loc("Упростить эффекты","Reduce effects","Efektleri azalt"),checked=look.reducedEffects,
                toggle={ reduce -> change { it.copy(reducedEffects=reduce) } })
            if(look.reducedEffects) Text(loc("Размытие, свечение и блики отключены.",
                "Blur, glow and highlights are off.","Bulanıklık, ışıma ve yansımalar kapalı."),
                Modifier.padding(start=12.dp,end=12.dp,bottom=12.dp),fontSize=14.sp,lineHeight=19.sp,color=secondary)
        }
    }
    val resetLabel=loc("Сбросить оформление","Reset appearance","Görünümü sıfırla")
    if(look!=look.resetDesign()) TextButton(onClick={reset=true}) { Text(resetLabel) }
    if(reset) AlertDialog(onDismissRequest={reset=false},title={Text(resetLabel)},
        text={Text(loc("Вернём классический стиль, стандартные оттенки и скорость анимации. Счётчики и карточки на главной сохранятся.",
            "Restore Classic, default tints and animation speed. Counters and home cards will stay as they are.",
            "Klasik stil, renkler ve animasyon hızı varsayılana döner. Sayaçlar ve ana sayfa kartları korunur."))},
        dismissButton={TextButton(onClick={reset=false}) { Text(loc("Отмена","Cancel","İptal")) }},
        confirmButton={TextButton(onClick={change { it.resetDesign() }; reset=false;expanded=false}) { Text(loc("Сбросить","Reset","Sıfırla")) }})
}

@Composable
private fun CounterList(active: List<Habit>, edit: (String)->Unit, commit: (List<String>)->Unit) {
    val items=active.associateBy { it.id }
    val ids=active.map { it.id }
    val size=60.dp
    val step=with(LocalDensity.current) { size.toPx() }
    var order by remember(ids) { mutableStateOf(ids) }
    var dragging by remember(ids) { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val tap=pulse()
    val tint=accent
    fun move(id: String, target: Int) {
        order=order.toMutableList().apply { remove(id); add(target,id) }
        tap()
    }
    Panel {
        order.forEachIndexed { i,id -> key(id) {
            val h=items.getValue(id)
            val held=dragging==id
            Row(Modifier.fillMaxWidth().height(size).zIndex(if(held) 1f else 0f)
                .offset { IntOffset(0,if(held) offset.roundToInt() else 0) }
                .background(if (held) tint.copy(.16f) else Color.Transparent),
                verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Button) { tap(); edit(id) }
                    .padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Glyph(h.mark,24.dp,h.tint)
                    Spacer(Modifier.width(14.dp))
                    Text(h.label,Modifier.weight(1f),fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    Glyph(Mark.Right,17.dp,secondary)
                }
                if (ids.size>1) {
                    Box(Modifier.width(54.dp).fillMaxHeight()
                        .semantics {
                            contentDescription=loc("Порядок · ","Order · ","Sıra · ")+h.label
                            stateDescription=loc("${i+1} из ${ids.size}","${i+1} of ${ids.size}","${i+1} / ${ids.size}")
                            customActions=buildList {
                                if(i>0) add(CustomAccessibilityAction(loc("Выше","Move up","Yukarı")) { move(id,i-1); commit(order); true })
                                if(i<ids.lastIndex) add(CustomAccessibilityAction(loc("Ниже","Move down","Aşağı")) { move(id,i+1); commit(order); true })
                            }
                        }.pointerInput(ids,step) {
                            detectVerticalDragGestures(
                                onDragStart={ dragging=id; offset=0f },
                                onDragCancel={ dragging=null; order=ids; offset=0f },
                                onDragEnd={
                                    dragging=null
                                    offset=0f
                                    if (order!=ids) commit(order)
                                }
                            ) { change,dy ->
                                change.consume()
                                val index=order.indexOf(id)
                                val y=(index*step+offset+dy).coerceIn(0f,step*ids.lastIndex)
                                val target=(y/step).roundToInt()
                                if(target!=index) move(id,target)
                                offset=y-target*step
                            }
                        },contentAlignment=Alignment.Center) { Glyph(Mark.Grip,23.dp,secondary) }
                }
            }
        } }
    }
}

@Composable
fun StyleChoices(habit:Habit, clock:Clock, change:(CounterStyle)->Unit) {
    val tap=pulse()
    val style=habit.style
    val sample=remember { clock.instant() }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) { Ring(habit,sample,preview=true) }
    Section(loc("Значок · ","Icon · ","Simge · ")+style.symbol.label)
    Panel {
        Column(Modifier.fillMaxWidth().padding(6.dp).selectableGroup()) {
            Symbol.entries.drop(1).chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { item ->
                        val picked=item==style.symbol
                        Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                            .background(if(picked) accent.copy(.14f) else Color.Transparent)
                            .selectable(picked,role=Role.RadioButton) {
                                tap()
                                change(style.copy(symbol=if(picked) Symbol.Default else item))
                            }.semantics { contentDescription=item.label },contentAlignment=Alignment.Center) {
                            Glyph(Mark.valueOf(item.name),24.dp,if(picked) accent else ink)
                        }
                    }
                }
            }
        }
    }
    Section(loc("Цвет · ","Colour · ","Renk · ")+style.tone.label)
    ColorChoices(RingTone.entries,style.tone,{ it.label },{ it.tint }) { change(style.copy(tone=it)) }
    Section(loc("Толщина кольца","Ring thickness","Halka kalınlığı"))
    Segments(Weight.entries,style.weight,{ it.label }) { change(style.copy(weight=it)) }
    TextButton(onClick={ change(CounterStyle()) }) {
        Text(loc("Вернуть стандартный вид","Restore defaults","Varsayılana dön"))
    }
}

@Composable
fun <T> ColorChoices(values: List<T>, current: T?, label: (T)->String,
                     color: @Composable (T)->Color, choose: (T)->Unit) {
    val tap=pulse()
    Row(Modifier.fillMaxWidth().selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
        values.forEach { item ->
            val selected=item==current
            Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                .selectable(selected,role=Role.RadioButton) { if(!selected) { tap(); choose(item) } }
                .semantics { contentDescription=label(item) },contentAlignment=Alignment.Center) {
                Box(Modifier.size(40.dp).then(if (selected) Modifier.border(2.dp,ink,CircleShape) else Modifier)
                    .padding(5.dp).background(color(item),CircleShape).border(.6.dp,ink.copy(.17f),CircleShape))
            }
        }
    }
}

@Composable
fun <T> Segments(values: List<T>, current: T, label: (T)->String, choose: (T)->Unit) {
    val tap=pulse()
    val flow=flowPill(values.indexOf(current).coerceAtLeast(0),values.size)
    val tint=accent
    Row(Modifier.fillMaxWidth().padding(top=7.dp).panelMaterial(CircleShape).padding(3.dp)
        .drawBehind { flow.draw(this,tint) }.selectableGroup()) {
        values.forEach { item ->
            val selected=item==current
            Box(Modifier.weight(1f).heightIn(min=42.dp).clip(CircleShape)
                .selectable(selected,role=Role.RadioButton) { if(!selected) { tap(); choose(item) } },contentAlignment=Alignment.Center) {
                Text(label(item),fontSize=15.sp,lineHeight=18.sp,textAlign=TextAlign.Center,
                    color=if(selected) MaterialTheme.colorScheme.onPrimary else ink)
            }
        }
    }
}

@Composable
fun SliderLevel(label: String, value: Int, range: ClosedFloatingPointRange<Float> = 0f..100f,
                finished: (()->Unit)? = null, unit:String="%", change: (Int)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=16.sp)
        Text("$value$unit",color=accent,fontSize=16.sp)
    }
    Slider(value.toFloat(),{ change(it.roundToInt()) },valueRange=range,onValueChangeFinished=finished,
        modifier=Modifier.semantics { contentDescription=label })
}
