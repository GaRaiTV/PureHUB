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
import kotlin.math.roundToInt

@Composable
fun Personalize(prefs: Prefs, clock: Clock, save: Save, back: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val habit=prefs.active.find { it.id==editing }
    val scroll=rememberScrollState()
    if (habit!=null) {
        BackHandler { editing=null }
        StyleEditor(habit,clock,{ editing=null }) { style ->
            save { state ->
                state.habits.find { it.id==habit.id }?.let { state.update(it.copy(style=style)) } ?: state
            }
            editing=null
        }
        return
    }
    val look=prefs.appearance
    var transparency by remember(look.transparency) { mutableIntStateOf(look.transparency) }
    TopBar(back=back)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom=20.dp)) {
        Heading(loc("Персонализация","Personalisation","Kişiselleştirme"))
        if (prefs.active.isNotEmpty()) {
            Section(loc("Счётчики","Counters","Sayaçlar"))
            CounterList(prefs.active,{ editing=it },{ order -> save { it.reorder(order) } })
            Text(if(prefs.active.size>1) loc("Нажми на название, чтобы оформить кольцо. Потяни за три полоски справа, чтобы поменять порядок.","Tap a name to style its ring. Drag the handle on the right to reorder.","Halkayı düzenlemek için ada dokun. Sırayı değiştirmek için sağdaki üç çizgiyi sürükle.")
                else loc("Нажми на название, чтобы выбрать цвет, толщину кольца и значок.","Tap a name to choose the colour, ring thickness and icon.","Renk, halka kalınlığı ve simge için ada dokun."),
                Modifier.padding(8.dp),fontSize=14.sp,lineHeight=19.sp,color=secondary)
        } else Text(loc("Включи счётчик в настройках, чтобы изменить его оформление.","Enable a counter in Settings to personalise it.","Görünümü değiştirmek için ayarlardan bir sayaç aç."),color=secondary)
        DesignControls(look,save)
        Section(loc("Главная","Home","Ana sayfa"))
        Panel {
            Option(Mark.Sun,loc("Фразы дня","Daily messages","Günün sözleri"),checked=look.motivation,toggle={ show ->
                save { it.copy(appearance=it.appearance.copy(motivation=show)) }
            })
            Rule()
            Column(Modifier.padding(horizontal=15.dp,vertical=12.dp)) {
                Text(loc("Скорость анимации","Animation speed","Animasyon hızı"),fontSize=17.sp,fontWeight=FontWeight.Medium)
                Segments(Speed.entries,look.speed,{ it.label }) { speed ->
                    save { it.copy(appearance=it.appearance.copy(speed=speed)) }
                }
            }
        }
        Section(loc("Нижняя панель","Bottom bar","Alt çubuk"))
        Panel {
            Column(Modifier.padding(horizontal=15.dp,vertical=6.dp)) {
                SliderLevel(loc("Прозрачность панели","Bar transparency","Çubuk saydamlığı"),transparency,finished={
                    val value=transparency
                    save { it.copy(appearance=it.appearance.copy(transparency=value)) }
                }) { transparency=it }
            }
        }
        CompositionLocalProvider(LocalAppearance provides look.copy(transparency=transparency)) {
            Box(Modifier.padding(top=12.dp).clearAndSetSemantics { contentDescription=loc("Образец нижней панели","Bottom bar preview","Alt çubuk önizlemesi") }) {
                Dock(Tab.Home,{},preview=true)
            }
        }
    }
}

@Composable
private fun DesignControls(look:Appearance,save:Save) {
    fun apply(change:(Appearance)->Appearance) {
        save { it.copy(appearance=change(it.appearance)) }
    }
    var frost by remember(look.frost) { mutableIntStateOf(look.frost) }
    var shine by remember(look.shine) { mutableIntStateOf(look.shine) }
    Section(loc("Стиль интерфейса","Interface style","Arayüz stili"))
    Segments(listOf(false,true),look.glass,{
        if(it) loc("Жидкое стекло","Liquid glass","Sıvı cam") else loc("Классика","Classic","Klasik")
    }) { glass -> apply { it.copy(glass=glass,reducedEffects=glass && it.reducedEffects) } }
    if (look.glass) {
        Spacer(Modifier.height(12.dp))
        Panel {
            Column(Modifier.padding(horizontal=15.dp,vertical=6.dp)) {
                Text(loc("Оттенок · ","Tint · ","Renk · ")+look.tint.label,
                    fontSize=16.sp,modifier=Modifier.padding(vertical=8.dp))
                ColorChoices(RingTone.entries,look.tint,{ it.label },{ it.tint }) { tint ->
                    apply { it.copy(tint=tint) }
                }
                if (!look.reducedEffects) {
                    SliderLevel(loc("Блики","Highlights","Parlaklık"),shine,finished={
                        val value=shine
                        apply { it.copy(shine=value) }
                    }) { shine=it }
                    if(android.os.Build.VERSION.SDK_INT>=31) {
                        SliderLevel(loc("Размытие под панелью","Blur behind bar","Çubuk arkasında bulanıklık"),frost,finished={
                            val value=frost
                            apply { it.copy(frost=value) }
                        }) { frost=it }
                    }
                }
            }
            Rule()
            Option(Mark.Bolt,loc("Упростить эффекты","Reduce effects","Efektleri azalt"),checked=look.reducedEffects,
                toggle={ reduce -> apply { it.copy(reducedEffects=reduce) } })
        }
        Text(loc("В упрощённом режиме отключаются размытие, свечение и блики.",
            "Reduced effects turns off blur, glow and highlights.",
            "Bu modda bulanıklık, ışıma ve yansımalar kapanır."),
            Modifier.padding(8.dp),fontSize=14.sp,lineHeight=19.sp,color=secondary)
    }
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
                Row(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Button) { edit(id) }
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
                                onDragStart={ dragging=id; offset=0f; tap() },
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
private fun StyleEditor(habit: Habit, clock: Clock, cancel: ()->Unit, apply: (CounterStyle)->Unit) {
    var tone by rememberSaveable(habit.id) { mutableStateOf(habit.style.tone) }
    var symbol by rememberSaveable(habit.id) { mutableStateOf(habit.style.symbol) }
    var weight by rememberSaveable(habit.id) { mutableStateOf(habit.style.weight) }
    val draft=habit.copy(style=CounterStyle(tone,weight,symbol))
    val sample=remember { clock.instant() }
    TopBar(back=cancel)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Heading(loc("Вид счётчика","Counter style","Sayaç görünümü"))
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) { Ring(draft,sample,preview=true) }
            Section(loc("Цвет · ${tone.label}","Colour · ${tone.label}","Renk · ${tone.label}"))
            ColorChoices(RingTone.entries,tone,{ it.label },{ it.tint }) { tone=it }
            Section(loc("Толщина кольца","Ring thickness","Halka kalınlığı"))
            Segments(Weight.entries,weight,{ it.label }) { weight=it }
            Section(loc("Значок · ${symbol.label}","Icon · ${symbol.label}","Simge · ${symbol.label}"))
            Column(Modifier.selectableGroup()) {
                Symbol.entries.chunked(6).forEach { symbols ->
                    Row(Modifier.fillMaxWidth()) {
                        symbols.forEach { item ->
                            Box(Modifier.weight(1f).height(47.dp).clip(CircleShape)
                                .background(if (symbol==item) accent.copy(.14f) else Color.Transparent)
                                .selectable(symbol==item,role=Role.RadioButton) { symbol=item }
                                .semantics { contentDescription=item.label },contentAlignment=Alignment.Center) {
                                Glyph(habit.copy(style=habit.style.copy(symbol=item)).mark,24.dp,
                                    if(symbol==item) accent else ink)
                            }
                        }
                    }
                }
            }
            TextButton(onClick={ tone=RingTone.Lime; symbol=Symbol.Default; weight=Weight.Regular }) {
                Text(loc("Вернуть стандартный вид","Restore defaults","Varsayılana dön"))
            }
        }
        Primary(loc("Сохранить","Save","Kaydet")) { apply(draft.style) }
    }
}

@Composable
fun <T> ColorChoices(values: List<T>, current: T, label: (T)->String,
                     color: @Composable (T)->Color, choose: (T)->Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
        values.forEach { item ->
            val selected=item==current
            Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                .selectable(selected,role=Role.RadioButton) { choose(item) }
                .semantics { contentDescription=label(item) },contentAlignment=Alignment.Center) {
                Box(Modifier.size(40.dp).then(if (selected) Modifier.border(2.dp,ink,CircleShape) else Modifier)
                    .padding(5.dp).background(color(item),CircleShape).border(.6.dp,ink.copy(.17f),CircleShape))
            }
        }
    }
}

@Composable
private fun <T> Segments(values: List<T>, current: T, label: (T)->String, choose: (T)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=7.dp).clip(CircleShape).background(track).padding(3.dp).selectableGroup()) {
        values.forEach { item ->
            val selected=item==current
            Box(Modifier.weight(1f).heightIn(min=42.dp).clip(CircleShape)
                .background(if (selected) accent else Color.Transparent)
                .selectable(selected,role=Role.RadioButton) { choose(item) },contentAlignment=Alignment.Center) {
                Text(label(item),fontSize=15.sp,lineHeight=18.sp,textAlign=TextAlign.Center,
                    color=if(selected) MaterialTheme.colorScheme.onPrimary else ink)
            }
        }
    }
}

@Composable
fun SliderLevel(label: String, value: Int, range: ClosedFloatingPointRange<Float> = 0f..100f,
                finished: (()->Unit)? = null, change: (Int)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=16.sp)
        Text("$value%",color=accent,fontSize=16.sp)
    }
    Slider(value.toFloat(),{ change(it.roundToInt()) },valueRange=range,onValueChangeFinished=finished,
        modifier=Modifier.semantics { contentDescription=label })
}
