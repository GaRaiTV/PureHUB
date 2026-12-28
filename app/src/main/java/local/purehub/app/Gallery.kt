package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.widget.FrameLayout
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.Instant

val WidgetFormat.caption get()=when(this) {
    WidgetFormat.Tiny -> loc("Только число","Number only","Yalnızca sayı")
    WidgetFormat.Pair -> loc("Название и дни","Name and days","Ad ve gün sayısı")
    WidgetFormat.Square -> loc("До трёх строк","Up to three rows","En fazla üç satır")
    WidgetFormat.Ring -> loc("Кольцо прогресса","Progress ring","İlerleme halkası")
    WidgetFormat.Strip -> loc("Одна строка","Single row","Tek satır")
    WidgetFormat.Wide -> loc("До трёх строк с датами","Up to three rows with dates","Tarihli üç satıra kadar")
    WidgetFormat.Large -> loc("До пяти строк","Up to five rows","En fazla beş satır")
    WidgetFormat.Timer -> loc("Обратный таймер","Countdown","Geri sayım")
}

fun galleryExample(now:Instant):Prefs {
    val labels=listOf("alcohol","smoke","sugar","walk","coffee")
    val rows=labels.mapIndexed { index,id -> Habit(id,true,now.epochSecond-listOf(90,58,14,7,3)[index]*DAY-11*3600,
        style=when(id) {
            "smoke" -> CounterStyle(RingTone.Orange)
            "sugar" -> CounterStyle(RingTone.Pink)
            "walk" -> CounterStyle(RingTone.Sky,symbol=Symbol.Walk)
            "coffee" -> CounterStyle(RingTone.Violet,symbol=Symbol.Tea)
            else -> CounterStyle()
        },name=when(id) { "walk"->loc("Прогулки","Walks","Yürüyüş"); "coffee"->loc("Без кофе","No coffee","Kahvesiz");else->"" }) }
    return Prefs(ready=true,habits=rows,countdown=Countdown(loc("До отпуска","Until the holidays","Tatile kalan"),now.epochSecond-50*DAY,now.epochSecond+21*DAY+7200,"UTC"))
}

@Composable
fun WidgetGallery(prefs:Prefs,close:()->Unit) {
    val context=LocalContext.current
    val manager=remember { AppWidgetManager.getInstance(context) }
    var placed by remember { mutableStateOf(emptyList<Pair<Int,WidgetFormat>>()) }
    var help by remember { mutableStateOf(false) }
    val time=remember { (context.applicationContext as HubApp).clock.instant() }
    val example=remember { galleryExample(time) }
    LifecycleResumeEffect(Unit) {
        placed=widgetTypes.flatMap { (type,f)->manager.getAppWidgetIds(ComponentName(context,type)).map { it to f } }
        onPauseOrDispose {}
    }
    TopBar(back=close)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=LocalDockOverlay.current+24.dp)) {
        Heading(loc("Виджеты","Widgets","Widget’lar"))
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
        Section(loc("Все дизайны · 8","All designs · 8","Tüm tasarımlar · 8"))
        Text(loc("В примерах показаны условные данные. После добавления выбери свои счётчики и оформление.","Previews use sample data. Choose your own counters and style after adding a widget.","Önizlemeler örnek veriler kullanır. Widget ekleyince kendi sayaçlarını ve görünümü seç."),
            color=secondary,fontSize=14.sp,modifier=Modifier.padding(7.dp))
        widgetTypes.forEach { (type,f) ->
            key(f) {
                Panel {
                    Column(Modifier.padding(12.dp)) {
                        Text(f.caption,fontSize=18.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(9.dp))
                        val look=remember { WidgetLook(format=f,frost=55) }
                        val views=remember { context.widgetViews(example.configure(-1,example.active.map { it.id },look),
                            -1,f,time,WidgetGlass.render(look,f.wide)) }
                        val width=when(f) {
                            WidgetFormat.Tiny -> 84.dp
                            WidgetFormat.Pair -> 184.dp
                            WidgetFormat.Ring,WidgetFormat.Square -> 160.dp
                            WidgetFormat.Large -> 280.dp
                            else -> 338.dp
                        }
                        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(
                            listOf(Color(0xff153875),Color(0xff358b9c),Color(0xffb7d6c8))),
                            RoundedCornerShape(17.dp)).padding(10.dp),contentAlignment=Alignment.Center) {
                            AndroidView(factory={ c -> FrameLayout(c).apply { addView(views.apply(c,this)) } },
                                modifier=Modifier.widthIn(max=width).fillMaxWidth().aspectRatio(f.ratio))
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(f.label.substringBefore(" ·"),Modifier.weight(1f),color=secondary,fontSize=16.sp)
                            TextButton(onClick={
                                val ok=runCatching { manager.isRequestPinAppWidgetSupported &&
                                    manager.requestPinAppWidget(ComponentName(context,type),null,null) }.getOrDefault(false)
                                if(!ok) help=true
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
        TextButton(onClick={help=true}) { Text(loc("Как добавить вручную","How to add manually","Elle ekleme")) }
    }
    if(help) AlertDialog(onDismissRequest={help=false},title={Text(loc("Добавить виджет","Add widget","Widget ekle"))},
        text={Text(loc("Зажми пустое место на рабочем столе и выбери «Виджеты» → PureHUB. Перетащи нужный дизайн на экран. Здесь можно менять его настройки.","Touch and hold an empty spot on your home screen. Choose Widgets → PureHUB and drag a design onto the screen. You can edit it here.","Ana ekranda boş bir alana basılı tut. Widget’lar → PureHUB bölümünden tasarımı ekrana sürükle. Buradan düzenleyebilirsin."))},
        confirmButton={TextButton(onClick={help=false}) { Text(loc("Закрыть","Close","Kapat")) }})
}
