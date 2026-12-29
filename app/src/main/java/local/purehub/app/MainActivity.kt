package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Build
import java.time.LocalDate
import androidx.activity.*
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

enum class Extra { Counters, Gallery, About, Support, Share, Restart, Note }

class MainActivity : ComponentActivity() {
    val guard=AppGuard(this)
    private val model by viewModels<HubModel>()
    private val app get() = application as HubApp
    private var launch by mutableIntStateOf(0)
    private var initialHabit by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) {
        language=base.readLanguage()
        val config = Configuration(base.resources.configuration).apply { setLocale(appLocale) }
        super.attachBaseContext(base.createConfigurationContext(config))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        guard.start()
        if (savedInstanceState == null) initialHabit = intent.getStringExtra(HABIT)
        val configuring = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE || intent.action == CONFIGURE
        val widgetId = if (configuring) intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0) else 0
        if (configuring) {
            setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            val owner = AppWidgetManager.getInstance(applicationContext).getAppWidgetInfo(widgetId)?.provider
            if (owner?.packageName != packageName) { finish(); return }
        }
        enableEdgeToEdge()
        setContent {
            val prefs by model.state.collectAsStateWithLifecycle()
            val error by app.error.collectAsStateWithLifecycle()
            val themeDark = when (prefs?.theme) {
                ThemeMode.Dark, ThemeMode.Amoled -> true
                ThemeMode.Light -> false
                else -> isSystemInDarkTheme()
            }
            var preview by remember { mutableStateOf<Appearance?>(null) }
            val appearance=preview ?: prefs?.appearance ?: Appearance()
            val dark=appearance.darkScene(themeDark)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.DKGRAY)
                enableEdgeToEdge(style, style)
                if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced=false
            }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialHabit = intent.getStringExtra(HABIT)
        launch++
    }

    override fun onStop() {
        guard.background()
        super.onStop()
    }
    override fun onResume() {
        guard.start()
        super.onResume()
        app.commit()
    }

    @Composable
    private fun Routes(prefs: Prefs, widgetId: Int, preview:(Appearance?)->Unit) {
        val exit=remember { ExitGuard() }
        val homeScroll=rememberScrollState()
        val timerScroll=rememberScrollState()
        var extra by rememberSaveable { mutableStateOf<Extra?>(null) }
        var statsId by rememberSaveable { mutableStateOf("") }
        val details=prefs.active.find { it.id==statsId }
        val more:(Extra,String)->Unit={ destination,id -> statsId=id;extra=destination }
        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var bell by rememberSaveable { mutableStateOf(false) }
        var inbox by rememberSaveable { mutableStateOf(false) }
        var editor by rememberSaveable { mutableStateOf<String?>(null) }
        var enable by rememberSaveable { mutableStateOf(false) }
        var day by rememberSaveable { mutableLongStateOf(0) }
        val screens=rememberSaveableStateHolder()
        var personalize by rememberSaveable { mutableStateOf(false) }
        var manage by rememberSaveable { mutableStateOf(false) }
        val widgetDraft = rememberSaveableStateHolder()
        val save = model.save
        val openEditor: (String, Boolean) -> Unit = { id, on -> enable = on; editor = id }
        val select: (String) -> Unit = { id -> save { it.choose(id) } }
        val target = initialHabit
        val visiblePrefs = if (target != null && prefs.active.any { it.id == target }) prefs.choose(target) else prefs
        LaunchedEffect(target, prefs.selected, prefs.ready) {
            if (target == TIMER_ID) { tab=Tab.Timer; initialHabit=null }
            else if (target != null && prefs.ready) {
                if (visiblePrefs.selected != prefs.selected) select(target) else initialHabit = null
            }
        }
        BackHandler(extra!=null || editor != null || bell || inbox || tab != Tab.Home || manage || personalize) {
            when {
                editor != null -> editor = null
                bell -> bell=false
                extra!=null -> extra=null
                inbox -> inbox = false
                personalize -> personalize = false
                manage -> manage = false
                else -> tab = Tab.Home
            }
        }
        val showDock=prefs.ready && widgetId==0
        val nested=editor!=null || bell || extra!=null || inbox || personalize
        fun navigate(next:Tab) {
            editor=null
            extra=null
            bell=false
            inbox=false
            personalize=false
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
                        if (adding && !manage) { extra=null;tab=Tab.Home }
                    }
                }
                bell -> NotificationCenter(prefs,save) { bell=false }
                extra==Extra.About -> { TopBar(back={extra=null}); About() }
                extra==Extra.Support -> SupportScreen { extra=null }
                extra==Extra.Counters -> screens.SaveableStateProvider("manager") {
                    CounterManager(prefs,save,openEditor) { extra=null }
                }
                extra==Extra.Gallery -> WidgetGallery(prefs) { extra=null }
                extra==Extra.Share && details!=null -> ShareResult(details,app.clock) { extra=null }
                extra==Extra.Note && details!=null -> NotePage(details,LocalDate.ofEpochDay(day),app.clock,save) { extra=null }
                extra==Extra.Restart && details!=null -> RestartEditor(details,app.clock,{extra=null}) { instant,reason,comment ->
                    app.commit({ p -> p.editHabit(details.id) {
                        if (it.epoch!=details.epoch) it else it.restart(instant,app.clock.instant(),reason,comment)
                    } }) { if (extra==Extra.Restart && statsId==details.id) extra=null }
                }
                inbox -> History(prefs,save,{ inbox=false },{ bell=true }) { id ->
                    if (id==TIMER_ID) tab=Tab.Timer else { initialHabit=id; tab=Tab.Home }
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
                            tab == Tab.Timer -> TimerScreen(prefs.countdown,app.clock,save,timerScroll) { tab=Tab.Home }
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
                                    CalendarScreen(h,visiblePrefs.active,select,app.clock,save,
                                        share={ more(Extra.Share,h.id) },
                                        editDay={ day=it.toEpochDay();more(Extra.Note,h.id) },
                                        reset={ more(Extra.Restart,h.id) })
                                }
                            }
                            tab == Tab.Awards -> screens.SaveableStateProvider("awards-"+visiblePrefs.selected) {
                                Awards(visiblePrefs, app.clock, select, more)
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
                    val form=editor!=null || bell || personalize || extra==Extra.Restart || extra==Extra.Note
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
