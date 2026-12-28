package local.purehub.app

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.launch
import java.time.Instant

const val HABIT = "habit"
const val CONFIGURE = "local.purehub.app.CHANGE_WIDGET"
private const val UPDATE = "local.purehub.app.UPDATE"
internal const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

fun Context.notificationsAllowed() =
    (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED) && getSystemService(NotificationManager::class.java).areNotificationsEnabled()

fun Context.schedule(due: Instant?) {
    val manager = getSystemService(AlarmManager::class.java)
    val alarm = PendingIntent.getBroadcast(this, 0, Intent(this, Wake::class.java).setAction(UPDATE), FLAGS)
    if (due == null) manager.cancel(alarm) else {
        // Inexact, one-shot. Android may batch it in Doze. AlarmManager replaces the same PendingIntent.
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.toEpochMilli(), alarm)
    }
}

internal fun Context.openPage(habit: String?): PendingIntent {
    val intent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(HABIT, habit)
        data = android.net.Uri.Builder().scheme("purehub").authority("open").appendPath(habit ?: "summary").build()
    }
    return PendingIntent.getActivity(this, 0, intent, FLAGS)
}

fun Context.post(message: Delivery, habit: Habit? = null): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    val (channel,label) = if(message.reminder) "habits" to loc("Привычки","Habits","Alışkanlıklar") else when(message.id) {
        null -> "summary" to loc("Ежедневная сводка","Daily summary","Günlük özet")
        TIMER_ID -> "timer" to loc("Завершение таймера","Timer completion","Zamanlayıcı bitişi")
        else -> "awards" to loc("Награды","Awards","Ödüller")
    }
    manager.createNotificationChannel(NotificationChannel(channel,label,NotificationManager.IMPORTANCE_DEFAULT))
    if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
    val notification = Notification.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notify)
        .apply { if(habit!=null) setLargeIcon(habit.artwork(light=false, notification=true)) }
        .setContentTitle(getString(R.string.app_name))
        .setContentText(message.body.replace("\n", " · "))
        .setStyle(Notification.BigTextStyle().bigText(message.body))
        .setContentIntent(openPage(message.id))
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true).build()
    try {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) {
            manager.notify(message.id ?: "summary", if(message.reminder) 2 else 1, notification)
            return true
        }
    } catch (_: SecurityException) {
        // Permission may have changed while the scheduled update was running.
    }
    return false
}

private fun BroadcastReceiver.async(context: Context, edit: Edit = { it }) {
    val result = goAsync()
    val app = context.applicationContext as HubApp
    app.io.launch {
        try { app.sync(edit) } finally { result?.finish() }
    }
}

class Wake : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            UPDATE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> async(context)
        }
    }
}

open class HubWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val format=widgetTypes.getValue(javaClass)
        async(context) { prefs ->
            val defaults=prefs.active.take(format.slots).map { it.id }
            if (defaults.isEmpty() && format.slots>0) prefs else ids.fold(prefs) { state,id ->
                val look=state.looks[id] ?: WidgetLook()
                // Keep both the existing order and temporarily disabled rows on refresh.
                state.copy(widgets=state.widgets+(id to (state.widgets[id] ?: defaults)),
                    looks=state.looks+(id to look.copy(format=format)))
            }
        }
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        async(context) { it.copy(widgets = it.widgets - ids.toSet(), looks = it.looks - ids.toSet()) }
    }
}
class Wide : HubWidget()
class Square : HubWidget()
class Tiny : HubWidget()
class CompactWidget : HubWidget()
class Strip : HubWidget()
class Large : HubWidget()
class CircleWidget : HubWidget()
class TimerWidget : HubWidget()

val widgetTypes: Map<Class<out HubWidget>, WidgetFormat> = linkedMapOf(
    Tiny::class.java to WidgetFormat.Tiny,
    CompactWidget::class.java to WidgetFormat.Pair,
    Square::class.java to WidgetFormat.Square,
    CircleWidget::class.java to WidgetFormat.Ring,
    Strip::class.java to WidgetFormat.Strip,
    Wide::class.java to WidgetFormat.Wide,
    Large::class.java to WidgetFormat.Large,
    TimerWidget::class.java to WidgetFormat.Timer
)

fun Context.drawWidgets(prefs: Prefs, now: Instant) {
    val manager = AppWidgetManager.getInstance(this)
    widgetTypes.forEach { (provider,format) ->
        manager.getAppWidgetIds(ComponentName(this, provider)).forEach { id ->
            manager.updateAppWidget(id, widgetViews(prefs,id,format,now))
        }
    }
}
