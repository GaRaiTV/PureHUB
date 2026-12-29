package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import java.time.LocalDate
import kotlinx.coroutines.launch
import androidx.activity.*
import androidx.core.view.doOnPreDraw
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class Extra { Counters, Gallery, About, Support, Share, Restart, Note, Help, Achievements, Event, Reasons, Letter, Motivation, Progress, Practice }

class MainActivity : ComponentActivity() {
    val guard=AppGuard(this)
    private val renderer=AdaptiveRendering(this)

    override fun dispatchTouchEvent(ev:MotionEvent):Boolean {
        renderer.input()
        return super.dispatchTouchEvent(ev)
    }

    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        if (level in 1..19 || level>20) renderer.pressure()
    }

    override fun onPause() {
        renderer.pause()
        resumeGeneration++
        super.onPause()
    }
    private val model by viewModels<HubModel>()
    private val app get() = application as HubApp
    private var launch by mutableIntStateOf(0)
    private var initialRoute:String?=null
    private var initialHabit by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) {
        language=base.readLanguage()
        val config = Configuration(base.resources.configuration).apply { setLocale(appLocale) }
        super.attachBaseContext(base.createConfigurationContext(config))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Read while Android prepares the window. The guard still gates all UI.
        val initialState=model.state
        guard.start()
        initialHabit=if(savedInstanceState==null) intent.getStringExtra(HABIT) else savedInstanceState.getString(HABIT)
        initialRoute=if(savedInstanceState==null) intent.getStringExtra(ROUTE) else savedInstanceState.getString(ROUTE)
        val configuring = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE || intent.action == CONFIGURE
        val widgetId = if (configuring) intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0) else 0
        if (configuring) {
            setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            val owner = AppWidgetManager.getInstance(applicationContext).getAppWidgetInfo(widgetId)?.provider
            if (owner?.packageName != packageName) { finish(); return }
        }
        enableEdgeToEdge()
        setContent {
            val prefs by initialState.collectAsStateWithLifecycle()
            val error by app.error.collectAsStateWithLifecycle()
            val themeDark = when (prefs?.theme) {
                ThemeMode.Dark, ThemeMode.Amoled -> true
                ThemeMode.Light -> false
                else -> isSystemInDarkTheme()
            }
            var preview by remember { mutableStateOf<Appearance?>(null) }
            val chosen=preview ?: prefs?.appearance ?: Appearance()
            val cost=renderer.cost
            val appearance=remember(chosen,cost) {
                if(cost==DrawCost.Flat) chosen.copy(reducedEffects=true) else chosen.automatic()
            }
            val dark=appearance.darkScene(themeDark)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.DKGRAY)
                enableEdgeToEdge(style, style)
                window.isNavigationBarContrastEnforced=false
            }
            CompositionLocalProvider(LocalDrawCost provides cost) {
            PureHUBTheme(themeDark, prefs?.haptic ?: true, prefs?.theme==ThemeMode.Amoled, appearance, prefs?.regularFeedback==true) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().backdrop()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                        contentAlignment = Alignment.TopCenter) {
                        val current = prefs
                        val saved=rememberSaveableStateHolder()
                        if(guard.locked) Box(Modifier.safeDrawingPadding()) { Unlock(guard) } else if (error) {
                            Column(Modifier.safeDrawingPadding().padding(24.dp)) {
                                Text(loc("Не удалось открыть или сохранить данные. Проверь свободное место.","Cannot read or save data. Check available storage.","Veriler açılamadı veya kaydedilemedi. Boş alanı kontrol et."))
                                Primary(loc("Повторить","Retry","Tekrar dene")) { recreate() }
                            }
                        } else if (current == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else saved.SaveableStateProvider("content") { key(launch) {
                            Routes(current, widgetId) { preview=it }
                        }
                        }
                    }
                }
            }
            }
        }
    }

    override fun onSaveInstanceState(outState:Bundle) {
        super.onSaveInstanceState(outState)
        if(initialHabit!=null) {
            outState.putString(HABIT,initialHabit)
            outState.putString(ROUTE,initialRoute)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialHabit = intent.getStringExtra(HABIT)
        initialRoute=intent.getStringExtra(ROUTE)
        launch++
    }

    override fun onStop() {
        guard.background()
        super.onStop()
    }
    private var resumeGeneration=0L
    override fun onResume() {
        guard.start()
        super.onResume()
        renderer.resume()
        // Reconcile scheduled work after the window's first traversal. The
        // visible count already uses current wall time. Never enqueue stale
        // on-resume work if a credential prompt or another activity takes over.
        val generation=++resumeGeneration
        window.decorView.doOnPreDraw { view ->
            view.post { if(resumeGeneration==generation) app.commit() }
        }
    }

    @Composable
    private fun Routes(prefs: Prefs, widgetId: Int, preview:(Appearance?)->Unit) {
        val exit=remember { ExitGuard() }
        val homeScroll=rememberScrollState()
        val timerScroll=rememberScrollState()
        var extra by rememberSaveable { mutableStateOf<Extra?>(null) }
        var statsId by rememberSaveable { mutableStateOf("") }
        val details=prefs.active.find { it.id==statsId }
        var statsRequest by rememberSaveable { mutableStateOf(false) }
        var unavailable by rememberSaveable { mutableStateOf(false) }
        val supportScroll=rememberScrollState()
        val scope=rememberCoroutineScope()
        var practice by model.practice
        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var bell by rememberSaveable { mutableStateOf(false) }
        var inbox by rememberSaveable { mutableStateOf(false) }
        var editor by rememberSaveable { mutableStateOf<String?>(null) }
        var enable by rememberSaveable { mutableStateOf(false) }
        var day by rememberSaveable { mutableLongStateOf(0) }
        val screens=rememberSaveableStateHolder()
        var personalize by rememberSaveable { mutableStateOf(false) }
        var fromGallery by rememberSaveable { mutableStateOf(false) }
        var manage by rememberSaveable { mutableStateOf(false) }
        val widgetDraft = rememberSaveableStateHolder()
        val save = model.save
        val openEditor: (String, Boolean) -> Unit = { id, on -> enable = on; editor = id }
        val select: (String) -> Unit = { id -> save { it.choose(id) } }
        val more:(Extra,String)->Unit={ destination,id ->
            statsId=id
            when(destination) {
                Extra.Help -> {
                    select(id)
                    tab=Tab.Support
                    extra=null
                    scope.launch { supportScroll.scrollTo(0) }
                }
                Extra.Note -> prefs.active.find { it.id==id }?.let {
                    day=it.at(app.clock.instant().epochSecond).toLocalDate().toEpochDay()
                    extra=Extra.Note
                }
                else -> extra=destination
            }
        }
        LaunchedEffect(extra,details?.id) {
            if(extra==Extra.Practice && practice==null) extra=null
            if(extra in listOf(Extra.Letter,Extra.Reasons,Extra.Motivation,Extra.Progress,Extra.Note,Extra.Share,Extra.Restart) &&
                details==null && prefs.ready) {
                extra=null
                unavailable=true
            }
        }
        val target = initialHabit
        val visiblePrefs = if (target != null && prefs.active.any { it.id == target }) prefs.choose(target) else prefs
        LaunchedEffect(target, prefs.selected, prefs.ready) {
            if(target==TIMER_ID) { tab=Tab.Support;extra=Extra.Event;initialHabit=null }
            else if(target!=null && prefs.ready) {
                if(prefs.active.none { it.id==target }) {
                    unavailable=true
                    initialHabit=null
                } else {
                    val route=when(initialRoute) {
                        Extra.Achievements.name -> Extra.Achievements
                        Extra.Motivation.name -> Extra.Motivation
                        Extra.Counters.name -> Extra.Counters
                        else -> null
                    }
                    if(route!=null) {
                        tab=if(route==Extra.Counters) Tab.Settings else Tab.Support
                        more(route,target)
                    }
                    if(visiblePrefs.selected!=prefs.selected) select(target) else initialHabit=null
                }
            }
        }
        if(unavailable) AlertDialog(onDismissRequest={unavailable=false},
            title={Text(loc("Счётчик недоступен","Counter unavailable","Sayaç kullanılamıyor"))},
            text={Text(loc("Он был скрыт или удалён.","It was hidden or removed.","Gizlendi veya silindi."))},
            confirmButton={TextButton(onClick={unavailable=false}) { Text("OK") }})
        fun up() {
            extra=if(extra==Extra.Share && tab==Tab.Support) Extra.Achievements else null
        }
        BackHandler(extra!=null || editor != null || bell || inbox || tab != Tab.Home || manage || personalize) {
            when {
                editor != null -> editor = null
                bell -> bell=false
                fromGallery -> fromGallery=false
                extra!=null -> up()
                inbox -> inbox = false
                personalize -> personalize = false
                manage -> manage = false
                else -> tab = Tab.Home
            }
        }
        DisposableEffect(tab,extra,editor,bell,inbox,personalize,manage) {
            renderer.boundary()
            onDispose { }
        }
        val showDock=prefs.ready && widgetId==0
        val nested=editor!=null || bell || extra!=null || inbox || personalize
        fun navigate(next:Tab) {
            editor=null
            extra=null
            bell=false
            inbox=false
            personalize=false
            fromGallery=false
            tab=next
        }
        val screen:@Composable ColumnScope.()->Unit = {
            when {
                !prefs.ready || editor != null -> Editor(prefs, editor, enable, app.clock, { editor = null },
                    remove={ id -> app.commit({ it.removeCounter(id) }) { editor=null } }) { changes ->
                    val adding=editor==NEW_COUNTER
                    app.commit({ old ->
                        changes.fold(old) { state, habit ->
                            if (adding || (!old.ready && habit.custom)) state.add(habit)
                            else {
                                val current = state.habits.first { it.id == habit.id }
                                state.update(current.copy(epoch=habit.epoch,zone=habit.zone,enabled=habit.enabled,name=habit.name,
                                    style=habit.style,journal=current.journal.setTarget(habit.journal.target)))
                            }
                        }.copy(ready = true)
                    }) {
                        editor = null
                        if (adding && !manage && !fromGallery && extra==Extra.Counters) { extra=null;tab=Tab.Home }
                    }
                }
                bell -> NotificationCenter(prefs,save) { bell=false }
                extra==Extra.Achievements && visiblePrefs.active.isNotEmpty() -> {
                    TopBar(back={up()})
                    screens.SaveableStateProvider("awards-"+visiblePrefs.selected) {
                        Awards(visiblePrefs,app.clock,select,more)
                    }
                }
                extra==Extra.Event -> {
                    TopBar(back={exit.leave { up() }})
                    TimerScreen(prefs.countdown,app.clock,save,timerScroll) { up() }
                }
                extra==Extra.Practice && practice!=null -> {
                    val original=prefs.active.find { it.id==practice?.habitId }
                    PracticePage(practice!!,original,{ practice=it },{up()}) { note ->
                        practice=null
                        up()
                        if(note && original!=null) {
                            select(original.id)
                            more(Extra.Note,original.id)
                        }
                    }
                }
                (extra==Extra.Letter || extra==Extra.Reasons) && details!=null ->
                    PersonalPage(details,extra==Extra.Letter,save) { up() }
                (extra==Extra.Motivation || extra==Extra.Progress) && details!=null ->
                    SupportDetails(details,extra==Extra.Motivation,app.clock,{up()}) {
                        select(details.id)
                        statsRequest=true
                        navigate(Tab.Calendar)
                    }
                extra==Extra.About -> { TopBar(back={extra=null}); About() }
                extra==Extra.Support -> SupportScreen { extra=null }
                extra==Extra.Counters -> screens.SaveableStateProvider("manager") {
                    CounterManager(prefs,save,openEditor) { extra=null }
                }
                extra==Extra.Gallery && fromGallery -> {
                    CounterManager(prefs,save,openEditor) {fromGallery=false}
                }
                extra==Extra.Gallery -> screens.SaveableStateProvider("gallery") {
                    WidgetGallery(prefs,manage={fromGallery=true}) { extra=null }
                }
                extra==Extra.Share && details!=null -> ShareResult(details,app.clock) { up() }
                extra==Extra.Note && details!=null -> NotePage(details,LocalDate.ofEpochDay(day),app.clock,save) { extra=null }
                extra==Extra.Restart && details!=null -> RestartEditor(details,app.clock,{extra=null}) { instant,reason,comment ->
                    app.commit({ p -> p.editHabit(details.id) {
                        if (it.epoch!=details.epoch) it else it.restart(instant,app.clock.instant(),reason,comment)
                    } }) { if (extra==Extra.Restart && statsId==details.id) extra=null }
                }
                inbox -> History(prefs,save,{ inbox=false },{ bell=true }) { id,award ->
                    initialRoute=if(award) Extra.Achievements.name else null
                    tab=Tab.Home
                    initialHabit=id
                    inbox=false
                }
                widgetId != 0 && !manage -> widgetDraft.SaveableStateProvider(widgetId) {
                    WidgetSetup(prefs, widgetId, { manage = true }) { selection, look ->
                        app.commit({ old -> old.configure(widgetId,selection,look) }) {
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                            finish()
                        }
                    }
                }
                personalize -> Personalize(prefs,app.clock,save,preview) { personalize=false }
                manage -> Column {
                    TopBar(back = { manage = false })
                    Box(Modifier.weight(1f)) { Preferences(prefs, save, openEditor,open={extra=it}) { bell = true } }
                    Primary(loc("К виджету","Back to widget","Widget’a dön"), prefs.active.isNotEmpty()) { manage = false }
                }
                else -> Column(Modifier.fillMaxSize()) {
                    TopBar(onBell = { exit.leave { inbox = true } },unread=prefs.unread,
                        add=if (tab==Tab.Home && prefs.canAdd) ({ extra=Extra.Counters }) else null)
                    Box(Modifier.weight(1f)) {
                        when {
                            tab == Tab.Support -> SupportHub(visiblePrefs,supportScroll,select,more,practice) { next ->
                                practice=next
                                extra=Extra.Practice
                            }
                            tab == Tab.Settings -> screens.SaveableStateProvider("settings") {
                                Preferences(prefs, save, openEditor, bottom = DockSpace, customize = { personalize=true },open={extra=it}) { bell = true }
                            }
                            prefs.active.isEmpty() -> Column(Modifier.align(Alignment.Center).verticalScroll(tabScroll()).padding(bottom = DockSpace),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Glyph(Mark.Watch, 54.dp, lime)
                                Heading(loc("Выберите счётчик","Choose a counter","Sayaç seç"))
                                Primary(loc("В настройки","Go to settings","Ayarlara git")) { tab = Tab.Settings }
                            }
                            tab == Tab.Calendar -> {
                                val h=visiblePrefs.active.firstOrNull { it.id==visiblePrefs.selected } ?: visiblePrefs.active.first()
                                screens.SaveableStateProvider("calendar-"+h.id) {
                                    CalendarScreen(h,visiblePrefs.active,select,app.clock,save,openStats=statsRequest,consumed={statsRequest=false},
                                        share={ more(Extra.Share,h.id) },
                                        editDay={ day=it.toEpochDay();statsId=h.id;extra=Extra.Note },
                                        reset={ more(Extra.Restart,h.id) })
                                }
                            }
                            else -> Home(visiblePrefs, app.clock, save, select, { openEditor(it, false) },more,homeScroll)
                        }
                    }
                }
            }
        }
        GuardHost(exit) {
            Box(Modifier.widthIn(max=520.dp).fillMaxSize().padding(horizontal=17.dp)) {
                if (showDock) {
                    val form=editor!=null || bell || personalize || extra==Extra.Restart || extra==Extra.Note || extra==Extra.Reasons || extra==Extra.Letter
                    NavigationSurface(tab, { next -> exit.leave { navigate(next) } }, nested,form) {
                        Column(Modifier.fillMaxSize().padding(bottom=if(nested && !LocalAppearance.current.glass) DockSpace else 0.dp), content=screen)
                    }
                } else {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),content=screen)
                }
            }
        }
    }
}
