package eu.kanade.presentation.pile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.drawCover
import eu.kanade.presentation.scene.drawSheen
import eu.kanade.presentation.scene.issueLabel
import eu.kanade.presentation.scene.rememberCoverImage
import eu.kanade.presentation.scene.rememberSpineArt
import eu.kanade.tachiyomi.ui.pile.PileComic
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs

/**
 * The place in the dock where the pile stands. It only takes up the room and listens to the finger; the comics
 * themselves are drawn by [SpreadPile], which has the whole page to spread them out on.
 *
 * - A tap on the comic on top goes on reading it.
 * - A tap on the ones behind it spreads the pile out.
 * - Sliding across it, or holding it, looks through the pile until the finger is lifted.
 */
@Composable
fun PileInDock(
    comics: List<PileComic>,
    state: PileState,
    onRead: (PileComic) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (comics.isEmpty()) return
    val currentComics by rememberUpdatedState(comics)
    val currentOnRead by rememberUpdatedState(onRead)
    val description = stringResource(MR.strings.pile_go_on, comics.first().name, comics.first().status())
    val actions = comics.drop(1).map { comic ->
        CustomAccessibilityAction(stringResource(MR.strings.pile_go_on, comic.name, comic.status())) {
            onRead(comic)
            true
        }
    }
    Box(
        modifier = modifier
            .size(PileGeometry.piledWidth(comics.size).dp, PileGeometry.PILED_HEIGHT.dp)
            .onGloballyPositioned { state.anchor = it.boundsInWindow() }
            .pointerInput(state) {
                lookThrough(state) { index -> currentComics.getOrNull(index)?.let(currentOnRead) }
            }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onRead(comics.first())
                    true
                }
                customActions = actions
            },
    )
}

private enum class Press { Tap, Slide, Gone }

private suspend fun PointerInputScope.lookThrough(state: PileState, onRead: (Int) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    var position = down.position
    val press = withTimeoutOrNull(HOLD_MILLIS) {
        var press: Press? = null
        while (press == null) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            when {
                change == null -> press = Press.Gone
                change.changedToUp() -> {
                    change.consume()
                    press = Press.Tap
                }
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop -> {
                    position = change.position
                    press = Press.Slide
                }
            }
        }
        press
    }

    if (press == Press.Gone) return@awaitEachGesture
    if (press == Press.Tap) {
        val isOnTop = down.position.x > size.width - PileGeometry.PILED_WIDTH.dp.toPx()
        when {
            state.isOpen -> state.close()
            isOnTop -> onRead(0)
            else -> state.open(staysOpen = true)
        }
        return@awaitEachGesture
    }

    if (!state.isOpen) state.open(staysOpen = false)
    state.follow(state.fromAnchor(position))
    followFinger(down.id, state, toPage = state::fromAnchor, onRead = onRead)
}

private suspend fun AwaitPointerEventScope.followFinger(
    id: PointerId,
    state: PileState,
    toPage: (Offset) -> Offset,
    onRead: (Int) -> Unit,
) {
    var isDone = false
    try {
        while (!isDone) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
            if (change.changedToUp()) {
                change.consume()
                isDone = true
                state.letGo()?.let(onRead)
            } else {
                change.consume()
                state.follow(toPage(change.position))
            }
        }
    } finally {
        // The gesture was taken over by something else, such as a swipe to go home
        if (!isDone) state.close()
    }
}

/** The dark behind a pile that's spread out. Goes under the dock, which can still be used. */
@Composable
fun PileBackdrop(
    comics: List<PileComic>,
    state: PileState,
    onRead: (PileComic) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentComics by rememberUpdatedState(comics)
    val currentOnRead by rememberUpdatedState(onRead)
    BackHandler(enabled = state.staysOpen, onBack = state::close)
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val spread = state.spread.value
                val geometry = state.geometry
                if (spread <= 0f || geometry == null) return@drawBehind
                val top = (geometry.label - BACKDROP_ABOVE_LABEL.dp.toPx()).coerceAtLeast(0f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f * spread),
                        0.24f to Color.Black.copy(alpha = 0.76f * spread),
                        1f to Color.Black.copy(alpha = 0.90f * spread),
                        startY = top,
                        endY = size.height,
                    ),
                )
            }
            .then(
                if (!state.staysOpen) {
                    Modifier
                } else {
                    Modifier.pointerInput(state) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            if (state.geometry?.isOnComics(down.position) != true) {
                                state.close()
                                return@awaitEachGesture
                            }
                            state.follow(down.position)
                            followFinger(down.id, state, toPage = { it }) { index ->
                                currentComics.getOrNull(index)?.let(currentOnRead)
                            }
                        }
                    }
                },
            ),
    )
}

/** The comics of the pile, wherever they are between standing in the dock and being spread out over the page. */
@Composable
fun SpreadPile(
    comics: List<PileComic>,
    state: PileState,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { state.page = it.boundsInWindow() }
            .clearAndSetSemantics {},
    ) {
        if (comics.isEmpty() || state.anchor.isEmpty || state.page.isEmpty) return@BoxWithConstraints
        val pageWidth = constraints.maxWidth.toFloat()
        val anchor = state.anchorOnPage
        val geometry = remember(density, pageWidth, anchor, comics.size) {
            PileGeometry(density, pageWidth, anchor, comics.size)
        }
        SideEffect { state.geometry = geometry }

        PileLabel(comics = comics, state = state, geometry = geometry)
        comics.forEachIndexed { index, comic ->
            key(comic.mangaId) {
                ComicInPile(
                    comic = comic,
                    index = index,
                    count = comics.size,
                    geometry = geometry,
                    state = state,
                )
            }
        }
    }
    // It may have become shorter while it was being looked through
    LaunchedEffect(comics) { if (comics.isEmpty()) state.close() }
}

@Composable
private fun ComicInPile(
    comic: PileComic,
    index: Int,
    count: Int,
    geometry: PileGeometry,
    state: PileState,
) {
    val isPointedAt = state.isOpen && !state.isAway
    val isLifted = isPointedAt && state.focus == index
    val lift by animateFloatAsState(if (isLifted) 1f else 0f, Motion.pickUp(), label = "lift")
    // Its neighbours make way for the one that's lifted
    val shift by animateFloatAsState(
        targetValue = when {
            !isPointedAt || isLifted -> 0f
            else -> (state.focus - index).let { (if (it > 0) 1f else -1f) / abs(it) }
        },
        animationSpec = Motion.pickUp(),
        label = "shift",
    )
    val width = PileGeometry.COMIC_WIDTH.dp
    val widthPx = with(LocalDensity.current) { (width * PileGeometry.LIFTED_SCALE).roundToPx() }
    val cover = rememberCoverImage(comic.cover, widthPx)
    val art = rememberSpineArt(comic.cover)
    Box(
        modifier = Modifier
            .zIndex(if (isLifted) count + 1f else (count - index).toFloat())
            .size(width, PileGeometry.COMIC_HEIGHT.dp)
            .graphicsLayer {
                val spread = state.spread.value
                val piled = geometry.piled(index)
                val open = geometry.spread(index)
                val scale = lerp(PileGeometry.PILED_SCALE, lerp(1f, PileGeometry.LIFTED_SCALE, lift), spread)
                transformOrigin = TransformOrigin(0.5f, 1f)
                translationX = lerp(piled.x, open.x + shift * MAKE_WAY.dp.toPx(), spread) - size.width / 2f
                translationY = lerp(piled.y, open.y - lift * PileGeometry.LIFT.dp.toPx(), spread) - size.height
                rotationZ = lerp(piled.degrees, open.degrees * (1f - lift), spread)
                scaleX = scale
                scaleY = scale
                alpha = if (index < PileGeometry.SHOWN_IN_PILE) 1f else spread.coerceIn(0f, 1f)
                shadowElevation = lerp(4f, 10f, lift).dp.toPx()
                shape = Corners.Print
                clip = true
            }
            .drawBehind {
                val image = cover.image ?: art.cover
                if (image != null) drawCover(image, size) else drawRect(art.color)
                drawSheen(size)
            },
    )
}

@Composable
private fun PileLabel(
    comics: List<PileComic>,
    state: PileState,
    geometry: PileGeometry,
) {
    val comic = comics.getOrNull(state.focus) ?: comics.first()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                // Its last line stands on the label line
                translationY = geometry.label - size.height
                alpha = state.spread.value.coerceIn(0f, 1f)
            }
            .padding(horizontal = Space.Wide),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.isOpen && state.isAway) {
            Text(
                text = stringResource(MR.strings.pile_leave_it),
                color = Color.White,
                style = Print.Heading,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = comic.name,
                color = Color.White,
                style = Print.Name,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = comic.status(),
                color = SceneColors.OnWoodSoft,
                style = Print.Detail,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "On page 7 of #25", or "#26 is next" when that one hasn't been started. */
@Composable
internal fun PileComic.status(): String {
    val label = issue.issueLabel()
    return when (page) {
        null -> stringResource(MR.strings.pile_next, label)
        else -> stringResource(MR.strings.held_on_page, page, label)
    }
}

private const val HOLD_MILLIS = 200L
private const val MAKE_WAY = 15f
private const val BACKDROP_ABOVE_LABEL = 130f
