package eu.kanade.presentation.pile

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.kanade.presentation.design.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The pile while it's being looked through. It is spread out like a hand of cards under the finger, the comic nearest
 * to it is lifted, and letting go opens that one.
 */
@Stable
class PileState internal constructor(
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
) {
    /** 0 as a pile, 1 spread out. */
    internal val spread = Animatable(0f)

    /** The comic that would be opened. They are counted from the top of the pile. */
    var focus by mutableIntStateOf(0)
        private set

    var isOpen by mutableStateOf(false)
        private set

    /** Spread out by a tap, and so without a finger on it. */
    var staysOpen by mutableStateOf(false)
        private set

    /** The finger has gone too far away to mean any of the comics. */
    var isAway by mutableStateOf(false)
        private set

    // Where things have been laid out, in the window
    internal var page by mutableStateOf(Rect.Zero)
    internal var anchor by mutableStateOf(Rect.Zero)
    internal var geometry: PileGeometry? = null

    /** Where the pile stands on its page. */
    internal val anchorOnPage: Rect
        get() = anchor.translate(-page.topLeft)

    internal fun fromAnchor(position: Offset): Offset = position + anchor.topLeft - page.topLeft

    fun open(staysOpen: Boolean) {
        focus = 0
        isAway = false
        isOpen = true
        this.staysOpen = staysOpen
        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        scope.launch { spread.animateTo(1f, Motion.pickUp()) }
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        staysOpen = false
        scope.launch { spread.animateTo(0f, Motion.pickUp()) }
    }

    /** Moves on to whichever comic is at [position] on the page. */
    internal fun follow(position: Offset) {
        val geometry = geometry ?: return
        val away = geometry.isAway(position)
        val nearest = if (away) focus else geometry.nearest(position.x)
        if (nearest != focus || away != isAway) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        focus = nearest
        isAway = away
    }

    /** The finger is lifted. Returns the comic to open, if any. */
    internal fun letGo(): Int? {
        val chosen = focus.takeUnless { isAway }
        close()
        return chosen
    }
}

@Composable
fun rememberPileState(): PileState {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return remember(scope, haptics) { PileState(scope, haptics) }
}
