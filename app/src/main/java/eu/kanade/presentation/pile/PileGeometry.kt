package eu.kanade.presentation.pile

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/** Where a comic stands: the middle of its bottom edge, and how far it leans. */
@Immutable
internal data class Stand(val x: Float, val y: Float, val degrees: Float)

/**
 * Works out where every comic goes, as a pile and spread out. The comic on top is the rightmost one, next to the thumb,
 * and older ones are further to the left either way, so that nothing has to cross over anything else.
 */
@Immutable
internal class PileGeometry(
    private val density: Density,
    private val pageWidth: Float,
    private val anchor: Rect,
    private val count: Int,
) {
    private fun px(dp: Float) = with(density) { dp.dp.toPx() }

    private val gap: Float
    private val rightmost: Float

    /** The line that the comics stand on when they're spread out. */
    val ledge = anchor.top - px(LEDGE_ABOVE_DOCK)

    init {
        val edge = px(PAGE_EDGE)
        val width = px(COMIC_WIDTH)
        val room = (pageWidth - 2 * edge - width).coerceAtLeast(0f)
        gap = if (count > 1) min(px(WIDEST_GAP), room / (count - 1)) else 0f
        val spreadWidth = gap * (count - 1) + width
        // In the middle of the page, unless there are so few that the finger would be past the end of them
        val right = maxOf((pageWidth + spreadWidth) / 2f, min(anchor.right, pageWidth - edge))
        rightmost = right - width / 2f
    }

    /** The bottom of the text above the comics, clear of the one that's lifted. */
    val label = ledge - px(COMIC_HEIGHT * LIFTED_SCALE + LIFT + LABEL_GAP)

    fun piled(index: Int): Stand {
        val place = min(index, SHOWN_IN_PILE - 1)
        return Stand(
            x = anchor.right - px(PILED_WIDTH / 2 + place * PILED_STEP),
            y = anchor.bottom - px(PILED_ABOVE_BOTTOM),
            degrees = if (place == 0) 0f else -LEAN * place,
        )
    }

    fun spread(index: Int): Stand {
        val fromMiddle = index - (count - 1) / 2f
        return Stand(
            x = rightmost - gap * index,
            y = ledge + px(FAN_DROP) * fromMiddle * fromMiddle,
            degrees = -FAN_DEGREES * fromMiddle,
        )
    }

    fun nearest(x: Float): Int = (0 until count).minByOrNull { abs(spread(it).x - x) } ?: 0

    fun isAway(position: Offset): Boolean = position.y < label - px(AWAY_ABOVE_LABEL)

    /** Whether a tap at [position] is meant for the comics rather than for the page behind them. */
    fun isOnComics(position: Offset): Boolean {
        val reach = px(COMIC_WIDTH) / 2f
        return position.y > ledge - px(COMIC_HEIGHT * LIFTED_SCALE + LIFT) &&
            position.x > spread(count - 1).x - reach &&
            position.x < spread(0).x + reach
    }

    companion object {
        const val COMIC_WIDTH = 90f
        const val COMIC_HEIGHT = COMIC_WIDTH * 1.5f
        const val PILED_WIDTH = 38f
        const val PILED_HEIGHT = PILED_WIDTH * 1.5f
        const val PILED_SCALE = PILED_WIDTH / COMIC_WIDTH
        const val PILED_STEP = 16f
        const val LIFTED_SCALE = 1.22f
        const val LIFT = 20f
        const val SHOWN_IN_PILE = 5

        /** The room that a pile of [count] takes up in the dock. */
        fun piledWidth(count: Int): Float = PILED_WIDTH + PILED_STEP * (min(count, SHOWN_IN_PILE) - 1).coerceAtLeast(0)

        private const val PAGE_EDGE = 16f
        private const val WIDEST_GAP = 64f
        private const val LEDGE_ABOVE_DOCK = 22f
        private const val LABEL_GAP = 16f
        private const val AWAY_ABOVE_LABEL = 72f
        private const val PILED_ABOVE_BOTTOM = 1f
        private const val LEAN = 2.2f
        private const val FAN_DEGREES = 2.1f
        private const val FAN_DROP = 1.1f
    }
}
