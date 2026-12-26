package local.purehub.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
fun Rule() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = track, thickness = 1.dp)

@Composable
fun Option(icon: Mark, title: String, value: String? = null, checked: Boolean? = null,
           enabled: Boolean = true, toggle: ((Boolean) -> Unit)? = null, action: (() -> Unit)? = null) {
    val tap = pulse()
    val switchOnly = action == null && toggle != null && checked != null
    val whole = if (switchOnly) Modifier.toggleable(checked!!, enabled, Role.Switch) { tap(); toggle!!(it) }
        else if (action != null && checked == null) Modifier.clickable(role = Role.Button) { tap(); action() } else Modifier
    val label = if (checked != null && action != null) Modifier.clickable(role = Role.Button,
        onClickLabel = "Изменить дату и время") { tap(); action() } else Modifier
    Row(Modifier.fillMaxWidth().then(whole).alpha(if (enabled) 1f else .52f).padding(horizontal = 12.dp)
        .heightIn(min = 51.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(label).heightIn(min = 50.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Glyph(icon, 23.dp)
            Spacer(Modifier.width(14.dp))
            if (value != null && LocalDensity.current.fontScale > 1.22f) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                    Text(value, color = secondary, fontSize = 16.sp, lineHeight = 21.sp)
                }
            } else {
                Text(title, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                if (value != null) Text(value, fontSize = 16.sp, color = secondary)
            }
        }
        if (checked != null && toggle != null) {
            val switch = if (switchOnly) Modifier else Modifier
                .semantics { contentDescription = "Счётчик — $title" }
                .toggleable(checked, enabled, Role.Switch) { tap(); toggle(!checked) }
            Box(Modifier.then(switch).size(52.dp, 48.dp), contentAlignment = Alignment.Center) {
                val offset by animateDpAsState(if (checked) 24.dp else 3.dp, label = title)
                Box(Modifier.size(49.dp, 28.dp).background(if (checked) accent else ink.copy(.24f), CircleShape)) {
                    Box(Modifier.offset { IntOffset(offset.roundToPx(), 3.dp.roundToPx()) }.size(22.dp).shadow(2.dp, CircleShape)
                        .background(androidx.compose.ui.graphics.Color.White))
                }
            }
        } else if (action != null) {
            Spacer(Modifier.width(7.dp))
            Glyph(Mark.Right, 18.dp)
        }
    }
}

@Composable
fun Preferences(p: Prefs, save: Save, editor: (String, Boolean) -> Unit, bottom: Dp = 0.dp, customize: (() -> Unit)? = null, notify: () -> Unit) {
    var privacy by rememberSaveable { mutableStateOf(false) }
    var themes by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Heading("Настройки")
        Section("Счётчики · ${p.active.size} из $MAX_COUNTERS")
        Panel {
            p.habits.forEachIndexed { i, habit ->
                if (i > 0) Rule()
                Option(habit.mark, habit.settingName, checked = habit.active,
                    enabled = habit.active || p.active.size < MAX_COUNTERS,
                    action = { editor(habit.id, false) }, toggle = { enabled ->
                        if (habit.epoch == null && enabled) editor(habit.id, true)
                        else save { old ->
                            old.update(old.habits.first { it.id == habit.id }.copy(enabled = enabled))
                        }
                    })
            }
            if (p.canAdd) {
                Rule()
                Option(Mark.Plus,"Добавить счётчик",action={ editor(NEW_COUNTER,true) })
            }
        }
        if (!p.canAdd) Text(if (p.active.size==MAX_COUNTERS)
            "Можно включить пять счётчиков. Чтобы выбрать другой, выключи один из активных."
            else "Уже сохранено пять своих счётчиков. Чтобы добавить новый, удали один из них.",
            modifier=Modifier.padding(8.dp),fontSize=14.sp,color=secondary)
        Section("Уведомления")
        Notifications(p, save, notify)
        Section("Оформление")
        Panel {
            Option(Mark.Moon, "Тема", p.theme.label, action = { themes = true })
            Rule()
            if (customize!=null) {
                Option(Mark.Palette,"Персонализация",action=customize)
                Rule()
            }
            Option(Mark.Phone, "Виброотклик", checked = p.haptic, toggle = { on -> save { it.copy(haptic = on) } })
            if (bottom > 0.dp) { Rule(); WidgetSettings(p) }
        }
        Section("Резервная копия")
        BackupControls()
        TextButton(onClick = { privacy = true }) { Text("Политика конфиденциальности") }
        Text("PureHUB — личный дневник. Приложение не является медицинским изделием, не ставит диагнозов и не назначает лечение. По вопросам здоровья обращайтесь к врачу.",
            color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
        Spacer(Modifier.height(bottom + 12.dp))
    }
    if (privacy) {
        val context = LocalContext.current
        val policy = remember {
            context.assets.open("privacy.md").bufferedReader().use { it.readText() }
                .substringAfter("\n").trim().replace("## ", "")
        }
        AlertDialog(onDismissRequest = { privacy = false },
            title = { Text("Конфиденциальность") },
            text = { Text(policy, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { privacy = false }) { Text("Закрыть") } })
    }
    if (themes) AlertDialog(onDismissRequest = { themes = false }, title = { Text("Тема") },
        text = {
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(Modifier.fillMaxWidth().selectable(p.theme == mode, role = Role.RadioButton) {
                        save { it.copy(theme = mode) }
                        themes = false
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(p.theme == mode, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text(mode.label)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { themes = false }) { Text("Закрыть") } })
}

@Composable
fun Notifications(p: Prefs, save: Save, details: (() -> Unit)? = null) {
    val context = LocalContext.current
    val style = pickerStyle()
    var allowed by remember { mutableStateOf(context.notificationsAllowed()) }
    var request by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = context.notificationsAllowed()
        onPauseOrDispose {}
    }
    fun change(kind: String, on: Boolean) {
        save { current ->
            if (kind == "daily") current.copy(daily = on) else current.copy(awards = on)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted && context.notificationsAllowed()
        if (allowed) change(request, true) else denied = true
    }
    fun toggle(key: String, on: Boolean) {
        if (!on) change(key, false) else {
            request = key
            prompt = true
        }
    }
    fun systemSettings() {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    Panel {
        Option(Mark.Bell, "Ежедневная сводка", checked = p.daily, toggle = { toggle("daily", it) })
        Rule()
        Option(Mark.Watch, "Время", p.minute.clockText(), action = {
            timeDialog(context, style, p.minute) { minute -> save { it.copy(minute = minute) } }
        })
        Rule()
        Option(Mark.Cup, "Поздравления", checked = p.awards, toggle = { toggle("awards", it) })
        if (details != null) {
            Rule()
            Option(Mark.Gear, "Состав сводки", action = details)
        }
    }
    if (details == null) {
        Section("Включать в сводку")
        if (p.active.isEmpty()) Text("Включи счётчик в настройках.", color = secondary)
        else Panel {
            p.active.forEachIndexed { i, h ->
                if (i > 0) Rule()
                Option(h.mark, h.label, checked = h.inSummary, toggle = { on ->
                    save { old -> old.update(old.habits.first { it.id == h.id }.copy(inSummary = on)) }
                })
            }
        }
        if (p.summary.isEmpty() && p.daily) Text("Сводка приостановлена. Выбери хотя бы одну привычку.",
            modifier = Modifier.padding(8.dp), color = secondary)
        Text("Время местное. В режиме энергосбережения уведомления могут приходить позже.",
            modifier = Modifier.padding(start = 6.dp, top = 14.dp), color = secondary)
    }
    if (denied || (!allowed && (p.daily || p.awards))) Text("Уведомления запрещены в системе. Счётчики продолжат работать.",
        color = secondary, modifier = Modifier.padding(8.dp))
    if (details == null || denied || (!allowed && (p.daily || p.awards))) {
        TextButton(onClick = { systemSettings() }) { Text("Настройки уведомлений Android") }
    }
    if (prompt) AlertDialog(onDismissRequest = { prompt = false },
        title = { Text(if (request == "daily") "Ежедневная сводка" else "Поздравления") },
        text = { Text(if (request == "daily") "В ${p.minute.clockText()} по местному времени ты увидишь названия выбранных привычек и число полных дней. Состав можно менять в настройках."
            else "При достижении новой цели ты получишь уведомление с названием привычки и наградой.") },
        confirmButton = {
            TextButton(onClick = {
                prompt = false
                denied = false
                when {
                    Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    context.notificationsAllowed() -> change(request, true)
                    else -> { denied = true; systemSettings() }
                }
            }) { Text("Включить") }
        }, dismissButton = { TextButton(onClick = { prompt = false }) { Text("Отмена") } })
}
