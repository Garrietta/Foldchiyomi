package eu.kanade.presentation.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.math.abs

/** Follows a finger along the places of the dock. */
@Stable
internal class DockSlide(private val haptics: HapticFeedback) {
    /** Where each place is on the bar. */
    val spans = mutableStateMapOf<Int, Rect>()

    /** How far along the bar the finger is, no further than the marker can go. Null while there isn't one. */
    var finger: Float? by mutableStateOf(null)
        private set

    /** The place that the finger is on. Null while there is no finger, or while it's too far above the bar. */
    var lit: Int? by mutableStateOf(null)
        private set

    /** Every place the finger has been on since it was put down. */
    private val passed = mutableSetOf<Int?>()

    /** @param farAbove how high the finger has to be to mean none of them. */
    fun follow(position: Offset, farAbove: Float) {
        val nearest = if (position.y < farAbove) null else nearest(position.x)
        if (nearest != lit) {
            haptics.performHapticFeedback(
                if (finger == null) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick,
            )
        }
        lit = nearest
        passed += nearest
        finger = when (nearest) {
            null -> null
            else -> {
                // The marker is about as wide as the narrowest place
                val margin = spans.values.minOf { it.width } / 2f
                position.x.coerceIn(spans.values.minOf { it.left } + margin, spans.values.maxOf { it.right } - margin)
            }
        }
    }

    /**
     * Where to go when the finger is lifted, or null to stay.
     *
     * @param from the place it was at before.
     * @param speed along the bar, a second. A flick that didn't make it to the next place still goes there. Coming
     * back to the place it was at isn't one, however fast.
     */
    fun chosen(from: Int, speed: Float, flick: Float): Int? {
        val nearest = lit ?: return null
        if (passed.any { it != from } || abs(speed) < flick) return nearest
        val here = spans[from]?.center?.x ?: return nearest
        return spans.entries
            .filter { (_, span) -> if (speed > 0) span.center.x > here else span.center.x < here }
            .minByOrNull { (_, span) -> abs(span.center.x - here) }
            ?.key
            ?: nearest
    }

    fun letGo() {
        finger = null
        lit = null
        passed.clear()
    }

    /** They aren't all as wide, so it goes by where they end and not by their middle. */
    private fun nearest(x: Float): Int? {
        return spans.entries.minByOrNull { (_, span) -> abs(x - x.coerceIn(span.left, span.right)) }?.key
    }
}
