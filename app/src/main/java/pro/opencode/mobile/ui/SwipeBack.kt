package pro.opencode.mobile.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Swipe from the left screen edge to go back. Observes touch events in the Initial pass, so
 * vertical lists and horizontal scrollers that start away from the edge keep working normally.
 */
fun Modifier.edgeSwipeBack(enabled: Boolean = true, onBack: () -> Unit): Modifier =
    if (!enabled) this else this.pointerInput(enabled) {
        val edge = 30.dp.toPx()
        val width = size.width
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x > edge) return@awaitEachGesture
            var fired = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dx = change.position.x - down.position.x
                if (dx > width * 0.22f) {
                    fired = true
                    break
                }
                if (dx < -edge) break
            }
            if (fired) onBack()
        }
    }
