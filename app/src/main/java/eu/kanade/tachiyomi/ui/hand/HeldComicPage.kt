package eu.kanade.tachiyomi.ui.hand

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.scene.BookInHand
import eu.kanade.presentation.scene.COMIC_RATIO
import eu.kanade.presentation.scene.ComicInHand
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.scene.HandMenuButton
import eu.kanade.presentation.scene.HandMenuItem
import eu.kanade.presentation.scene.HandPage
import eu.kanade.presentation.scene.Ledge
import eu.kanade.presentation.scene.issueLabel
import eu.kanade.presentation.scene.takenFromShelf
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.DoneAll
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.History
import mihon.icons.materialsymbols.rounded.RemoveDone
import mihon.icons.materialsymbols.rounded.Share
import mihon.icons.materialsymbols.rounded.Sync
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The comic in hand, with the few things worth doing before opening it.
 *
 * @param onAdd shown for a comic that isn't in the library yet.
 */
@Composable
fun HeldComicPage(
    held: HeldComic?,
    viewModel: HeldComicViewModel,
    ledge: Ledge,
    fillsScreen: Boolean,
    onOpen: (Manga) -> Unit,
    onTrack: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onAdd: ((Manga) -> Unit)? = null,
    onCategories: ((Manga) -> Unit)? = null,
    onRemove: ((Manga) -> Unit)? = null,
    emptyTitle: String = "",
    emptyMessage: String? = null,
) {
    if (held == null) {
        HandPage(
            ledge = ledge,
            title = emptyTitle,
            status = emptyMessage,
            fillsScreen = fillsScreen,
            modifier = modifier,
            onBack = onBack,
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manga = held.manga
    val onDark = ledge == Ledge.Bookcase
    val canTrack by viewModel.canTrack.collectAsStateWithLifecycle()
    val onPile by viewModel.onPile.collectAsStateWithLifecycle()
    val showsPile by viewModel.showsPile.collectAsStateWithLifecycle()

    HandPage(
        ledge = ledge,
        title = held.name.name,
        status = held.status(),
        fillsScreen = fillsScreen,
        modifier = modifier,
        onBack = onBack,
        actions = {
            val next = held.next
            if (!manga.favorite && onAdd != null) {
                HandButton(
                    text = stringResource(MR.strings.add_to_library),
                    onClick = { onAdd(manga) },
                    onDark = onDark,
                    isMain = true,
                )
            } else if (next != null) {
                HandButton(
                    text = held.readLabel(),
                    onClick = { context.startActivity(ReaderActivity.newIntent(context, manga.id, next.id)) },
                    onDark = onDark,
                    isMain = true,
                )
            }
            HandButton(
                text = stringResource(MR.strings.action_all_issues),
                onClick = { onOpen(manga) },
                onDark = onDark,
            )
            val items = buildList {
                val behindAt = held.behindAt
                if (behindAt != null) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.action_go_on_from, behindAt.issueLabel()),
                            MaterialSymbols.Rounded.History,
                        ) { context.startActivity(ReaderActivity.newIntent(context, manga.id, behindAt.id)) },
                    )
                }
                if (manga.favorite && !held.isLocal && held.unread > 0) {
                    if (held.unread > DOWNLOAD_STEP) {
                        add(
                            HandMenuItem(
                                stringResource(MR.strings.action_download_next_issues, DOWNLOAD_STEP),
                                MaterialSymbols.Rounded.Download,
                            ) { viewModel.download(manga, DOWNLOAD_STEP) },
                        )
                    }
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.action_download_unread_issues),
                            MaterialSymbols.Rounded.Download,
                        ) { viewModel.download(manga, null) },
                    )
                }
                if (manga.favorite && held.unread > 0) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.action_mark_all_read),
                            MaterialSymbols.Rounded.DoneAll,
                        ) { viewModel.markAll(manga, read = true) },
                    )
                }
                if (manga.favorite && held.hasProgress) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.action_mark_all_unread),
                            MaterialSymbols.Rounded.RemoveDone,
                        ) { viewModel.markAll(manga, read = false) },
                    )
                }
                if (showsPile && manga.id in onPile) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.pile_take_off),
                            MaterialSymbols.Rounded.Close,
                        ) { viewModel.takeOffPile(manga) },
                    )
                }
                if (manga.favorite && canTrack) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.action_track_reading),
                            MaterialSymbols.Rounded.Sync,
                        ) { onTrack(manga) },
                    )
                }
                if (manga.favorite && onCategories != null) {
                    add(
                        HandMenuItem(
                            stringResource(MR.strings.categories),
                            MaterialSymbols.AutoMirroredRounded.Label,
                        ) { onCategories(manga) },
                    )
                }
                if (!held.isLocal) {
                    add(
                        HandMenuItem(stringResource(MR.strings.action_share), MaterialSymbols.Rounded.Share) {
                            scope.shareComic(context, viewModel, manga)
                        },
                    )
                }
                if (manga.favorite && onRemove != null) {
                    add(
                        HandMenuItem(stringResource(MR.strings.remove_from_library), MaterialSymbols.Rounded.Delete) {
                            onRemove(manga)
                        },
                    )
                }
            }
            if (items.isNotEmpty()) {
                HandMenuButton(items = items, onDark = onDark)
            }
        },
    ) { maxHeight ->
        key(manga.id) {
            val openLabel = stringResource(MR.strings.action_open_comic, held.name.name)
            when (ledge) {
                Ledge.Bookcase -> BookInHand(
                    cover = manga.asMangaCover(),
                    name = held.name.name,
                    issues = held.total.toLong(),
                    // Turned as it is, the book reaches a little higher than its cover
                    width = maxHeight * BOOK_SHARE / COMIC_RATIO,
                    onClickLabel = openLabel,
                    onClick = { onOpen(manga) },
                    modifier = Modifier.takenFromShelf(manga.id),
                )
                Ledge.Store -> ComicInHand(
                    cover = manga.asMangaCover(),
                    name = held.name.name,
                    width = maxHeight / COMIC_RATIO,
                    onClickLabel = openLabel,
                    onClick = { onOpen(manga) },
                    modifier = Modifier.takenFromShelf(manga.id),
                )
            }
        }
    }
}

@Composable
private fun HeldComic.status(): String? {
    val nextIssue = next?.issueLabel()
    val page = next?.lastPageRead?.takeIf { it > 0 && !isAllRead }
    val issues = pluralStringResource(MR.plurals.issue_count, total, total)
    val onShelf = manga.favorite
    return when {
        total == 0 && isFetching -> stringResource(MR.strings.held_fetching)
        total == 0 -> name.years
        behindAt != null -> stringResource(MR.strings.held_behind, behindAt.issueLabel())
        !onShelf || (!hasProgress && total > 1) -> listOfNotNull(issues, name.years).joinToString()
        isAllRead && isRunning && total > 1 -> stringResource(MR.strings.held_caught_up, total)
        isAllRead -> pluralStringResource(MR.plurals.held_all_read, total, total)
        page != null && nextIssue != null && unread > 1 -> {
            stringResource(MR.strings.held_on_page_with_more, page + 1, nextIssue, unread)
        }
        page != null && nextIssue != null -> stringResource(MR.strings.held_on_page, page + 1, nextIssue)
        total == 1 -> stringResource(MR.strings.held_not_read)
        else -> stringResource(MR.strings.held_left_to_read, unread, total)
    }
}

@Composable
private fun HeldComic.readLabel(): String {
    val label = next?.issueLabel().orEmpty()
    return when {
        next?.read == true -> stringResource(MR.strings.action_read_again)
        // A one-shot is often just called by its own name
        total == 1 || label.length > LONGEST_ISSUE_LABEL -> stringResource(MR.strings.action_read_comic)
        else -> stringResource(MR.strings.action_read_issue, label)
    }
}

private fun CoroutineScope.shareComic(context: Context, viewModel: HeldComicViewModel, manga: Manga) {
    launch {
        val url = viewModel.getWebUrl(manga) ?: return@launch
        try {
            context.startActivity(url.toUri().toShareIntent(context, type = "text/plain"))
        } catch (e: Exception) {
            context.toast(e.message)
        }
    }
}

private const val DOWNLOAD_STEP = 5
private const val LONGEST_ISSUE_LABEL = 12
private const val BOOK_SHARE = 0.941f
