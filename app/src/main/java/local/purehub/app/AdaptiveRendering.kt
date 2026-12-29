package local.purehub.app

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat

// Internal drawing cost only. Never persisted, exported, or shown as a setting.
internal enum class DrawCost { Full, Light, Flat }
internal val LocalDrawCost = compositionLocalOf { DrawCost.Full }

internal fun budgetFloor(hardware:Boolean, hasMetrics:Boolean, lowRam:Boolean,
                         saving:Boolean, animating:Boolean): DrawCost = when {
    !animating -> DrawCost.Flat
    lowRam || saving || !hasMetrics || !hardware -> DrawCost.Light
    else -> DrawCost.Full
}

internal fun frameBudgetNs(deadline:Long, hz:Float):Long = when {
    deadline > 0L -> deadline
    hz.isFinite() && hz in 1f..1000f -> (1_000_000_000.0/hz).toLong()
    else -> 0L
}

/** Compare durations against each frame's own deadline, never assume 60 Hz.
 * All access is on the main thread. There is no sampling timer or history of inputs. */
internal class FramePolicy {
    var cost=DrawCost.Full
        private set
    private var floor=DrawCost.Full
    private var nextChange=0L
    private var frames=0
    private var slow=0
    private var bad=0
    private var good=0

    fun discardPartial() {
        frames=0
        slow=0
    }
    fun resetWindow() {
        discardPartial()
        bad=0
        good=0
    }
    private fun change(to:DrawCost,now:Long) {
        cost=to
        nextChange=now+10_000
        resetWindow()
    }
    fun constrain(minimum:DrawCost,now:Long) {
        if(floor==minimum) return
        floor=minimum
        resetWindow()
        if(cost<floor) change(floor,now)
    }
    fun pressure(now:Long)=change(DrawCost.Flat,now)

    fun record(duration:Long,budget:Long,now:Long) {
        if(duration<=0 || budget<=0) return
        frames++
        if(duration>budget) slow++
        if(frames<60) return
        bad=if(slow>6) bad+1 else 0
        good=if(slow<2) good+1 else 0
        frames=0
        slow=0
        if(now<nextChange) return
        if(bad>=2 && cost<DrawCost.Flat) change(DrawCost.entries[cost.ordinal+1],now)
        else if(good>=5 && cost>floor) change(DrawCost.entries[cost.ordinal-1],now)
    }
}

/** One observer per activity. Only consume frames in a burst of interactive work.
 * Late deliveries from the previous resume cannot start a new sample window. */
internal class AdaptiveRendering(private val host:MainActivity) {
    private val main=Handler(Looper.getMainLooper())
    private val policy=FramePolicy()
    var cost by mutableStateOf(DrawCost.Full)
        private set
    private var resumed=false
    private var observing=false
    private var hz=0f
    private var activeUntil=0L
    private var firstVsync=0L
    private var validMetrics=true
    private var invalidFrames=0
    private val displayManager by lazy { host.getSystemService(DisplayManager::class.java) }
    private val power by lazy { host.getSystemService(PowerManager::class.java) }
    private val lowRam by lazy { host.getSystemService(ActivityManager::class.java)?.isLowRamDevice ?: true }
    private val clock get()=SystemClock.uptimeMillis()

    fun input() { activeUntil=clock+1600 }
    fun boundary() {
        policy.discardPartial()
        firstVsync=System.nanoTime()
    }
    fun pressure() {
        policy.pressure(clock)
        cost=policy.cost
    }
    private fun refreshConstraints() {
        if(!resumed) return
        val rate=host.window.decorView.display?.refreshRate ?: 0f
        if(rate!=hz) {
            hz=rate
            boundary()
        }
        policy.constrain(budgetFloor(host.window.decorView.isHardwareAccelerated,
            observing && validMetrics,lowRam,power?.isPowerSaveMode==true,ValueAnimator.areAnimatorsEnabled()),clock)
        cost=policy.cost
    }
    private val frames=Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        val now=clock
        if(resumed && observing && now<=activeUntil && metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME)==0L &&
            metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)>=firstVsync) {
            val duration=metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val budget=frameBudgetNs(metrics.getMetric(FrameMetrics.DEADLINE),hz)
            if(duration<=0L || budget<=0L) {
                if(++invalidFrames==10) { validMetrics=false;refreshConstraints() }
            } else {
                invalidFrames=0
                if(!validMetrics) { validMetrics=true;refreshConstraints() }
                val previous=policy.cost
                policy.record(duration,budget,now)
                if(previous!=policy.cost) cost=policy.cost
            }
        }
    }
    private val displays=object:DisplayManager.DisplayListener {
        override fun onDisplayAdded(id:Int)=Unit
        override fun onDisplayRemoved(id:Int)=Unit
        override fun onDisplayChanged(id:Int) {
            if(resumed && host.window.decorView.display?.displayId==id) refreshConstraints()
        }
    }
    private val battery=object:BroadcastReceiver() {
        override fun onReceive(context:Context,intent:Intent)=refreshConstraints()
    }
    private val motion=object:ContentObserver(main) {
        override fun onChange(selfChange:Boolean)=refreshConstraints()
    }
    private fun attach() {
        if(!resumed || observing) return
        if(host.window.decorView.isHardwareAccelerated) {
            try {
                host.window.addOnFrameMetricsAvailableListener(frames,main)
                observing=true
            } catch (_:RuntimeException) { observing=false }
        }
        refreshConstraints()
    }
    private val attachment=object:View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view:View)=attach()
        override fun onViewDetachedFromWindow(view:View)=detach()
    }
    private fun detach() {
        if(observing) {
            observing=false
            try { host.window.removeOnFrameMetricsAvailableListener(frames) } catch (_:RuntimeException) { /* already detached */ }
        }
    }

    fun resume() {
        if(resumed) return
        resumed=true
        activeUntil=0
        policy.resetWindow()
        boundary()
        val view=host.window.decorView
        view.addOnAttachStateChangeListener(attachment)
        if(view.isAttachedToWindow) attach()
        displayManager?.registerDisplayListener(displays,main)
        ContextCompat.registerReceiver(host,battery,IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        host.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,motion)
    }
    fun pause() {
        if(!resumed) return
        resumed=false
        host.window.decorView.removeOnAttachStateChangeListener(attachment)
        detach()
        displayManager?.unregisterDisplayListener(displays)
        host.unregisterReceiver(battery)
        host.contentResolver.unregisterContentObserver(motion)
    }
}
