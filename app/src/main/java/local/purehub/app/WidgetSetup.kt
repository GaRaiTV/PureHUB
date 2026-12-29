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
import kotlinx.coroutines.flow.conflate
import androidx.compose.ui.text.font.FontWeight


private data class PreviewRequest(val prefs:Prefs,val ids:List<String>,val style:WidgetLook)

@Composable
fun WidgetSetup(prefs: Prefs, widgetId: Int, configureHabits: () -> Unit, save: (List<String>, WidgetLook) -> Unit) {
    val context=LocalContext.current
    val format=remember(widgetId) {
        val name=AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className
        widgetTypes.entries.firstOrNull { it.key.name==name }?.value ?: WidgetFormat.Square
    }
    WidgetEditor(prefs,widgetId,format,configureHabits,save=save)
}

@Composable
fun WidgetEditor(prefs: Prefs, widgetId: Int, wide: Boolean, configureHabits: () -> Unit,
                 save: (List<String>,WidgetLook) -> Unit) =
    WidgetEditor(prefs,widgetId,if(wide) WidgetFormat.Wide else WidgetFormat.Square,configureHabits,save=save)

@Composable
fun WidgetEditor(prefs: Prefs, widgetId: Int, format: WidgetFormat, configureHabits: () -> Unit, dismiss:(()->Unit)?=null,
                 save: (List<String>,WidgetLook) -> Unit) {
    val tap=pulse()
    val wide=format.wide
    val limit=format.slots
    val timer=format==WidgetFormat.Timer
    val app=LocalContext.current.applicationContext as HubApp
    val scope=rememberCoroutineScope()
    val base=prefs.looks[widgetId]?.editable(format) ?: newLook(format)
    val adding=dismiss!=null
    var tone by rememberSaveable(widgetId) { mutableStateOf(requireNotNull(base.glassTone)) }
    var shine by rememberSaveable(widgetId) { mutableIntStateOf(base.shine) }
    var caption by rememberSaveable(widgetId) { mutableStateOf(base.caption) }
    var showCaption by rememberSaveable(widgetId) { mutableStateOf(base.showCaption) }
    var showIcon by rememberSaveable(widgetId) { mutableStateOf(base.showIcon) }
    var showDate by rememberSaveable(widgetId) { mutableStateOf(base.showDate) }
    var showDetail by rememberSaveable(widgetId) { mutableStateOf(base.showDetail) }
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
    val look=WidgetLook(frost,photo,blur,format,text,number,transparency,corners,tone,shine,showCaption,caption,showIcon,showDate,showDetail)
    val cancel:()->Unit=dismiss ?: androidx.activity.compose.LocalActivity.current.let { host -> { host?.finish(); Unit } }
    val initialSelection=prefs.widgets[widgetId]?.filter { it in active }?.take(limit)
    val changed=look!=base.copy(format=format) || selected!=(initialSelection ?: active.take(limit))
    val up=guardedBack(changed,cancel)
    val config=LocalConfiguration.current
    val size=remember(widgetId,format,config) { if(widgetId>0) app.widgetSize(widgetId,format) else format.normalSize() }
    // Only one worker renders slider changes. Drop superseded positions instead of
    // rebuilding both background and view hierarchy on every pointer movement.
    val request=rememberUpdatedState(PreviewRequest(prefs,selected.toList(),look))
    val preview by produceState<android.widget.RemoteViews?>(null,widgetId,format,size,config) {
        snapshotFlow { request.value }.conflate().collect { change ->
            if(!timer && change.ids.isEmpty()) { value=null;return@collect }
            val views=withContext(Dispatchers.Default) {
                val style=change.style
                val h=size.height-if(style.showCaption && size.height>=62) 20 else 0
                val bg=WidgetImages.background(style,wide,size.width,h)
                val state=change.prefs.configure(widgetId,change.ids,style)
                app.widgetViews(state,widgetId,format,app.clock.instant(),bg,size)
            }
            if(change==request.value) value=views
        }
    }
    val compact=LocalConfiguration.current.screenHeightDp<660 || LocalConfiguration.current.fontScale>1.25f
    val scroll=rememberScrollState()
    Column(Modifier.fillMaxSize().then(if(compact) Modifier.verticalScroll(scroll) else Modifier)) {
        TopBar(back=up)
        Text(loc("Виджет ${format.label}","Widget ${format.label}","Widget ${format.label}"),fontWeight=FontWeight.Bold,fontSize=25.sp,lineHeight=29.sp,
            modifier=Modifier.padding(start=5.dp,bottom=10.dp))
        if (!timer && prefs.active.isEmpty()) {
            Text(loc("Чтобы добавить виджет, включи хотя бы один счётчик.","Enable at least one counter to add a widget.","Widget eklemek için en az bir sayaç aç."))
            Primary(loc("Выбрать счётчик","Choose counter","Sayaç seç"), action=configureHabits)
            return@Column
        }
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff283f6a),
            Color(0xffb7c9de),Color(0xffd3a58b))),RoundedCornerShape(24.dp)).padding(12.dp),
            contentAlignment=Alignment.Center) {
            val view=preview
            val width=when(format) {
                WidgetFormat.Tiny -> 78.dp
                WidgetFormat.Square,WidgetFormat.Ring -> 163.dp
                WidgetFormat.Pair -> 168.dp
                WidgetFormat.Large,WidgetFormat.Quote -> 286.dp
                else -> 348.dp
            }
            val frame=Modifier.widthIn(max=minOf(width,(245f*size.width/size.height).dp)).fillMaxWidth().aspectRatio(size.width.toFloat()/size.height)
            if ((timer || selected.isNotEmpty()) && view!=null) {
                AndroidView(factory={ FrameLayout(it) },modifier=frame,update={ container ->
                    val current=container.getChildAt(0)
                    if(current!=null && container.tag==view.layoutId) {
                        view.reapply(container.context,current)
                    } else {
                        container.removeAllViews()
                        container.addView(view.apply(container.context,container))
                        container.tag=view.layoutId
                    }
                })
            } else Box(frame,contentAlignment=Alignment.Center) {
                if (!timer && selected.isEmpty()) Text(loc("Выбери счётчик","Choose a counter","Sayaç seç"),color=Color.Black)
            }
        }
        Column(if(compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)) {
            if (timer) {
                Text(if (prefs.countdown==null) loc("После сохранения нажми на виджет, чтобы создать таймер.","After saving, tap the widget to create a timer.","Kaydettikten sonra zamanlayıcı oluşturmak için widget’a dokun.")
                    else loc("Android обновляет виджет периодически. Нажми на него для точного отсчёта.","Android refreshes widgets periodically. Tap for an exact countdown.","Android widget’ları belirli aralıklarla yeniler. Tam süre için dokun."),
                    modifier=Modifier.padding(8.dp),color=secondary,fontSize=14.sp,lineHeight=19.sp)
            } else {
                Section(if(limit==1) loc("Выбери счётчик","Choose a counter","Sayaç seç") else loc("Привычки · ${selected.size} из $limit","Habits · ${selected.size} of $limit","Alışkanlıklar · ${selected.size} / $limit"))
                Panel {
                    prefs.active.forEachIndexed { i,habit ->
                        if (i>0) Rule()
                        if (limit==1) {
                            Row(Modifier.fillMaxWidth().heightIn(min=51.dp).clickable {
                                if(habit.id !in selected) { tap(); selected=arrayListOf(habit.id) }
                            }.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Glyph(habit.mark,23.dp,habit.tint)
                                Text(habit.label,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=17.sp)
                                RadioButton(habit.id in selected,onClick=null)
                            }
                        } else Option(habit.mark,habit.label,iconTint=habit.tint,checked=habit.id in selected,
                            enabled=habit.id in selected || selected.size<limit, toggle={ on ->
                            selected=ArrayList(if(on) selected+habit.id else selected-habit.id)
                        })
                    }
                }
                if (limit>1 && prefs.active.size>limit && selected.size==limit) Text(loc("Чтобы заменить строку, сначала отключи один счётчик.","To replace a row, deselect a counter first.","Bir satırı değiştirmek için önce bir sayacı kaldır."),
                    modifier=Modifier.padding(8.dp),color=secondary,fontSize=14.sp)
                if (prefs.active.size<MAX_COUNTERS) TextButton(onClick=configureHabits) { Text(loc("Включить другие привычки","Enable other habits","Diğer alışkanlıkları aç")) }
            }
            if(selected.size>1) {
                Section(loc("Порядок строк","Row order","Satır sırası"))
                Panel {
                    selected.forEachIndexed { index,id ->
                        val item=prefs.active.firstOrNull { it.id==id } ?: return@forEachIndexed
                        Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { HabitTitle(item,text="№${index+1} · ${item.settingName}",size=15.sp) }
                            listOf(-1,1).forEach { step ->
                                val hint=if(step<0) loc("Выше","Move up","Yukarı") else loc("Ниже","Move down","Aşağı")
                                IconButton(enabled=index+step in selected.indices,
                                    modifier=Modifier.semantics { contentDescription=hint+" "+item.label },
                                    onClick={ selected=ArrayList(selected).apply { java.util.Collections.swap(this,index,index+step) } }) {
                                    Box(Modifier.graphicsLayer { rotationZ=if(step<0) 180f else 0f }) { Glyph(Mark.Down,18.dp) }
                                }
                            }
                        }
                    }
                }
            }
            Section(loc("Видимые элементы","Visible elements","Görünür öğeler"))
            Panel {
                Option(Mark.Note,loc("Подпись под стеклом","Caption below glass","Camın altında başlık"),checked=showCaption,toggle={showCaption=it})
                if(showCaption) OutlinedTextField(caption,{if(it.length<=28)caption=it},singleLine=true,
                    placeholder={Text(format.defaultCaption(prefs.active.find { it.id==selected.firstOrNull() }))},
                    modifier=Modifier.padding(12.dp).fillMaxWidth(),label={Text(loc("Своя подпись","Custom caption","Özel başlık"))})
                if(format !in listOf(WidgetFormat.Tiny,WidgetFormat.Timer,WidgetFormat.Ring))
                    Option(Mark.Sprout,loc("Значок","Icon","Simge"),checked=showIcon,toggle={showIcon=it})
                if(format==WidgetFormat.Wide || timer)
                    Option(Mark.Calendar,loc("Дата","Date","Tarih"),checked=showDate,toggle={showDate=it})
                if(format==WidgetFormat.Tiny || format==WidgetFormat.Strip)
                    Option(Mark.Chart,if(format==WidgetFormat.Tiny) loc("Единицы","Units","Birim") else loc("Шкала прогресса","Progress bar","İlerleme çubuğu"),
                        checked=showDetail,toggle={showDetail=it})
            }
            Section(loc("Текст · ${text.label}","Text · ${text.label}","Yazı · ${text.label}"))
            Panel {
                Column(Modifier.padding(horizontal=12.dp,vertical=6.dp)) {
                    ColorChoices(WidgetInk.entries,text,{ it.label },{ Color(it.argb) }) { text=it }
                    SliderLevel(if(format==WidgetFormat.Quote) loc("Размер текста","Text size","Yazı boyutu") else loc("Размер цифр","Number size","Sayı boyutu"),number,65f..130f) { number=it }
                }
            }
            Section(loc("Фон виджета","Widget background","Widget arka planı"))
            Panel {
                Column(Modifier.padding(horizontal=16.dp)) {
                    Segments(WidgetGlassTone.entries,tone,{it.label}) { tone=it }
                    SliderLevel(loc("Матовость стекла","Frost","Cam matlığı"),frost) { frost=it }
                    SliderLevel(loc("Блики","Highlights","Parlaklık"),shine) { shine=it }
                    SliderLevel(loc("Непрозрачность","Opacity","Opaklık"),100-transparency) { transparency=100-it }
                    SliderLevel(loc("Скругление углов","Corner radius","Köşe yuvarlaklığı"),corners,8f..36f,unit=" dp") { corners=it }
                    if (photo!=null) SliderLevel(loc("Размытие фото","Photo blur","Fotoğraf bulanıklığı"),blur,0f..25f,unit=" px") { blur=it }
                }
                Rule()
                Option(Mark.Widget,if(photo==null) loc("Выбрать фото","Choose photo","Fotoğraf seç") else loc("Заменить фото","Change photo","Fotoğrafı değiştir"),
                    enabled=!busy,action={ if(!busy) choose.launch(arrayOf("image/*")) })
                if (photo!=null) TextButton(enabled=!busy,onClick={photo=null}) { Text(loc("Вернуть стекло","Restore glass","Camı geri getir")) }
            }
            TextButton(enabled=!busy,onClick={
                val defaults=newLook(format)
                tone=requireNotNull(defaults.glassTone)
                frost=defaults.frost;photo=null;blur=defaults.blur;shine=defaults.shine
                text=defaults.text;number=defaults.number;transparency=defaults.transparency;corners=defaults.corners
                caption="";showCaption=defaults.showCaption;showIcon=true;showDate=true;showDetail=true
            }) { Text(loc("Сбросить","Reset","Sıfırla")) }
            Text(loc("Виджет виден без входа в PureHUB.","The widget is visible even when PureHUB is locked.","PureHUB kilitliyken de widget görünür."),
                color=secondary,fontSize=14.sp,modifier=Modifier.padding(horizontal=8.dp))
            if (error) Text(loc("Не удалось открыть фото. Выбери другое изображение.","Could not open photo. Choose another image.","Fotoğraf açılamadı. Başka bir görsel seç."), color=MaterialTheme.colorScheme.error)
            Text(if (photo==null) loc("Для размытия выбери фото, например свои обои. Прозрачность и углы можно менять и без фото.","Choose a photo such as your wallpaper to blur. You can adjust transparency and corners without a photo.","Bulanıklaştırmak için duvar kâğıdı gibi bir fotoğraf seç. Saydamlığı ve köşeleri fotoğraf olmadan da değiştirebilirsin.")
                 else loc("Виджет сохраняет уменьшенный фрагмент фото на этом устройстве.","The widget stores a small crop of the photo on this device.","Widget fotoğrafın küçültülmüş bir bölümünü bu cihazda saklar."),
                 color=secondary,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(8.dp))
        }
        EditActions((timer || selected.size in 1..limit) && !busy && (changed || widgetId !in prefs.looks),cancel,
            if(adding) loc("Добавить","Add","Ekle") else loc("Сохранить","Save","Kaydet")) {
            busy=!adding
            save(selected.toList(),look)
        }
    }
}
