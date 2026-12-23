package eu.kanade.presentation.library.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** What stands in the bookcase. */
@Immutable
internal sealed interface OnShelves {

    data class Boxes(val boxes: List<ComicBox>) : OnShelves

    /** @param boxId the box that they came out of, if there are any. */
    data class Comics(val comics: List<LibraryItem>, val boxId: Long?) : OnShelves
}

/**
 * The library as a bookcase. Categories are boxes in it, and opening one puts what's in it on the shelves instead.
 *
 * @param heldId the comic that is off the shelf at the moment.
 */
@Composable
internal fun LibraryBookcase(
    onShelves: OnShelves,
    heldId: Long?,
    selection: Set<Long>,
    searchQuery: String?,
    hasActiveFilters: Boolean,
    contentPadding: PaddingValues,
    onOpenBox: (ComicBox) -> Unit,
    onClickManga: (LibraryManga) -> Unit,
    onLongClickManga: (LibraryManga) -> Unit,
    onRefresh: () -> Boolean,
    onGlobalSearchClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lid = remember { BoxLid() }
    // Here rather than with the boxes, so that they're where they were when one is closed again
    val boxesState = rememberLazyListState()
    val isPutAway = onShelves is OnShelves.Boxes
    LaunchedEffect(isPutAway) { if (isPutAway) lid.putBack() }

    LibraryPullRefresh(
        enabled = selection.isEmpty(),
        onRefresh = onRefresh,
        modifier = modifier
            .background(SceneColors.WoodDeep)
            .padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            ),
    ) {
        val underDock = PaddingValues(bottom = contentPadding.calculateBottomPadding())
        AnimatedContent(
            targetState = onShelves,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val from = initialState
                val to = targetState
                when {
                    from is OnShelves.Boxes && to is OnShelves.Comics && to.boxId != null -> ContentTransform(
                        targetContentEnter = fadeIn(tween(OPEN_FADE)) +
                            scaleIn(Motion.setDown(), COMING_OUT_SCALE, lid.origin),
                        // Still there until it's covered, or the wall behind would show through both
                        initialContentExit = fadeOut(tween(1, delayMillis = OPEN_FADE)),
                        targetContentZIndex = 1f,
                        sizeTransform = null,
                    )
                    from is OnShelves.Comics && from.boxId != null && to is OnShelves.Boxes -> ContentTransform(
                        targetContentEnter = EnterTransition.None,
                        initialContentExit = fadeOut(tween(CLOSE_FADE)) +
                            scaleOut(tween(CLOSE_FADE), COMING_OUT_SCALE, lid.origin),
                        targetContentZIndex = 0f,
                        sizeTransform = null,
                    )
                    else -> ContentTransform(
                        targetContentEnter = fadeIn(Motion.fade()),
                        initialContentExit = fadeOut(Motion.fade()),
                        targetContentZIndex = 1f,
                        sizeTransform = null,
                    )
                }
            },
            contentKey = {
                when (it) {
                    is OnShelves.Boxes -> "boxes"
                    is OnShelves.Comics -> it.boxId
                }
            },
            label = "bookcase",
        ) { shown ->
            val isEmpty = when (shown) {
                is OnShelves.Boxes -> shown.boxes.isEmpty()
                is OnShelves.Comics -> shown.comics.isEmpty()
            }
            when {
                isEmpty && searchQuery.isNullOrEmpty() && !hasActiveFilters -> BareShelves(underDock)
                isEmpty -> LibraryPagerEmptyScreen(
                    searchQuery = searchQuery,
                    hasActiveFilters = hasActiveFilters,
                    contentPadding = underDock,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                )
                shown is OnShelves.Boxes -> ComicBoxes(
                    boxes = shown.boxes,
                    lid = lid,
                    contentPadding = underDock,
                    listState = boxesState,
                    onOpen = onOpenBox,
                )
                shown is OnShelves.Comics -> Bookshelf(
                    items = shown.comics,
                    heldId = heldId,
                    selection = selection,
                    contentPadding = underDock,
                    searchQuery = searchQuery,
                    onClick = onClickManga,
                    onLongClick = onLongClickManga,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                )
            }
        }
    }
}

@Composable
private fun BareShelves(contentPadding: PaddingValues) {
    Box(contentAlignment = Alignment.TopCenter) {
        Bookcase(shelves = emptyList<Nothing>(), contentPadding = contentPadding) { _, _ -> }
        Text(
            text = stringResource(MR.strings.box_empty),
            modifier = Modifier
                .padding(top = 72.dp)
                .shadow(4.dp, Corners.Card)
                .background(SceneColors.Paper)
                .padding(horizontal = Space.Medium, vertical = Space.Near),
            color = SceneColors.Ink,
            style = Print.Detail,
        )
    }
}

private const val COMING_OUT_SCALE = 0.72f
private const val OPEN_FADE = 180
private const val CLOSE_FADE = 200
