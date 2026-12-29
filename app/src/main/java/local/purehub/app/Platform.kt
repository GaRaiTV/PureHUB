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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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

internal const val ROUTE="destination"
internal fun Context.openPage(habit: String?, route:Extra?=null): PendingIntent {
    val intent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(HABIT, habit)
        if(route!=null) { putExtra(ROUTE,route.name);action="local.purehub.open."+route.name }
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
        .setContentIntent(openPage(message.id,if(!message.reminder && message.id!=null && message.id!=TIMER_ID) Extra.Achievements else null))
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

private fun BroadcastReceiver.async(context: Context, requested:Set<Int>?=null,forceAlarm:Boolean=false,edit: Edit = { it }) {
    val result = goAsync()
    val app = context.applicationContext as HubApp
    app.io.launch {
        try { app.refresh(requested,edit,forceAlarm) } finally { result?.finish() }
    }
}

class Wake : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            UPDATE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> async(context,forceAlarm=true)
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> {
                (context.applicationContext as HubApp).wallRevision.intValue++
                async(context,forceAlarm=true)
            }
        }
    }
}

open class HubWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val format=widgetTypes.getValue(javaClass)
        async(context,ids.toSet()) { prefs ->
            val defaults=prefs.active.take(format.slots).map { it.id }
            if (defaults.isEmpty() && format.slots>0) prefs else ids.fold(prefs) { state,id ->
                val look=state.looks[id] ?: newLook(format)
                // Keep both the existing order and temporarily disabled rows on refresh.
                state.copy(widgets=state.widgets+(id to (state.widgets[id] ?: defaults)),
                    looks=state.looks+(id to look.copy(format=format)))
            }
        }
    }
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle) {
        async(context,setOf(id))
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
class QuoteWidget : HubWidget()

// The launcher supplies the new id. The remaining configuration travels only
// in a one-shot PendingIntent addressed to our own non-exported receiver.
internal fun Context.pinWidget(ids:List<String>,look:WidgetLook):Boolean {
    val manager=AppWidgetManager.getInstance(this)
    if(!manager.isRequestPinAppWidgetSupported) return false
    val provider=widgetTypes.entries.first { it.value==look.format }.key
    val intent=Intent(this,PinResult::class.java).setAction("local.purehub.PIN."+java.util.UUID.randomUUID())
        .putStringArrayListExtra("ids",ArrayList(ids)).putExtra("look",Json.encodeToString(look))
    val flags=PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
    val callback=PendingIntent.getBroadcast(this,0,intent,flags)
    return manager.requestPinAppWidget(ComponentName(this,provider),null,callback).also { if(!it) callback.cancel() }
}

class PinResult:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,0)
        val look=runCatching { Json.decodeFromString<WidgetLook>(intent.getStringExtra("look") ?: return) }.getOrNull() ?: return
        val ids=intent.getStringArrayListExtra("ids") ?: return
        val owner=AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider ?: return
        if(owner.packageName!=context.packageName || widgetTypes.none { it.key.name==owner.className && it.value==look.format }) return
        async(context) { it.configure(id,ids,look) }
    }
}

val widgetTypes: Map<Class<out HubWidget>, WidgetFormat> = linkedMapOf(
    Tiny::class.java to WidgetFormat.Tiny,
    CompactWidget::class.java to WidgetFormat.Pair,
    Square::class.java to WidgetFormat.Square,
    CircleWidget::class.java to WidgetFormat.Ring,
    Strip::class.java to WidgetFormat.Strip,
    Wide::class.java to WidgetFormat.Wide,
    Large::class.java to WidgetFormat.Large,
    TimerWidget::class.java to WidgetFormat.Timer,
    QuoteWidget::class.java to WidgetFormat.Quote
)

// Keep only visible fields. Private journal entries, reasons and letters are
// never copied into the render cache. A provider refresh always bypasses it.
internal data class WidgetRow(val id:String,val label:String,val epoch:Long?,val zone:String,
    val days:Long,val style:CounterStyle,val scale:Scale,val goal:Int?,val date:Long?)
internal data class WidgetSnapshot(val format:WidgetFormat,val look:WidgetLook?,val size:WidgetSize,
    val locale:Language,val scale:Float,val rows:List<WidgetRow>,val event:Countdown?,
    val timerLabel:TimerLabel?,val ringCount:Long?,val ringArc:Int?)
internal fun Prefs.widgetSnapshot(id:Int,f:WidgetFormat,size:WidgetSize,fontScale:Float,now:Instant):WidgetSnapshot {
    val event=countdown.takeIf { f==WidgetFormat.Timer }
    val selected=rows(id).take(f.slots)
    val fields=selected.map { h ->
        WidgetRow(h.id,h.label,h.epoch,h.zone,h.fullDays(now),h.style,h.scale,h.journal.target,
            if(f==WidgetFormat.Quote) h.at(now.epochSecond).toLocalDate().toEpochDay() else null)
    }
    val timer=event?.let { timerLabel(it,now) }
    val ring=if(f==WidgetFormat.Ring) selected.firstOrNull()?.reading(now) else null
    return WidgetSnapshot(f,looks[id],size,language,fontScale,fields,event,timer,ring?.count,ring?.arcTenths)
}

internal fun HubApp.drawWidgets(prefs: Prefs, now: Instant,requested:Set<Int> = emptySet()) {
    val live=mutableSetOf<Int>()
    val manager = AppWidgetManager.getInstance(this)
    widgetTypes.forEach { (provider,format) ->
        val ids=try { manager.getAppWidgetIds(ComponentName(this,provider)) } catch (_:RuntimeException) { return@forEach }
        for(id in ids) {
            live+=id
            // A removed host or a bad bitmap must not block the other instances or alerts.
            try {
                val metrics=widgetSize(id,format)
                val key=prefs.widgetSnapshot(id,format,metrics,resources.configuration.fontScale,now)
                if(id !in requested && rendered[id]==key) continue
                manager.updateAppWidget(id,widgetViews(prefs,id,format,now,size=metrics))
                rendered[id]=key
            } catch (_:RuntimeException) {
                rendered.remove(id)
                try { manager.updateAppWidget(id,emptyWidget(id)) } catch (_:RuntimeException) { /* host disconnected */ }
            }
        }
    }
    rendered.keys.retainAll(live)
}
