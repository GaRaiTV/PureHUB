package local.purehub.app

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.launch
import java.time.Instant

const val HABIT = "habit"
const val CONFIGURE = "local.purehub.app.CHANGE_WIDGET"
private const val UPDATE = "local.purehub.app.UPDATE"
private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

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

private fun Context.openPage(habit: String?): PendingIntent {
    val intent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(HABIT, habit)
    }
    return PendingIntent.getActivity(this, habit?.let { key -> Kind.entries.indexOfFirst { it.id == key } + 1 } ?: 0, intent, FLAGS)
}

fun Context.post(message: Delivery) {
    val manager = getSystemService(NotificationManager::class.java)
    val daily = message.id == null
    val channel = if (daily) "summary" else "awards"
    manager.createNotificationChannel(NotificationChannel(channel,
        if (daily) "Ежедневная сводка" else "Награды", NotificationManager.IMPORTANCE_DEFAULT))
    val notification = Notification.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notify)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(message.body.replace("\n", " · "))
        .setStyle(Notification.BigTextStyle().bigText(message.body))
        .setContentIntent(openPage(message.id))
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true).build()
    try {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) manager.notify(message.id ?: "summary", 1, notification)
    } catch (_: SecurityException) {
        // Permission may have changed while the scheduled update was running.
    }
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
        async(context) { prefs ->
            val defaults = prefs.active.take(2).map { it.id }
            if (defaults.isEmpty()) prefs else prefs.copy(widgets = prefs.widgets +
                ids.filterNot { it in prefs.widgets }.associateWith { defaults })
        }
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        async(context) { it.copy(widgets = it.widgets - ids.toSet()) }
    }
}
class Wide : HubWidget()
class Square : HubWidget()

fun Context.widgetViews(prefs: Prefs, id: Int, wide: Boolean, now: Instant): RemoteViews {
    val rows = prefs.rows(id)
    if (rows.isEmpty()) {
        val configure = Intent(this, MainActivity::class.java).setAction(CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        return RemoteViews(packageName, R.layout.empty_widget).apply {
            setOnClickPendingIntent(R.id.pick, PendingIntent.getActivity(this@widgetViews, id, configure, FLAGS))
        }
    }
    return RemoteViews(packageName, if (wide) R.layout.wide else R.layout.square).apply {
        setViewVisibility(R.id.row2, if (rows.size == 1) View.GONE else View.VISIBLE)
        rows.forEachIndexed { index, habit ->
            val first = index == 0
            val row = if (first) R.id.row1 else R.id.row2
            val days = daysText(habit.fullDays(now))
            setTextViewText(if (first) R.id.name1 else R.id.name2, habit.kind.label)
            setTextViewText(if (first) R.id.days1 else R.id.days2, days)
            if (wide) setTextViewText(if (first) R.id.date1 else R.id.date2, habit.dateLabel)
            setContentDescription(row, listOfNotNull(habit.kind.label, days, habit.dateLabel.takeIf { wide }).joinToString(", "))
            setOnClickPendingIntent(row, openPage(habit.id))
        }
    }
}

fun Context.drawWidgets(prefs: Prefs, now: Instant) {
    val manager = AppWidgetManager.getInstance(this)
    listOf(Wide::class.java, Square::class.java).forEach { provider ->
        manager.getAppWidgetIds(ComponentName(this, provider)).forEach { id ->
            manager.updateAppWidget(id, widgetViews(prefs, id, provider == Wide::class.java, now))
        }
    }
}
