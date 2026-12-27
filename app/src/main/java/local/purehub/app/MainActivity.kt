package local.purehub.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    private val model by viewModels<HubModel>()
    private val app get() = application as HubApp
    private var launch by mutableIntStateOf(0)
    private var initialHabit by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration).apply { setLocale(ru) }
        super.attachBaseContext(base.createConfigurationContext(config))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            val dark = when (prefs?.theme) {
                ThemeMode.Dark, ThemeMode.Amoled -> true
                ThemeMode.Light -> false
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.DKGRAY)
                enableEdgeToEdge(style, style)
            }
            PureHUBTheme(dark, prefs?.haptic ?: true, prefs?.theme==ThemeMode.Amoled, prefs?.appearance ?: Appearance()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                        val current = prefs
                        if (error) {
                            Column(Modifier.padding(24.dp)) {
                                Text("Не удалось открыть или сохранить данные. Проверь свободное место.")
                                Primary("Повторить") { recreate() }
                            }
                        } else if (current == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else key(launch) {
                            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 17.dp)) {
                                Routes(current, widgetId)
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

    override fun onResume() {
        super.onResume()
        app.commit()
    }

    @Composable
    private fun Routes(prefs: Prefs, widgetId: Int) {
        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var bell by rememberSaveable { mutableStateOf(false) }
        var inbox by rememberSaveable { mutableStateOf(false) }
        var editor by rememberSaveable { mutableStateOf<String?>(null) }
        var enable by rememberSaveable { mutableStateOf(false) }
        var calendar by rememberSaveable { mutableStateOf<String?>(null) }
        val calendarHabit=prefs.active.find { it.id==calendar }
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
        BackHandler(calendar != null || editor != null || bell || inbox || tab != Tab.Home || manage || personalize) {
            when {
                calendar != null -> calendar = null
                editor != null -> editor = null
                bell -> bell = false
                inbox -> inbox = false
                personalize -> personalize = false
                manage -> manage = false
                else -> tab = Tab.Home
            }
        }
        when {
            !prefs.ready || editor != null -> Editor(prefs, editor, enable, app.clock, { editor = null },
                remove={ id -> app.commit({ it.removeCounter(id) }) { editor=null } }) { changes ->
                val adding=editor==NEW_COUNTER
                app.commit({ old ->
                    changes.fold(old) { state, habit ->
                        if (adding) state.add(habit)
                        else {
                            val current = state.habits.first { it.id == habit.id }
                            state.update(current.copy(epoch=habit.epoch,zone=habit.zone,enabled=habit.enabled,name=habit.name))
                        }
                    }.copy(ready = true)
                }) {
                    editor = null
                    if (adding && !manage) tab=Tab.Home
                }
            }
            calendarHabit!=null -> key(calendarHabit.id) {
                CalendarScreen(calendarHabit,app.clock,save) { calendar=null }
            }
            bell -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                TopBar(back = { bell = false })
                Heading("Уведомления")
                Notifications(prefs, save)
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
            personalize -> Personalize(prefs,app.clock,save) { personalize=false }
            manage -> Column {
                TopBar(back = { manage = false })
                Box(Modifier.weight(1f)) { Preferences(prefs, save, openEditor) { bell = true } }
                Primary("К виджету", prefs.active.isNotEmpty()) { manage = false }
            }
            else -> Column(Modifier.fillMaxSize()) {
                TopBar(onBell = { inbox = true },unread=prefs.unread,
                    add=if (tab==Tab.Home && prefs.canAdd) ({ openEditor(NEW_COUNTER,true) }) else null)
                NavigationSurface(tab, { tab = it }) {
                    when {
                        tab == Tab.About -> About()
                        tab == Tab.Timer -> TimerScreen(prefs.countdown,app.clock,save)
                        tab == Tab.Settings -> Preferences(prefs, save, openEditor, bottom = DockSpace, customize = { personalize=true }) { bell = true }
                        prefs.active.isEmpty() -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(bottom = DockSpace),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Glyph(Mark.Watch, 54.dp, lime)
                            Heading("Выберите счётчик")
                            Primary("В настройки") { tab = Tab.Settings }
                        }
                        tab == Tab.Awards -> Awards(visiblePrefs, app.clock, select,save) { calendar=it }
                        else -> Home(visiblePrefs, app.clock, save, select, { openEditor(it, false) }, { calendar=it }) { id ->
                            select(id); tab = Tab.Awards
                        }
                    }
                }
            }
        }
    }
}
