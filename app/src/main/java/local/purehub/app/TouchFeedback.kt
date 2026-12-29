package local.purehub.app

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView

// No vibration permission or flags that bypass the user's Android settings.
internal fun touchEffect(regular:Boolean=false): Int = when {
    regular -> HapticFeedbackConstants.VIRTUAL_KEY
    Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
    else -> HapticFeedbackConstants.CLOCK_TICK
}

internal enum class Feedback(private val title:Words) {
    Off(Words("Выключен","Off","Kapalı")),
    Light(Words("Лёгкий","Light","Hafif")),
    Normal(Words("Обычный","Normal","Normal"));
    val label get()=title.value
}
internal val Prefs.feedback get()=when {
    !haptic -> Feedback.Off
    regularFeedback -> Feedback.Normal
    else -> Feedback.Light
}
internal fun Prefs.withFeedback(mode:Feedback)=copy(haptic=mode!=Feedback.Off,regularFeedback=mode==Feedback.Normal)


internal class TouchGate {
    private var last = -90L
    fun accept(enabled: Boolean, now: Long): Boolean {
        if (!enabled || now - last < 90L) return false
        last = now
        return true
    }
}

@Composable
internal fun rememberSoftTap(enabled: Boolean,regular:Boolean=false): () -> Unit {
    val view = LocalView.current
    val active by rememberUpdatedState(enabled)
    val normal by rememberUpdatedState(regular)
    return remember(view) {
        val gate = TouchGate()
        val click: () -> Unit = {
            if (gate.accept(active, SystemClock.uptimeMillis())) {
                view.performHapticFeedback(touchEffect(normal))
            }
        }
        click
    }
}
