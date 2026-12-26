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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable
fun WidgetSettings(prefs: Prefs) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Option(Mark.Widget,"Виджеты", action={ open=true })
    if (!open) return
    val widgets = remember {
        val manager=AppWidgetManager.getInstance(context)
        listOf(Wide::class.java,Square::class.java).flatMap { type ->
            manager.getAppWidgetIds(ComponentName(context,type)).map {
                it to if (type==Wide::class.java) "4×2" else "2×2"
            }
        }
    }
    AlertDialog(onDismissRequest={ open=false },title={ Text("Виджеты") },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (widgets.isEmpty()) Text("Добавь виджет PureHUB на рабочий стол. Здесь можно будет изменить его фон и выбрать до трёх привычек.")
            widgets.forEachIndexed { i,(id,format) ->
                if (i>0) Rule()
                val names=prefs.rows(id).joinToString(", ") { it.settingName }
                TextButton(onClick={
                    open=false
                    context.startActivity(Intent(context,MainActivity::class.java)
                        .setAction(CONFIGURE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id))
                }) { Text("№${i+1} · $format   $names",Modifier.fillMaxWidth()) }
            }
        }
    },confirmButton={ TextButton(onClick={open=false}) { Text("Закрыть") } })
}

@Composable
private fun Level(label: String, value: Int, change: (Int)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=16.sp)
        Text("$value%",color=accent,fontSize=16.sp)
    }
    Slider(value.toFloat(),{change(it.roundToInt())},valueRange=0f..100f,
        modifier=Modifier.semantics { contentDescription=label })
}

@Composable
fun WidgetSetup(prefs: Prefs, widgetId: Int, configureHabits: () -> Unit, save: (List<String>, WidgetLook) -> Unit) {
    val context=LocalContext.current
    val wide=remember(widgetId) {
        AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className==Wide::class.java.name
    }
    WidgetEditor(prefs,widgetId,wide,configureHabits,save)
}

@Composable
fun WidgetEditor(prefs: Prefs, widgetId: Int, wide: Boolean, configureHabits: () -> Unit,
                 save: (List<String>,WidgetLook) -> Unit) {
    val app=LocalContext.current.applicationContext as HubApp
    val scope=rememberCoroutineScope()
    val base=prefs.looks[widgetId] ?: WidgetLook()
    var selected by rememberSaveable(widgetId) {
        mutableStateOf<List<String>>(ArrayList(prefs.rows(widgetId).map { it.id }.ifEmpty { prefs.active.take(3).map { it.id } }))
    }
    val active = prefs.active.map { it.id }
    LaunchedEffect(active) {
        selected = ArrayList(selected.filter { it in active }.ifEmpty { active.take(3) })
    }
    var frost by rememberSaveable(widgetId) { mutableIntStateOf(base.frost) }
    var photo by rememberSaveable(widgetId) { mutableStateOf(base.photo) }
    var blur by rememberSaveable(widgetId) { mutableIntStateOf(base.blur) }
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
    val look=WidgetLook(frost,photo,blur)
    val background by produceState<android.graphics.Bitmap?>(null,look,wide) {
        value=withContext(Dispatchers.Default) { WidgetGlass.render(look,wide) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=16.dp)) {
        TopBar()
        Heading(if(wide) "Виджет 4×2" else "Виджет 2×2")
        if (prefs.active.isEmpty()) {
            Text("Чтобы добавить виджет, включи хотя бы один счётчик.")
            Primary("Выбрать счётчик", action=configureHabits)
            return@Column
        }
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff283f6a),
            Color(0xffb7c9de),Color(0xffd3a58b))),RoundedCornerShape(24.dp)).padding(12.dp),
            contentAlignment=Alignment.Center) {
            val backdrop=background
            val size=if (wide) Modifier.fillMaxWidth().aspectRatio(2f) else Modifier.size(158.dp)
            if (selected.isNotEmpty() && backdrop!=null) {
                AndroidView(factory={ FrameLayout(it) },modifier=size,update={ container ->
                    val state=prefs.configure(widgetId,selected,look)
                    val view=app.widgetViews(state,widgetId,wide,app.clock.instant(),backdrop)
                    container.removeAllViews()
                    container.addView(view.apply(container.context,container))
                })
            } else Box(size,contentAlignment=Alignment.Center) {
                if (selected.isEmpty()) Text("Выбери счётчик",color=Color.Black)
            }
        }
        Section("Привычки · ${selected.size} из 3")
        Panel {
            prefs.active.forEachIndexed { i,habit ->
                if (i>0) Rule()
                Option(habit.mark,habit.label,checked=habit.id in selected,
                    enabled=habit.id in selected || selected.size<3, toggle={ on ->
                    selected=ArrayList(if(on) selected+habit.id else selected-habit.id)
                })
            }
        }
        if (prefs.active.size>3 && selected.size==3) Text("Чтобы заменить строку, сначала отключи один счётчик.",
            modifier=Modifier.padding(8.dp),color=secondary,fontSize=14.sp)
        if (prefs.active.size<3) TextButton(onClick=configureHabits) { Text("Включить другие привычки") }
        Section("Фон виджета")
        Panel {
            Column(Modifier.padding(horizontal=16.dp)) {
                Level("Матовость стекла",frost) { frost=it }
                if (photo!=null) Level("Размытие фото",blur) { blur=it }
            }
            Rule()
            Option(Mark.Widget,if(photo==null) "Выбрать фото" else "Заменить фото",
                enabled=!busy,action={ if(!busy) choose.launch(arrayOf("image/*")) })
            if (photo!=null) TextButton(enabled=!busy,onClick={photo=null}) { Text("Вернуть стекло") }
        }
        if (error) Text("Не удалось открыть фото. Выбери другое изображение.", color=MaterialTheme.colorScheme.error)
        Text(if (photo==null) "Для размытия выбери фото, например свои обои. Без фото регулируется прозрачность подложки."
             else "Виджет сохраняет уменьшенный фрагмент фото на этом устройстве.",
             color=secondary,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(8.dp))
        Primary("Сохранить",selected.size in 1..3 && !busy) { busy=true; save(selected.toList(),look) }
    }
}
