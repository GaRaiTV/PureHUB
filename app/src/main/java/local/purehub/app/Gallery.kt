package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.widget.FrameLayout
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import java.time.Instant

val WidgetFormat.caption get()=when(this) {
    WidgetFormat.Tiny -> loc("Только число","Number only","Yalnızca sayı")
    WidgetFormat.Pair -> loc("Название и дни","Name and days","Ad ve gün sayısı")
    WidgetFormat.Square -> loc("До трёх строк","Up to three rows","En fazla üç satır")
    WidgetFormat.Ring -> loc("Кольцо прогресса","Progress ring","İlerleme halkası")
    WidgetFormat.Strip -> loc("Одна строка","Single row","Tek satır")
    WidgetFormat.Wide -> loc("До трёх строк с датами","Up to three rows with dates","Tarihli üç satıra kadar")
    WidgetFormat.Large -> loc("До пяти строк","Up to five rows","En fazla beş satır")
    WidgetFormat.Quote -> loc("Цитата дня","Quote of the day","Günün sözü")
    WidgetFormat.Timer -> loc("Обратный таймер","Countdown","Geri sayım")
}

fun galleryExample(now:Instant):Prefs {
    val labels=listOf("alcohol","smoke","sugar","walk","coffee")
    val rows=labels.mapIndexed { index,id -> Habit(id,true,now.epochSecond-listOf(652,60,14,7,3)[index]*DAY-10*3600-18*60-2,
        style=when(id) {
            "smoke" -> CounterStyle(RingTone.Orange)
            "sugar" -> CounterStyle(RingTone.Pink)
            "walk" -> CounterStyle(RingTone.Sky,symbol=Symbol.Walk)
            "coffee" -> CounterStyle(RingTone.Violet,symbol=Symbol.Tea)
            else -> CounterStyle()
        },name=when(id) { "walk"->loc("Прогулки","Walks","Yürüyüş"); "coffee"->loc("Без кофе","No coffee","Kahvesiz");else->"" }) }
    return Prefs(ready=true,habits=rows,countdown=Countdown(loc("До отпуска","Until the holidays","Tatile kalan"),now.epochSecond-50*DAY,now.epochSecond+21*DAY+7200,"UTC"))
}

internal fun Prefs.sampleRows(f:WidgetFormat)=active.take(when(f) {
    WidgetFormat.Square,WidgetFormat.Wide -> 2
    else -> f.slots
}).map {it.id}

@Composable
fun WidgetGallery(prefs:Prefs,manage:()->Unit,close:()->Unit) {
    val context=LocalContext.current
    val manager=remember { AppWidgetManager.getInstance(context) }
    var placed by remember { mutableStateOf(emptyList<Pair<Int,WidgetFormat>>()) }
    var editing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<WidgetFormat?>(null) }
    var help by remember { mutableStateOf(false) }
    val time=remember { Instant.parse("2026-12-28T10:18:02Z") }
    val example=remember { galleryExample(time) }
    val owner=LocalLifecycleOwner.current
    LaunchedEffect(owner,manager) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            placed=withContext(Dispatchers.IO) {
                widgetTypes.flatMap { (type,f) ->
                    runCatching { manager.getAppWidgetIds(ComponentName(context,type)) }
                        .getOrDefault(intArrayOf()).map { it to f }
                }
            }
        }
    }
    val galleryScroll=rememberLazyListState()
    val formats=remember { widgetTypes.values.toList() }
    val previews=remember { Semaphore(1) }
    if(editing!=null) {
        Column(Modifier.fillMaxSize().padding(bottom=LocalDockOverlay.current)) {
            WidgetEditor(prefs,-1,editing!!,configureHabits=manage,dismiss={editing=null}) { ids,look ->
                if(runCatching {context.pinWidget(ids,look)}.getOrDefault(false)) editing=null else help=true
            }
        }
    } else {
    TopBar(back=close)
    LazyColumn(Modifier.fillMaxSize().testTag("gallery"),state=galleryScroll,
        contentPadding=PaddingValues(bottom=LocalDockOverlay.current+24.dp)) {
        item("intro") { Column {
        Heading(loc("Виджеты","Widgets","Widget’lar"))
        Section(loc("Все дизайны · 9","All designs · 9","Tüm tasarımlar · 9"))
        Text(loc("В примерах показаны условные данные. Нажми «Добавить», чтобы выбрать свои счётчики и оформление. Виджеты видны и при защите входа.","Previews use sample data. Tap Add to customise. Widgets remain visible with app lock.","Önizlemeler örnek veriler kullanır. Özelleştirmek için Ekle’ye dokun. Kilitliyken widget görünür."),
            color=secondary,fontSize=14.sp,modifier=Modifier.padding(7.dp))
        } }
        items(formats,key={it.name}) { f ->
            Column {
                Panel {
                    Column(Modifier.padding(12.dp)) {
                        Text(f.caption,fontSize=18.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(9.dp))
                        val font=LocalConfiguration.current.fontScale
                        val preview by produceState<android.widget.RemoteViews?>(null,f,font,language) {
                            // Construct bitmaps only for composed cells, at most one at a time.
                            val app=context.applicationContext
                            value=withContext(Dispatchers.Default) {
                                previews.withPermit {
                                    val look=newLook(f)
                                    val size=f.normalSize()
                                    val bg=WidgetImages.background(look,f.wide,size.width,size.height-if(look.showCaption) 20 else 0)
                                    app.widgetViews(example.configure(-1,example.sampleRows(f),look),-1,f,time,bg,size)
                                }
                            }
                        }
                        val width=when(f) {
                            WidgetFormat.Tiny -> 84.dp
                            WidgetFormat.Pair -> 184.dp
                            WidgetFormat.Ring,WidgetFormat.Square -> 160.dp
                            WidgetFormat.Large,WidgetFormat.Quote -> 280.dp
                            else -> 338.dp
                        }
                        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(
                            listOf(Color(0xff153875),Color(0xff358b9c),Color(0xffb7d6c8))),
                            RoundedCornerShape(17.dp)).padding(10.dp),contentAlignment=Alignment.Center) {
                            val frame=Modifier.widthIn(max=width).fillMaxWidth().aspectRatio(f.ratio)
                            val views=preview
                            if(views==null) Spacer(frame)
                            else key(views) {
                                AndroidView(factory={ c -> FrameLayout(c).apply { addView(views.apply(c,this)) } },
                                    modifier=frame.testTag("preview-"+f.name))
                            }
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(f.label.substringBefore(" ·"),Modifier.weight(1f),color=secondary,fontSize=16.sp)
                            TextButton(modifier=Modifier.testTag("add-"+f.name),onClick={
                                editing=f
                            }) {
                                Glyph(Mark.Plus,18.dp,accent)
                                Spacer(Modifier.width(6.dp))
                                Text(loc("Добавить","Add","Ekle"),fontSize=16.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        item("instances") { Column {
        if(placed.isNotEmpty()) {
            Section(loc("На рабочем столе","On the home screen","Ana ekranda"))
            Panel {
                placed.forEachIndexed { index,(id,format) ->
                    if(index>0) Rule()
                    val tap=pulse()
                    Row(Modifier.fillMaxWidth().clickable {
                        tap()
                        context.startActivity(Intent(context,MainActivity::class.java)
                            .setAction(CONFIGURE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id))
                    }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            Text("№${index+1} · ${format.label}",fontSize=17.sp)
                            if(format==WidgetFormat.Timer)
                                Text(prefs.countdown?.title.orEmpty(),color=secondary,fontSize=15.sp)
                            else prefs.rows(id).take(format.slots).forEach {
                                HabitTitle(it,it.settingName,color=secondary,size=15.sp)
                            }
                        }
                        Glyph(Mark.Right,20.dp,secondary)
                    }
                }
            }
        }
        TextButton(onClick={help=true}) { Text(loc("Как добавить вручную","How to add manually","Elle ekleme")) }
        } }
    }
    }
    if(help) AlertDialog(onDismissRequest={help=false},title={Text(loc("Добавить виджет","Add widget","Widget ekle"))},
        text={Text(loc("Зажми пустое место на рабочем столе и выбери «Виджеты» → PureHUB. Перетащи нужный дизайн на экран. Здесь можно менять его настройки.","Touch and hold an empty spot on your home screen. Choose Widgets → PureHUB and drag a design onto the screen. You can edit it here.","Ana ekranda boş bir alana basılı tut. Widget’lar → PureHUB bölümünden tasarımı ekrana sürükle. Buradan düzenleyebilirsin."))},
        confirmButton={TextButton(onClick={help=false}) { Text(loc("Закрыть","Close","Kapat")) }})
}
