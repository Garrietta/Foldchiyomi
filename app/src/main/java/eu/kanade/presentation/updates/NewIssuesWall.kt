package eu.kanade.presentation.updates

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import eu.kanade.presentation.browse.CardMessage
import eu.kanade.presentation.browse.RackBadge
import eu.kanade.presentation.browse.RackComic
import eu.kanade.presentation.browse.RackStyle
import eu.kanade.presentation.browse.WallCard
import eu.kanade.presentation.browse.WallHeader
import eu.kanade.presentation.browse.WallHeaderHeight
import eu.kanade.presentation.browse.racks
import eu.kanade.presentation.browse.rememberRackStyle
import eu.kanade.presentation.browse.wallFloor
import eu.kanade.presentation.browse.wallTop
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.MangaBottomActionMenu
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.issueLabel
import eu.kanade.presentation.scene.statusBarHeight
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.IssueStack
import eu.kanade.tachiyomi.ui.updates.NewIssuesDay
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import eu.kanade.tachiyomi.ui.updates.UpdatesViewModel
import eu.kanade.tachiyomi.ui.updates.number
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.CalendarMonth
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.FlipToBack
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.SelectAll
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

/**
 * The rack by the door of a comic shop: everything that came in for the comics in the library, a day to a rack, with
 * its number in the corner of the cover. Blue is for what hasn't been read.
 *
 * @param heldId the issue that is in hand at the moment.
 */
@Composable
fun NewIssuesWall(
    state: UpdatesViewModel.State,
    lastUpdated: Long,
    heldId: Long?,
    onClick: (IssueStack) -> Unit,
    onSelect: (IssueStack, selected: Boolean) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    onRefresh: () -> Boolean,
    onFilter: () -> Unit,
    onCalendar: () -> Unit,
    onBookmark: (List<UpdatesItem>, bookmark: Boolean) -> Unit,
    onMarkAsRead: (List<UpdatesItem>, read: Boolean) -> Unit,
    onDownload: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onDelete: (List<UpdatesItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = state.selectionMode) { onSelectAll(false) }

    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SceneColors.Wall),
    ) {
        val headerHeight = statusBarHeight() + WallHeaderHeight
        val style = rememberRackStyle(maxWidth)
        val racksInView = style.racksIn(maxHeight - headerHeight)

        PullRefresh(
            refreshing = isRefreshing,
            onRefresh = {
                if (onRefresh()) {
                    scope.launch {
                        // It takes a long time and has a notification of its own, so this only shows that it has begun
                        isRefreshing = true
                        delay(1.seconds)
                        isRefreshing = false
                    }
                }
            },
            enabled = !state.selectionMode,
            indicatorPadding = PaddingValues(top = headerHeight),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                wallTop(height = headerHeight, style = style)
                state.days.forEach { day ->
                    day(
                        day = day,
                        style = style,
                        heldId = heldId,
                        isSelecting = state.selectionMode,
                        onClick = onClick,
                        onSelect = onSelect,
                    )
                }
                val filled = state.days.sumOf { style.racksFor(it.stacks.size) }
                racks(key = "bare", count = (racksInView - filled).coerceAtLeast(0), style = style, label = null) {}
                wallFloor(style = style)
            }
        }

        if (state.days.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = headerHeight + style.rackHeight * 0.7f)
                    .padding(horizontal = Space.Wide),
                contentAlignment = Alignment.Center,
            ) {
                NothingHere(state = state, onRefresh = { onRefresh() }, onFilter = onFilter)
            }
        }

        WallHeader(height = headerHeight) {
            if (state.selectionMode) {
                SelectionHeader(
                    count = state.selected.size,
                    onClose = { onSelectAll(false) },
                    onSelectAll = { onSelectAll(true) },
                    onInvertSelection = onInvertSelection,
                )
            } else {
                Header(
                    lastUpdated = lastUpdated,
                    isFiltered = state.hasActiveFilters,
                    onFilter = onFilter,
                    onCalendar = onCalendar,
                    onRefresh = { onRefresh() },
                )
            }
        }

        SelectionActions(
            selected = state.selected,
            onBookmark = onBookmark,
            onMarkAsRead = onMarkAsRead,
            onDownload = onDownload,
            onDelete = onDelete,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun LazyListScope.day(
    day: NewIssuesDay,
    style: RackStyle,
    heldId: Long?,
    isSelecting: Boolean,
    onClick: (IssueStack) -> Unit,
    onSelect: (IssueStack, selected: Boolean) -> Unit,
) {
    racks(
        key = day.date.toString(),
        count = style.racksFor(day.stacks.size),
        style = style,
        label = { relativeDateText(day.date) },
    ) { index ->
        val stack = day.stacks.getOrNull(index)
        if (stack == null) {
            Spacer(modifier = Modifier.width(style.comicWidth))
            return@racks
        }
        Stack(
            stack = stack,
            style = style,
            isHeld = stack.issues.fastAny { it.update.chapterId == heldId },
            onClick = { if (isSelecting) onSelect(stack, !stack.isSelected) else onClick(stack) },
            onLongClick = { onSelect(stack, !stack.isSelected) },
        )
    }
}

@Composable
private fun Stack(
    stack: IssueStack,
    style: RackStyle,
    isHeld: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val numbers = stack.numbers()
    RackComic(
        cover = stack.cover,
        name = "${stack.title}, $numbers",
        isHeld = isHeld,
        style = style,
        onClick = onClick,
        onLongClick = onLongClick,
        state = stringResource(if (stack.isRead) MR.strings.issue_state_read else MR.strings.action_filter_unread),
        copies = stack.issues.size,
    ) {
        if (stack.isRead) {
            // Turned down rather than taken away: it's still where you'd look for it
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SceneColors.Wall.copy(alpha = 0.5f)),
            )
        }
        NumberTag(text = numbers, isRead = stack.isRead, style = style)
        when {
            stack.isSelected -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(3.dp, SceneColors.Blue, Corners.Print),
                )
                RackBadge(icon = MaterialSymbols.Rounded.Check, style = style, isOnTop = true)
            }
            stack.issues.fastAny { it.isDownloading() } -> BusyBadge()
            stack.issues.fastAll { it.downloadStateProvider() == Download.State.DOWNLOADED } -> {
                RackBadge(
                    icon = MaterialSymbols.Rounded.Download,
                    style = style,
                    color = SceneColors.InkSoft,
                    isOnTop = true,
                )
            }
        }
    }
}

private fun UpdatesItem.isDownloading(): Boolean {
    return downloadStateProvider().let { it == Download.State.QUEUE || it == Download.State.DOWNLOADING }
}

/** Which issue it is, low down, where neither the comic's name nor the wire is in the way. */
@Composable
private fun BoxScope.NumberTag(text: String, isRead: Boolean, style: RackStyle) {
    Text(
        text = text,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(y = (-19).dp * style.scale)
            .background(if (isRead) Color.White else SceneColors.Blue)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
        color = if (isRead) SceneColors.InkMuted else Color.White,
        style = Print.Tag,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun BoxScope.BusyBadge() {
    CircularProgressIndicator(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 4.dp, y = (-4).dp)
            .size(Space.Wide)
            .shadow(2.dp, Corners.Button)
            .background(Color.White, Corners.Button)
            .padding(5.dp),
        color = SceneColors.Blue,
        strokeWidth = 2.dp,
    )
}

/** "#14", or "#12–14" for a few at once. */
@Composable
internal fun IssueStack.numbers(): String {
    val annual = stringResource(MR.strings.issue_annual)
    val first = issues.first().let { issueLabel(it.update.chapterName, it.number(), annual) }
    if (issues.size == 1) return first
    val last = issues.last().let { issueLabel(it.update.chapterName, it.number(), annual) }
    return if (first == last) first else "$first\u2013${last.removePrefix("#")}"
}

@Composable
private fun NothingHere(state: UpdatesViewModel.State, onRefresh: () -> Unit, onFilter: () -> Unit) {
    WallCard {
        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = SceneColors.Blue,
                strokeWidth = 3.dp,
            )
            state.hasActiveFilters -> {
                CardMessage(stringResource(MR.strings.new_issues_filtered_out))
                HandButton(
                    text = stringResource(MR.strings.action_filter),
                    onClick = onFilter,
                    onDark = false,
                    isMain = true,
                )
            }
            else -> {
                CardMessage(stringResource(MR.strings.new_issues_none))
                HandButton(
                    text = stringResource(MR.strings.new_issues_look),
                    onClick = onRefresh,
                    onDark = false,
                    isMain = true,
                )
            }
        }
    }
}

@Composable
private fun Header(
    lastUpdated: Long,
    isFiltered: Boolean,
    onFilter: () -> Unit,
    onCalendar: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = Space.Small),
        ) {
            Text(
                text = stringResource(MR.strings.label_recent_updates),
                color = SceneColors.Ink,
                style = Print.Name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    lastUpdated <= 0L -> stringResource(MR.strings.new_issues_never_checked)
                    else -> stringResource(MR.strings.new_issues_checked, relativeTimeSpanString(lastUpdated))
                },
                color = SceneColors.InkMuted,
                style = Print.Tag,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HeaderButton(
            icon = MaterialSymbols.Rounded.FilterList,
            description = stringResource(MR.strings.action_filter),
            onClick = onFilter,
            tint = if (isFiltered) SceneColors.Blue else SceneColors.Ink,
        )
        HeaderButton(
            icon = MaterialSymbols.Rounded.CalendarMonth,
            description = stringResource(MR.strings.action_view_upcoming),
            onClick = onCalendar,
        )
        HeaderButton(
            icon = MaterialSymbols.Rounded.Refresh,
            description = stringResource(MR.strings.action_update_library),
            onClick = onRefresh,
        )
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HeaderButton(
            icon = MaterialSymbols.Rounded.Close,
            description = stringResource(MR.strings.action_cancel),
            onClick = onClose,
        )
        Text(
            text = count.toString(),
            modifier = Modifier
                .weight(1f)
                .padding(start = Space.Small),
            color = SceneColors.Ink,
            style = Print.Name,
        )
        HeaderButton(
            icon = MaterialSymbols.Rounded.SelectAll,
            description = stringResource(MR.strings.action_select_all),
            onClick = onSelectAll,
        )
        HeaderButton(
            icon = MaterialSymbols.Rounded.FlipToBack,
            description = stringResource(MR.strings.action_select_inverse),
            onClick = onInvertSelection,
        )
    }
}

@Composable
private fun HeaderButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = SceneColors.Ink,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(Space.Touch)) {
        Icon(imageVector = icon, contentDescription = description, tint = tint)
    }
}

@Composable
private fun SelectionActions(
    selected: List<UpdatesItem>,
    onBookmark: (List<UpdatesItem>, bookmark: Boolean) -> Unit,
    onMarkAsRead: (List<UpdatesItem>, read: Boolean) -> Unit,
    onDownload: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onDelete: (List<UpdatesItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    MangaBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = modifier.fillMaxWidth(),
        onBookmarkClicked = { onBookmark(selected, true) }
            .takeIf { selected.fastAny { !it.update.bookmark } },
        onRemoveBookmarkClicked = { onBookmark(selected, false) }
            .takeIf { selected.fastAll { it.update.bookmark } },
        onMarkAsReadClicked = { onMarkAsRead(selected, true) }
            .takeIf { selected.fastAny { !it.update.read } },
        onMarkAsUnreadClicked = { onMarkAsRead(selected, false) }
            .takeIf { selected.fastAny { it.update.read || it.update.lastPageRead > 0L } },
        onDownloadClicked = { onDownload(selected, ChapterDownloadAction.START) }
            .takeIf { selected.fastAny { it.downloadStateProvider() != Download.State.DOWNLOADED } },
        onDeleteClicked = { onDelete(selected) }
            .takeIf { selected.fastAny { it.downloadStateProvider() == Download.State.DOWNLOADED } },
    )
}
