package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import androidx.compose.ui.text.font.FontWeight

@Composable
fun WidgetSettings(prefs: Prefs) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Option(Mark.Widget,"Виджеты", action={ open=true })
    if (!open) return
    val widgets = remember {
        val manager=AppWidgetManager.getInstance(context)
        widgetTypes.flatMap { (type,format) ->
            manager.getAppWidgetIds(ComponentName(context,type)).map {
                it to format
            }
        }
    }
    AlertDialog(onDismissRequest={ open=false },title={ Text("Виджеты") },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (widgets.isEmpty()) {
                Text("Зажми пустое место на рабочем столе и выбери «Виджеты» → PureHUB. После добавления виджет появится здесь.")
                Spacer(Modifier.height(12.dp))
                listOf("1×1 · Только число", "2×1 · Название и дни", "2×2 · До трёх строк", "2×2 · Кольцо прогресса",
                    "4×1 · Одна строка", "4×2 · До трёх строк с датами", "4×3 · До пяти строк", "4×2 · Обратный таймер").forEach {
                    Text(it,Modifier.padding(vertical=4.dp),fontSize=15.sp)
                }
            }
            widgets.forEachIndexed { i,(id,format) ->
                if (i>0) Rule()
                val names=if (format==WidgetFormat.Timer) prefs.countdown?.title.orEmpty() else prefs.rows(id).joinToString(", ") { it.settingName }
                TextButton(onClick={
                    open=false
                    context.startActivity(Intent(context,MainActivity::class.java)
                        .setAction(CONFIGURE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id))
                }) { Text("№${i+1} · ${format.label}   $names",Modifier.fillMaxWidth()) }
            }
        }
    },confirmButton={ TextButton(onClick={open=false}) { Text("Закрыть") } })
}

@Composable
fun WidgetSetup(prefs: Prefs, widgetId: Int, configureHabits: () -> Unit, save: (List<String>, WidgetLook) -> Unit) {
    val context=LocalContext.current
    val format=remember(widgetId) {
        val name=AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className
        widgetTypes.entries.firstOrNull { it.key.name==name }?.value ?: WidgetFormat.Square
    }
    WidgetEditor(prefs,widgetId,format,configureHabits,save)
}

@Composable
fun WidgetEditor(prefs: Prefs, widgetId: Int, wide: Boolean, configureHabits: () -> Unit,
                 save: (List<String>,WidgetLook) -> Unit) =
    WidgetEditor(prefs,widgetId,if(wide) WidgetFormat.Wide else WidgetFormat.Square,configureHabits,save)

@Composable
fun WidgetEditor(prefs: Prefs, widgetId: Int, format: WidgetFormat, configureHabits: () -> Unit,
                 save: (List<String>,WidgetLook) -> Unit) {
    val wide=format.wide
    val limit=format.slots
    val timer=format==WidgetFormat.Timer
    val app=LocalContext.current.applicationContext as HubApp
    val scope=rememberCoroutineScope()
    val base=prefs.looks[widgetId] ?: WidgetLook()
    var selected by rememberSaveable(widgetId) {
        mutableStateOf<List<String>>(ArrayList(prefs.widgets[widgetId].orEmpty().filter { id -> prefs.active.any { it.id==id } }
            .ifEmpty { prefs.active.map { it.id } }.take(limit)))
    }
    val active = prefs.active.map { it.id }
    LaunchedEffect(active) {
        selected = ArrayList(selected.filter { it in active }.ifEmpty { active.take(limit) })
    }
    var frost by rememberSaveable(widgetId) { mutableIntStateOf(base.frost) }
    var photo by rememberSaveable(widgetId) { mutableStateOf(base.photo) }
    var blur by rememberSaveable(widgetId) { mutableIntStateOf(base.blur) }
    var text by rememberSaveable(widgetId) { mutableStateOf(base.text) }
    var number by rememberSaveable(widgetId) { mutableIntStateOf(base.number) }
    var transparency by rememberSaveable(widgetId) { mutableIntStateOf(base.transparency) }
    var corners by rememberSaveable(widgetId) { mutableIntStateOf(base.corners) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri!=null) scope.launch {
            busy=true
            error=false
            try { photo=withContext(Dispatchers.IO) { WidgetGlass.read(app,uri,wide) } }
            catch(e: CancellationException) { throw e }
            catch(_: Exception) { error=true }
            finally { busy=false }
        }
    }
    val look=WidgetLook(frost,photo,blur,format,text,number,transparency,corners)
    val background by produceState<android.graphics.Bitmap?>(null,look.copy(number=100),wide) {
        value=withContext(Dispatchers.Default) { WidgetGlass.render(look,wide) }
    }
    val compact=LocalConfiguration.current.screenHeightDp<620
    val scroll=rememberScrollState()
    Column(Modifier.fillMaxSize().then(if(compact) Modifier.verticalScroll(scroll) else Modifier)) {
        TopBar()
        Text("Виджет ${format.label}",fontWeight=FontWeight.Bold,fontSize=25.sp,lineHeight=29.sp,
            modifier=Modifier.padding(start=5.dp,bottom=10.dp))
        if (!timer && prefs.active.isEmpty()) {
            Text("Чтобы добавить виджет, включи хотя бы один счётчик.")
            Primary("Выбрать счётчик", action=configureHabits)
            return@Column
        }
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff283f6a),
            Color(0xffb7c9de),Color(0xffd3a58b))),RoundedCornerShape(24.dp)).padding(12.dp),
            contentAlignment=Alignment.Center) {
            val backdrop=background
            val width=when(format) {
                WidgetFormat.Tiny -> 78.dp
                WidgetFormat.Square,WidgetFormat.Ring -> 163.dp
                WidgetFormat.Pair -> 168.dp
                WidgetFormat.Large -> 286.dp
                else -> 348.dp
            }
            val size=Modifier.widthIn(max=width).fillMaxWidth().aspectRatio(format.ratio)
            if ((timer || selected.isNotEmpty()) && backdrop!=null) {
                AndroidView(factory={ FrameLayout(it) },modifier=size,update={ container ->
                    val state=prefs.configure(widgetId,selected,look)
                    val view=app.widgetViews(state,widgetId,format,app.clock.instant(),backdrop)
                    container.removeAllViews()
                    container.addView(view.apply(container.context,container))
                })
            } else Box(size,contentAlignment=Alignment.Center) {
                if (!timer && selected.isEmpty()) Text("Выбери счётчик",color=Color.Black)
            }
        }
        Column(if(compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)) {
            if (timer) {
                Text(if (prefs.countdown==null) "После сохранения нажми на виджет, чтобы создать таймер."
                    else "Android обновляет виджет периодически. Нажми на него для точного отсчёта.",
                    modifier=Modifier.padding(8.dp),color=secondary,fontSize=14.sp,lineHeight=19.sp)
            } else {
                Section(if(limit==1) "Выбери счётчик" else "Привычки · ${selected.size} из $limit")
                Panel {
                    prefs.active.forEachIndexed { i,habit ->
                        if (i>0) Rule()
                        if (limit==1) {
                            Row(Modifier.fillMaxWidth().heightIn(min=51.dp).clickable {
                                selected=arrayListOf(habit.id)
                            }.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Glyph(habit.mark,23.dp,habit.tint)
                                Text(habit.label,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=17.sp)
                                RadioButton(habit.id in selected,onClick=null)
                            }
                        } else Option(habit.mark,habit.label,checked=habit.id in selected,
                            enabled=habit.id in selected || selected.size<limit, toggle={ on ->
                            selected=ArrayList(if(on) selected+habit.id else selected-habit.id)
                        })
                    }
                }
                if (limit>1 && prefs.active.size>limit && selected.size==limit) Text("Чтобы заменить строку, сначала отключи один счётчик.",
                    modifier=Modifier.padding(8.dp),color=secondary,fontSize=14.sp)
                if (prefs.active.size<MAX_COUNTERS) TextButton(onClick=configureHabits) { Text("Включить другие привычки") }
            }
            Section("Текст · ${text.label}")
            Panel {
                Column(Modifier.padding(horizontal=12.dp,vertical=6.dp)) {
                    ColorChoices(WidgetInk.entries,text,{ it.label },{ Color(it.argb) }) { text=it }
                    SliderLevel("Размер цифр",number,65f..130f) { number=it }
                }
            }
            Section("Фон виджета")
            Panel {
                Column(Modifier.padding(horizontal=16.dp)) {
                    SliderLevel("Матовость стекла",frost) { frost=it }
                    SliderLevel("Прозрачность фона",transparency) { transparency=it }
                    SliderLevel("Скругление углов",corners) { corners=it }
                    if (photo!=null) SliderLevel("Размытие фото",blur) { blur=it }
                }
                Rule()
                Option(Mark.Widget,if(photo==null) "Выбрать фото" else "Заменить фото",
                    enabled=!busy,action={ if(!busy) choose.launch(arrayOf("image/*")) })
                if (photo!=null) TextButton(enabled=!busy,onClick={photo=null}) { Text("Вернуть стекло") }
            }
            if (error) Text("Не удалось открыть фото. Выбери другое изображение.", color=MaterialTheme.colorScheme.error)
            Text(if (photo==null) "Для размытия выбери фото, например свои обои. Прозрачность и углы можно менять и без фото."
                 else "Виджет сохраняет уменьшенный фрагмент фото на этом устройстве.",
                 color=secondary,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(8.dp))
        }
        Primary("Сохранить",(timer || selected.size in 1..limit) && !busy) { busy=true; save(selected.toList(),look) }
    }
}
