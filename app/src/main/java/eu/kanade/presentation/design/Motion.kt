package eu.kanade.presentation.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Everything in the app is made of paper or card and is moved by a hand, so there are three ways to move: something is
 * picked up, it's set down, or it's turned over. Nothing bounces, and nothing moves that wasn't touched.
 */
object Motion {
    /** Off the mark at once, and slower and slower until it stands. */
    private val SetDownEasing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)

    /** A page takes a moment to come away, and falls the rest of the way. */
    private val TurnEasing = CubicBezierEasing(0.45f, 0.05f, 0.25f, 1f)

    /** Following a finger. Not a set time, since the finger won't wait for it. */
    fun <T> pickUp(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 520f)

    fun <T> setDown(): FiniteAnimationSpec<T> = tween(durationMillis = 420, easing = SetDownEasing)

    fun <T> turn(): FiniteAnimationSpec<T> = tween(durationMillis = 850, easing = TurnEasing)

    /** For the background, which only ever fades. */
    fun <T> fade(): FiniteAnimationSpec<T> = tween(durationMillis = 180)
}
