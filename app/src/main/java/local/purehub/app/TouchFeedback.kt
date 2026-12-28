package local.purehub.app

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView

// No vibration permission or flags that bypass the user's Android settings.
internal fun touchEffect(): Int = if (Build.VERSION.SDK_INT >= 34)
    HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK

internal class TouchGate {
    private var last = -90L
    fun accept(enabled: Boolean, now: Long): Boolean {
        if (!enabled || now - last < 90L) return false
        last = now
        return true
    }
}

@Composable
internal fun rememberSoftTap(enabled: Boolean): () -> Unit {
    val view = LocalView.current
    val active by rememberUpdatedState(enabled)
    return remember(view) {
        val gate = TouchGate()
        val click: () -> Unit = {
            if (gate.accept(active, SystemClock.uptimeMillis())) {
                view.performHapticFeedback(touchEffect())
            }
        }
        click
    }
}
