package eu.kanade.presentation.library.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.scene.SceneWidth
import eu.kanade.presentation.scene.drawSceneTiles
import eu.kanade.presentation.scene.rememberSceneImage
import eu.kanade.presentation.scene.sceneCount
import eu.kanade.tachiyomi.R
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.FlipToBack
import mihon.icons.materialsymbols.rounded.SelectAll
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun LibraryToolbar(
    hasActiveFilters: Boolean,
    selectedCount: Int,
    title: LibraryToolbarTitle,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: (() -> Unit)?,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    onClickSortWithGemini: () -> Unit,
    isBeingSorted: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    isOnBookcase: Boolean = false,
    navigateUp: (() -> Unit)? = null,
) = when {
    selectedCount > 0 -> LibrarySelectionToolbar(
        selectedCount = selectedCount,
        onClickUnselectAll = onClickUnselectAll,
        onClickSelectAll = onClickSelectAll,
        onClickInvertSelection = onClickInvertSelection,
        isOnBookcase = isOnBookcase,
    )
    else -> LibraryRegularToolbar(
        title = title,
        hasFilters = hasActiveFilters,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        onClickFilter = onClickFilter,
        onClickRefresh = onClickRefresh,
        onClickGlobalUpdate = onClickGlobalUpdate,
        onClickOpenRandomManga = onClickOpenRandomManga,
        onClickSortWithGemini = onClickSortWithGemini,
        isBeingSorted = isBeingSorted,
        scrollBehavior = scrollBehavior,
        isOnBookcase = isOnBookcase,
        navigateUp = navigateUp,
    )
}

@Composable
private fun LibraryRegularToolbar(
    title: LibraryToolbarTitle,
    hasFilters: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: (() -> Unit)?,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    onClickSortWithGemini: () -> Unit,
    isBeingSorted: Boolean,
    scrollBehavior: TopAppBarScrollBehavior?,
    isOnBookcase: Boolean,
    navigateUp: (() -> Unit)?,
) {
    val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
    SearchToolbar(
        modifier = if (isOnBookcase) Modifier.bookcaseRail() else Modifier,
        backgroundColor = Color.Transparent.takeIf { isOnBookcase },
        titleContent = {
            Row(
                // Clear of the bookcase's frame, in line with the first book
                modifier = Modifier.padding(start = if (isOnBookcase && navigateUp == null) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title.text,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, false),
                    overflow = TextOverflow.Ellipsis,
                )
                if (title.numberOfManga != null) {
                    Pill(
                        text = "${title.numberOfManga}",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = pillAlpha),
                        fontSize = 14.sp,
                    )
                }
            }
        },
        navigateUp = navigateUp,
        searchQuery = searchQuery,
        onChangeSearchQuery = onSearchQueryChange,
        actions = {
            if (isBeingSorted) {
                val description = stringResource(MR.strings.gemini_sorting)
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .size(22.dp)
                        .semantics { contentDescription = description },
                    color = LocalContentColor.current,
                    strokeWidth = 2.5.dp,
                )
            }
            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                listOfNotNull(
                    // Out of the way on the bookcase, unless it explains why comics are missing
                    if (isOnBookcase && !hasFilters) {
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_filter_sort_view),
                            onClick = onClickFilter,
                        )
                    } else {
                        AppBar.Action(
                            title = stringResource(MR.strings.action_filter),
                            icon = MaterialSymbols.Rounded.FilterList,
                            iconTint = filterTint,
                            onClick = onClickFilter,
                        )
                    },
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.gemini_sort_library),
                        onClick = { if (!isBeingSorted) onClickSortWithGemini() },
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_update_library),
                        onClick = onClickGlobalUpdate,
                    ),
                    onClickRefresh?.let {
                        AppBar.OverflowAction(title = stringResource(MR.strings.action_update_category), onClick = it)
                    },
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_open_random_manga),
                        onClick = onClickOpenRandomManga,
                    ),
                ),
            )
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun LibrarySelectionToolbar(
    selectedCount: Int,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    isOnBookcase: Boolean,
) {
    AppBar(
        modifier = if (isOnBookcase) Modifier.bookcaseRail() else Modifier,
        backgroundColor = Color.Transparent.takeIf { isOnBookcase },
        titleContent = { Text(text = "$selectedCount") },
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = MaterialSymbols.Rounded.SelectAll,
                        onClick = onClickSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = MaterialSymbols.Rounded.FlipToBack,
                        onClick = onClickInvertSelection,
                    ),
                ),
            )
        },
        isActionMode = true,
        onCancelActionMode = onClickUnselectAll,
    )
}

/** The top of the bookcase, which stays put while the shelves scroll under it. */
@Composable
private fun Modifier.bookcaseRail(): Modifier {
    val scene = rememberSceneImage(R.drawable.scene_shelf_ledge)
    return clipToBounds().drawBehind {
        val width = size.width / sceneCount(size.width.toDp().value)
        val railTop = RailInScene.toPx() * width / SceneWidth.toPx()
        // Lined up with the bottom edge, where the front of the board is
        drawSceneTiles(image = scene, tileWidth = width, top = size.height - railTop)
        val edge = 3.dp.toPx()
        drawRect(
            color = Color.Black.copy(alpha = 0.35f),
            topLeft = Offset(0f, size.height - edge),
            size = Size(size.width, edge),
        )
    }
}

/** Where the wood of the ledge stops, down from the top of the picture. */
private val RailInScene = 646.dp

@Immutable
data class LibraryToolbarTitle(
    val text: String,
    val numberOfManga: Int? = null,
)
