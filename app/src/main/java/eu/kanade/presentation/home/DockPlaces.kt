package eu.kanade.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.scene.SceneColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The places there are to go.
 *
 * - A tap goes to one.
 * - Sliding along them, or holding one, takes the marker with the finger. Letting go goes to where it is, and letting
 *   go far above them stays where you were.
 * - A flick goes to the next one along.
 */
@Composable
internal fun DockPlaces(places: List<DockPlace>, isDark: Boolean, showsName: Boolean, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val slide = remember(haptics) { DockSlide(haptics) }
    val currentPlaces by rememberUpdatedState(places)
    val selected = places.indexOfFirst { it.isSelected }.coerceAtLeast(0)
    val lit = slide.lit ?: selected

    val background by animateColorAsState(if (isDark) DarkDock else LightDock, label = "dock")
    val markerColor by animateColorAsState(if (isDark) DarkMarker else LightMarker, label = "marker")
    val marker = slide.spans[lit]?.let { place ->
        Marker(
            // Under the finger while there is one, and around its place otherwise
            center = animateFloatAsState(slide.finger ?: place.center.x, Motion.pickUp(), label = "markerCenter"),
            width = animateFloatAsState(place.width, Motion.pickUp(), label = "markerWidth"),
        )
    }
    Box(modifier = modifier) {
        Surface(
            shape = Corners.Button,
            color = background,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .padding(Space.Small)
                    .drawBehind {
                        if (marker == null) return@drawBehind
                        val width = marker.width.value
                        drawRoundRect(
                            color = markerColor,
                            topLeft = Offset(marker.center.value - width / 2f, 0f),
                            size = Size(width, size.height),
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                    .pointerInput(slide) {
                        slideAlong(slide, selected = { currentPlaces.indexOfFirst { it.isSelected } }) { index ->
                            currentPlaces.getOrNull(index)?.onClick?.invoke()
                        }
                    }
                    .selectableGroup(),
            ) {
                places.forEachIndexed { index, place ->
                    Place(
                        place = place,
                        isLit = index == lit,
                        isDark = isDark,
                        showsName = showsName && place.isSelected,
                        modifier = Modifier.onPlaced { slide.spans[index] = it.boundsInParent() },
                    )
                }
            }
        }
        if (marker != null) NameAbove(places[lit].label, isVisible = slide.lit != null, center = marker.center)
    }
}

private class Marker(val center: State<Float>, val width: State<Float>)

/** What the place under the finger is called, above it, where the finger doesn't cover it. */
@Composable
private fun NameAbove(name: String, isVisible: Boolean, center: State<Float>) {
    AnimatedVisibility(
        visible = isVisible,
        modifier = Modifier
            // Takes up no room, so that the dock doesn't move
            .layout { measurable, _ ->
                val label = measurable.measure(Constraints())
                layout(0, 0) {
                    label.place(
                        x = (center.value + Space.Small.toPx() - label.width / 2f).roundToInt(),
                        y = -label.height - Space.Near.roundToPx(),
                    )
                }
            }
            .clearAndSetSemantics {},
        enter = fadeIn(Motion.fade()),
        exit = fadeOut(Motion.fade()),
    ) {
        Text(
            text = name,
            modifier = Modifier
                .shadow(6.dp, Corners.Card)
                .background(SceneColors.Paper)
                .padding(horizontal = Space.Near, vertical = Space.Small),
            color = SceneColors.Ink,
            style = Print.Tag,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Place(
    place: DockPlace,
    isLit: Boolean,
    isDark: Boolean,
    showsName: Boolean,
    modifier: Modifier = Modifier,
) {
    val foreground by animateColorAsState(
        when {
            isDark && isLit -> Color.White
            isDark -> Color(0xFFC9CBD1)
            isLit -> Color(0xFF0E3F6D)
            else -> Color(0xFF4B4E55)
        },
        label = "placeIcon",
    )
    Row(
        modifier = modifier
            .height(PlaceHeight)
            .widthIn(min = PlaceWidth)
            .clip(Corners.Button)
            .selectable(selected = place.isSelected, role = Role.Tab, onClick = place.onClick)
            .semantics { contentDescription = listOfNotNull(place.label, place.badgeDescription).joinToString() }
            .padding(horizontal = Space.Medium),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Icon(imageVector = place.icon, contentDescription = null, tint = foreground)
            if (place.badge?.isEmpty() == true) {
                Badge(
                    // Clear of the icon, which may be nothing but three dots itself
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clearAndSetSemantics {},
                    containerColor = if (isDark) Color(0xFF7DB8F0) else SceneColors.Blue,
                )
            } else if (place.badge != null) {
                Badge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 13.dp)
                        .clearAndSetSemantics {},
                    containerColor = SceneColors.Blue,
                    contentColor = Color.White,
                ) {
                    Text(text = place.badge, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        AnimatedVisibility(visible = showsName) {
            Text(
                text = place.label,
                modifier = Modifier
                    .padding(start = Space.Near)
                    .clearAndSetSemantics {},
                color = foreground,
                style = Print.Detail,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private suspend fun PointerInputScope.slideAlong(
    slide: DockSlide,
    selected: () -> Int,
    onChoose: (Int) -> Unit,
) = awaitEachGesture {
    // Looked at before the places see it, so that a slide isn't a tap on the place it started on as well
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val velocity = VelocityTracker().apply { addPointerInputChange(down) }
    var position = down.position
    val isSliding = withTimeoutOrNull(HOLD_MILLIS) {
        var moves: Boolean? = null
        while (moves == null) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            if (change == null || change.changedToUp()) {
                moves = false
            } else {
                velocity.addPointerInputChange(change)
                position = change.position
                if ((position - down.position).getDistance() > viewConfiguration.touchSlop) moves = true
            }
        }
        moves
    } ?: true
    if (!isSliding) return@awaitEachGesture

    val from = selected()
    val farAbove = -AWAY_ABOVE.toPx()
    var isSlowTap = true
    slide.follow(position, farAbove)
    var chosen: Int? = null
    try {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            val isUp = change.changedToUp()
            velocity.addPointerInputChange(change)
            change.consume()
            val moved = change.position - down.position
            val millis = change.uptimeMillis - down.uptimeMillis
            if (moved.getDistance() > viewConfiguration.touchSlop) isSlowTap = false
            // Any longer and it was to see the name
            if (millis > viewConfiguration.longPressTimeoutMillis) isSlowTap = false
            if (isUp) {
                // A flick can be over in so few events that there's little to tell its speed at the end by
                val overall = moved.x * 1000 / millis.coerceAtLeast(1)
                val speed = maxOf(velocity.calculateVelocity().x, overall, compareBy { abs(it) })
                chosen = slide.chosen(from, speed, FLICK_SPEED.toPx())
                break
            }
            slide.follow(change.position, farAbove)
        }
    } finally {
        slide.letGo()
    }
    // A tap counts on the place you're at as well
    if (chosen != null && (chosen != from || isSlowTap)) onChoose(chosen)
}

private val PlaceHeight = 46.dp
private val PlaceWidth = 50.dp
private val DarkDock = Color(0xF526282D)
private val LightDock = Color(0xF7FFFFFF)
private val DarkMarker = Color(0xFF3F5F80)
private val LightMarker = Color(0xFFD6E6F5)
private val AWAY_ABOVE = 72.dp

/** A second. */
private val FLICK_SPEED = 125.dp
private const val HOLD_MILLIS = 200L
