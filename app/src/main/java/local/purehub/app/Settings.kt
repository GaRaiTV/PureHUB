package local.purehub.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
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
           enabled: Boolean = true, iconTint: androidx.compose.ui.graphics.Color = ink, feedback: Boolean = true, toggle: ((Boolean) -> Unit)? = null, action: (() -> Unit)? = null) {
    val tap: () -> Unit = if(feedback) pulse() else ({})
    val switchOnly = action == null && toggle != null && checked != null
    val whole = if (switchOnly) Modifier.toggleable(checked!!, enabled, Role.Switch) { tap(); toggle!!(it) }
        else if (action != null && checked == null) Modifier.clickable(role = Role.Button) { tap(); action() } else Modifier
    val label = if (checked != null && action != null) Modifier.clickable(role = Role.Button,
        onClickLabel = loc("Изменить дату и время","Change date and time","Tarih ve saati değiştir")) { tap(); action() } else Modifier
    Row(Modifier.fillMaxWidth().then(whole).alpha(if (enabled) 1f else .52f).padding(horizontal = 12.dp)
        .heightIn(min = 51.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(label).heightIn(min = 50.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Glyph(icon, 23.dp, iconTint)
            Spacer(Modifier.width(14.dp))
            if (value != null && (LocalDensity.current.fontScale > 1.22f || value.length+title.length>26)) {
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
                .semantics { contentDescription = loc("Счётчик — $title","Counter — $title","Sayaç — $title") }
                .toggleable(checked, enabled, Role.Switch) { tap(); toggle(!checked) }
            Box(Modifier.then(switch).size(52.dp, 48.dp), contentAlignment = Alignment.Center) {
                val offset by animateDpAsState(if (checked) 24.dp else 3.dp, label = title)
                val glass=LocalAppearance.current
                val sheen=if(glass.glass && !glass.reducedEffects) glass.shine*.003f else 0f
                Box(Modifier.size(49.dp,28.dp).background(if(checked) accent else ink.copy(.24f),CircleShape)
                    .then(if(sheen>0) Modifier.border(1.dp,androidx.compose.ui.graphics.Color.White.copy(sheen),CircleShape) else Modifier)) {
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
fun Preferences(p: Prefs, save: Save, editor: (String, Boolean) -> Unit, bottom: Dp = 0.dp, customize: (() -> Unit)? = null, open: ((Extra)->Unit)?=null, notify: () -> Unit) {
    var restore by rememberSaveable { mutableStateOf(false) }
    val restoreLabel=loc("Восстановить стандартные настройки","Restore defaults","Varsayılan ayarları geri yükle")
    if(restore) AlertDialog(onDismissRequest={restore=false}, title={Text(restoreLabel+"?")},
        text={Text(loc("Вернутся системная тема, белое стекло, стандартные карточки главной, плавная анимация и лёгкий отклик. Данные, защита, виджеты и уведомления сохранятся.",
            "Reset the theme, glass, home cards, animation and touch feedback. Your data, lock, widgets and alerts stay intact.",
            "Tema, cam, ana sayfa kartları, animasyon ve dokunma geri bildirimi sıfırlanır. Veriler, kilit, widget’lar ve bildirimler korunur."))},
        confirmButton={TextButton(onClick={ restore=false;save { it.standardDesign() } }) { Text(loc("Восстановить","Restore","Geri yükle")) }},
        dismissButton={TextButton(onClick={restore=false}) { Text(loc("Отмена","Cancel","İptal")) }})
    var privacy by rememberSaveable { mutableStateOf(false) }
    var themes by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(tabScroll())) {
        Heading(loc("Настройки","Settings","Ayarlar"))
        Panel {
            Option(Mark.Target,loc("Счётчики · ${p.active.size} из $MAX_COUNTERS","Counters · ${p.active.size} of $MAX_COUNTERS","Sayaçlar · ${p.active.size} / $MAX_COUNTERS"),action={ open?.invoke(Extra.Counters) })
            Rule()
            Option(Mark.Bell,loc("Уведомления","Notifications","Bildirimler"),action=notify)
            if(open!=null) {
                Rule()
                Option(Mark.Widget,loc("Виджеты","Widgets","Widget’lar"),action={ open(Extra.Gallery) })
            }
        }
        Section(loc("Оформление","Appearance","Görünüm"))
        Panel {
            Option(Mark.Moon, loc("Тема","Theme","Tema"), p.theme.label, action = { themes = true })
            Rule()
            if (customize!=null) {
                Option(Mark.Palette,loc("Персонализация","Personalisation","Kişiselleştirme"),
                    value=if(p.appearance.glass) loc("Жидкое стекло","Liquid glass","Sıvı cam") else null,action=customize)
                Rule()
            }
            FeedbackOption(p,save)
            Rule()
            LanguageOption()
            Rule()
            Option(Mark.Refresh,restoreLabel,action={restore=true})
        }
        Section(loc("Безопасность","Security","Güvenlik"))
        Panel { ProtectionOption() }
        Section(loc("Резервная копия","Backup","Yedekleme"))
        BackupControls()
        AutoBackupOption()
        Spacer(Modifier.height(12.dp))
        Panel {
            Option(Mark.Info,loc("О приложении","About","Uygulama hakkında"),action={open?.invoke(Extra.About)})
            Rule()
            Option(Mark.Tea,loc("Поддержать автора","Support the creator","Geliştiriciyi destekle"),
                loc("На чай","Buy me a tea","Çay ısmarla"),action={open?.invoke(Extra.Support)})
        }
        TextButton(onClick = { privacy = true }) { Text(loc("Политика конфиденциальности","Privacy policy","Gizlilik politikası")) }
        Text(loc("PureHUB — личный дневник. Приложение не является медицинским изделием, не ставит диагнозов и не назначает лечение. По вопросам здоровья обращайтесь к врачу.","PureHUB is a personal journal. It is not a medical device and does not diagnose or prescribe treatment. Consult a doctor about your health.","PureHUB kişisel bir günlüktür. Tıbbi cihaz değildir, teşhis koymaz veya tedavi önermez. Sağlık sorunları için doktora danış."),
            color = secondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 6.dp))
        Spacer(Modifier.height(bottom + 12.dp))
    }
    if (privacy) {
        val context = LocalContext.current
        val policy = remember {
            context.assets.open(loc("privacy.md","privacy-en.md","privacy-tr.md")).bufferedReader().use { it.readText() }
                .substringAfter("\n").trim().replace("## ", "")
        }
        AlertDialog(onDismissRequest = { privacy = false },
            title = { Text(loc("Конфиденциальность","Privacy","Gizlilik")) },
            text = { Text(policy, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { privacy = false }) { Text(loc("Закрыть","Close","Kapat")) } })
    }
    if (themes) AlertDialog(onDismissRequest = { themes = false }, title = { Text(loc("Тема","Theme","Tema")) },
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
        }, confirmButton = { TextButton(onClick = { themes = false }) { Text(loc("Закрыть","Close","Kapat")) } })
}


@Composable
private fun FeedbackOption(p:Prefs,save:Save) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val title=loc("Виброотклик","Haptic feedback","Titreşim")
    val view=androidx.compose.ui.platform.LocalView.current
    Option(Mark.Phone,title,p.feedback.label,feedback=false,action={visible=true})
    if(visible) AlertDialog(onDismissRequest={visible=false},title={ Text(title) },
        text={
            Column(Modifier.selectableGroup()) {
                Feedback.entries.forEach { level ->
                    Row(Modifier.fillMaxWidth().selectable(p.feedback==level,role=Role.RadioButton) {
                        if(level!=Feedback.Off) view.performHapticFeedback(touchEffect(level==Feedback.Normal))
                        if(level!=p.feedback) save { it.withFeedback(level) }
                        visible=false
                    }.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(p.feedback==level,onClick=null)
                        Spacer(Modifier.width(10.dp))
                        Text(level.label)
                    }
                }
            }
        },confirmButton={TextButton(onClick={visible=false}) {Text(loc("Закрыть","Close","Kapat"))}})
}

@Composable
fun CounterManager(p:Prefs,save:Save,editor:(String,Boolean)->Unit,back:()->Unit) {
    TopBar(back=back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=LocalDockOverlay.current+16.dp)) {
        Heading(loc("Счётчики","Counters","Sayaçlar"))
        Text(loc("Выбери привычку или добавь свою. Коснись названия, чтобы изменить дату. Выключение сохраняет историю.","Choose a habit or add your own. Tap its name to edit the date. Turning it off keeps your history.","Bir alışkanlık seç veya kendin ekle. Tarihi değiştirmek için ada dokun. Kapatınca geçmiş korunur."),
            color=secondary,modifier=Modifier.padding(horizontal=6.dp))
        Section(loc("Активно · ${p.active.size} из $MAX_COUNTERS","Active · ${p.active.size} of $MAX_COUNTERS","Etkin · ${p.active.size} / $MAX_COUNTERS"))
        Panel {
            p.habits.sortedByDescending { it.active }.forEachIndexed { i, habit ->
                if (i > 0) Rule()
                Option(habit.mark, habit.label, iconTint=habit.tint, checked = habit.active,
                    enabled = habit.active || p.active.size < MAX_COUNTERS,
                    action = { editor(habit.id, habit.epoch == null) }, toggle = { enabled ->
                        if (habit.epoch == null && enabled) editor(habit.id, true)
                        else save { old ->
                            old.update(old.habits.first { it.id == habit.id }.copy(enabled = enabled))
                        }
                    })
            }
            if (p.canAdd) {
                Rule()
                Option(Mark.Plus,loc("Своя привычка","Custom habit","Kendi alışkanlığım"),action={ editor(NEW_COUNTER,true) })
            }
        }
        if (!p.canAdd) Text(if (p.active.size==MAX_COUNTERS)
            loc("Можно включить пять счётчиков. Чтобы выбрать другой, выключи один из активных.","You can have five active counters. Turn one off to enable a different one.","Beş etkin sayaç kullanabilirsin. Başka birini açmak için birini kapat.")
            else loc("Уже сохранено пять своих счётчиков. Чтобы добавить новый, удали один из них.","You have five custom counters. Delete one before adding another.","Beş özel sayacın var. Yeni bir tane eklemek için birini sil."),
            modifier=Modifier.padding(8.dp),fontSize=14.sp,color=secondary)
    }
}

private enum class EventPage { Summary, Awards, Habits, Timer }

@Composable
fun NotificationCenter(stored:Prefs,commit:Save,back:()->Unit) {
    val initial=remember { AlertDraft(stored) }
    var changes by draft(initial)
    val p=changes.applyTo(stored)
    val dirty=changes!=initial
    fun save(edit:Edit) { changes=AlertDraft(edit(changes.applyTo(stored))) }
    val context=LocalContext.current
    val style=pickerStyle()
    var page by rememberSaveable { mutableStateOf<EventPage?>(null) }
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    val habit=p.active.find { it.id==id }
    val leave:()->Unit={ if(id!=null) id=null else if(page!=null) page=null else back() }
    val up=guardedBack(dirty && page==null,leave,tabDirty=dirty)
    var allowed by remember { mutableStateOf(context.notificationsAllowed()) }
    var request by rememberSaveable { mutableStateOf("") }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { allowed=context.notificationsAllowed(); onPauseOrDispose {} }
    fun change(key:String,on:Boolean) {
        save { state -> when(key) {
            "summary" -> state.copy(daily=on)
            "awards" -> state.copy(awards=on)
            TIMER_ID -> state.copy(countdown=state.countdown?.copy(notify=on))
            else -> state.editHabit(key) { it.copy(alerts=it.alerts.copy(reminder=on)) }
        } }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed=granted && context.notificationsAllowed()
        if(allowed) change(request,true) else denied=true
    }
    fun toggle(key:String,on:Boolean) {
        if(!on || context.notificationsAllowed()) { change(key,on);return }
        request=key
        if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=
            android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else denied=true
    }
    fun edit(h:Habit,f:(AlertOptions)->AlertOptions) {
        save { state -> state.editHabit(h.id) { it.copy(alerts=f(it.alerts)) } }
    }
    TopBar(back=up)
    FormViewport(actions={
        if(page!=null || dirty) EditActions(dirty,back) {
            val saved=changes
            commit { saved.applyTo(it) }
            back()
        }
    }) { space ->
        key(page,id) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=space+18.dp)) {
                Heading(when(page) {
                    null -> loc("Уведомления","Notifications","Bildirimler")
                    EventPage.Summary -> loc("Ежедневная сводка","Daily summary","Günlük özet")
                    EventPage.Awards -> loc("Поздравления","Congratulations","Tebrikler")
                    EventPage.Habits -> loc("Привычки","Habits","Alışkanlıklar")
                    EventPage.Timer -> loc("Таймер","Timer","Zamanlayıcı")
                })
                val off=loc("Выкл.","Off","Kapalı")
                val on=loc("Вкл.","On","Açık")
                when(page) {
                    null -> Panel {
                        Option(Mark.Sun,loc("Ежедневная сводка","Daily summary","Günlük özet"),if(p.daily) p.minute.clockText() else off,action={page=EventPage.Summary})
                        Rule()
                        Option(Mark.Cup,loc("Поздравления","Congratulations","Tebrikler"),if(p.awards) on else off,action={page=EventPage.Awards})
                        Rule()
                        Option(Mark.Bell,loc("Привычки","Habits","Alışkanlıklar"),p.active.count { it.alerts.reminder }.toString(),action={page=EventPage.Habits})
                        Rule()
                        Option(Mark.Timer,loc("Таймер","Timer","Zamanlayıcı"),if(p.countdown?.notify==true) on else off,action={page=EventPage.Timer})
                    }
                    EventPage.Summary -> {
                        Panel {
                            Option(Mark.Sun,loc("Включить сводку","Enable summary","Özeti aç"),checked=p.daily,toggle={toggle("summary",it)})
                            Rule()
                            Option(Mark.Watch,loc("Время","Time","Saat"),p.minute.clockText(),action={
                                timeDialog(context,style,p.minute) { n -> save { it.copy(minute=n) } }
                            })
                        }
                        Section(loc("Состав сводки","Include in summary","Özete dahil et"))
                        Panel {
                            p.active.forEachIndexed { i,h ->
                                if(i>0) Rule()
                                Option(h.mark,h.label,iconTint=h.tint,checked=h.inSummary,toggle={ value ->
                                    save { state -> state.editHabit(h.id) { it.copy(inSummary=value) } }
                                })
                            }
                        }
                        if(p.summary.isEmpty()) Section(loc("Сводка приостановлена. Выбери хотя бы одну привычку.","Summary paused. Choose at least one habit.","Özet duraklatıldı. En az bir alışkanlık seç."))
                    }
                    EventPage.Awards -> {
                        Panel { Option(Mark.Cup,loc("Получать поздравления","Send congratulations","Tebrikleri al"),checked=p.awards,toggle={toggle("awards",it)}) }
                        if (habit==null) {
                            Section(loc("События по привычкам","Events by habit","Alışkanlığa göre olaylar"))
                            Panel {
                                p.active.forEachIndexed { i,h ->
                                    if(i>0) Rule()
                                    Option(h.mark,h.label,iconTint=h.tint,action={id=h.id})
                                }
                            }
                        } else {
                            Section(habit.label,habit)
                            val a=habit.alerts
                            Panel {
                                Option(Mark.Target,loc("Личная цель","Personal goal","Kişisel hedef"),checked=a.personal,toggle={ value -> edit(habit) { it.copy(personal=value) } })
                                Rule()
                                Option(Mark.Medal,loc("Награды за серию","Streak awards","Seri ödülleri"),checked=a.awards,toggle={ value -> edit(habit) { it.copy(awards=value) } })
                                if(a.awards) listOf(loc("1 день","1 day","1 gün"),loc("7 дней","7 days","7 gün"),loc("30 дней","30 days","30 gün"),loc("90 дней","90 days","90 gün"),loc("180 дней","180 days","180 gün"),loc("Годовщины","Anniversaries","Yıl dönümleri"),loc("1000 дней","1000 days","1000 gün"))
                                    .forEachIndexed { index,name ->
                                        Rule()
                                        Option(badges[index],name,checked=index !in a.disabled,toggle={ value ->
                                            edit(habit) { it.copy(disabled=if(value) it.disabled-index else it.disabled+index) }
                                        })
                                    }
                            }
                        }
                    }
                    EventPage.Habits -> if(habit==null) {
                        Text(loc("Для каждой привычки можно выбрать время и дни напоминаний.","Set a reminder time and weekdays for each habit.","Her alışkanlık için hatırlatma saatini ve günlerini seç."),color=secondary,modifier=Modifier.padding(6.dp))
                        Panel {
                            p.active.forEachIndexed { i,h ->
                                if(i>0) Rule()
                                Option(h.mark,h.label,if(h.alerts.reminder) h.alerts.minute.clockText() else off,iconTint=h.tint,action={id=h.id})
                            }
                        }
                    } else {
                        val a=habit.alerts
                        Section(habit.label,habit)
                        Panel {
                            Option(Mark.Bell,loc("Напоминание","Reminder","Hatırlatma"),checked=a.reminder,toggle={toggle(habit.id,it)})
                            Rule()
                            Option(Mark.Watch,loc("Время","Time","Saat"),a.minute.clockText(),action={
                                timeDialog(context,style,a.minute) { n -> edit(habit) { it.copy(minute=n) } }
                            })
                        }
                        Section(loc("Дни недели","Days of the week","Haftanın günleri"))
                        Panel {
                            (1..7).forEach { day ->
                                if(day!=1) Rule()
                                val dayName=java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.FULL,appLocale).replaceFirstChar { it.uppercase(appLocale) }
                                val selected=day in a.weekdays
                                Option(Mark.Calendar,dayName,checked=selected,enabled=!selected || a.weekdays.size>1,toggle={ value ->
                                    edit(habit) {
                                        val days=if(value) it.weekdays+day else it.weekdays-day
                                        if(days.isEmpty()) it else it.copy(weekdays=days)
                                    }
                                })
                            }
                        }
                    }
                    EventPage.Timer -> {
                        val timer=p.countdown
                        if(timer==null) Section(loc("Создай событие во вкладке «Таймер».","Create an event in the Timer tab.","Zamanlayıcı sekmesinde etkinlik oluştur."))
                        else {
                            Section(timer.title)
                            Panel { Option(Mark.Timer,loc("Уведомить о финише","Notify at finish","Bitince bildir"),checked=timer.notify,toggle={toggle(TIMER_ID,it)}) }
                        }
                    }
                }
                if(p.active.isEmpty() && page!=EventPage.Timer) Section(loc("Включи счётчик в настройках.","Enable a counter in Settings.","Ayarlardan bir sayaç aç."))
                if(denied || !allowed && (p.daily || p.awards || p.active.any { it.alerts.reminder } || p.countdown?.notify==true))
                    Section(loc("Уведомления запрещены в системе. Счётчики продолжат работать.","Notifications are disabled in Android. Tracking continues.","Android bildirimleri kapalı. Sayaçlar çalışmaya devam edecek."))
                if(page==null || denied || !allowed) {
                    Section(loc("Время местное. В режиме энергосбережения уведомления могут приходить позже.","Times are local. Battery saving may delay notifications.","Saatler yereldir. Güç tasarrufu bildirimleri geciktirebilir."))
                    TextButton(onClick={context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))}) { Text(loc("Настройки уведомлений Android","Android notification settings","Android bildirim ayarları")) }
                }
            }
        }
    }
}
