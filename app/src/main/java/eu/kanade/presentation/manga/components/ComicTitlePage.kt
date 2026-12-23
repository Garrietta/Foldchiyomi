package eu.kanade.presentation.manga.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.scene.ComicName
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.drawCover
import eu.kanade.presentation.scene.rememberCoverImage
import eu.kanade.presentation.scene.rememberSpineArt
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Done
import mihon.icons.materialsymbols.rounded.EditNote
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.HourglassEmpty
import mihon.icons.materialsymbols.rounded.Image
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.rounded.Sync
import mihon.icons.materialsymbols.roundedfilled.Favorite
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** The top of a comic's first page: what it's called, when it ran, who made it and where it came from. */
@Composable
internal fun ComicTitle(
    manga: Manga,
    source: Source,
    isStubSource: Boolean,
    isLarge: Boolean,
    onSearch: (query: String, global: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val name = remember(manga.title) { ComicName.of(manga.title) }
    Column(modifier = modifier) {
        val size = when {
            name.name.length > 40 -> if (isLarge) 28.sp else 25.sp
            isLarge -> 38.sp
            else -> 32.sp
        }
        Text(
            text = name.name.ifBlank { stringResource(MR.strings.unknown_title) },
            modifier = Modifier.clickableNoIndication(
                onLongClick = { if (manga.title.isNotBlank()) context.copyToClipboard(manga.title, manga.title) },
                onClick = { if (manga.title.isNotBlank()) onSearch(manga.title, true) },
            ),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            fontSize = size,
            lineHeight = size * 1.12f,
            letterSpacing = (-0.5).sp,
        )

        val makers = listOfNotNull(manga.author, manga.artist)
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val credits = when (makers.size) {
            0 -> null
            1 -> stringResource(MR.strings.comic_by, makers[0])
            else -> stringResource(MR.strings.comic_by_and, makers.dropLast(1).joinToString(), makers.last())
        }
        val line = listOfNotNull(name.years, credits).joinToString()
        if (line.isNotEmpty()) {
            Text(
                text = line.replaceFirstChar { it.uppercase() },
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clickableNoIndication(
                        onLongClick = { context.copyToClipboard(line, line) },
                        onClick = { makers.firstOrNull()?.let { onSearch(it, true) } },
                    ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val status = when (manga.status.toInt()) {
            SManga.ONGOING -> stringResource(MR.strings.ongoing)
            SManga.COMPLETED -> stringResource(MR.strings.completed)
            SManga.LICENSED -> stringResource(MR.strings.licensed)
            SManga.PUBLISHING_FINISHED -> stringResource(MR.strings.publishing_finished)
            SManga.CANCELLED -> stringResource(MR.strings.cancelled)
            SManga.ON_HIATUS -> stringResource(MR.strings.on_hiatus)
            else -> null
        }
        val origin = if (isStubSource) {
            stringResource(MR.strings.source_not_installed, source.name)
        } else {
            stringResource(MR.strings.comic_from, source.name)
        }
        Text(
            text = listOfNotNull(status, origin).joinToString().replaceFirstChar { it.uppercase() },
            modifier = Modifier
                .padding(top = 2.dp)
                .clickableNoIndication(onClick = { if (!isStubSource) onSearch(source.query(), false) }),
            style = MaterialTheme.typography.bodyLarge,
            color = if (isStubSource) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Immutable
private data class ComicOption(
    val text: String,
    val icon: ImageVector,
    val isOn: Boolean = false,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/** Everything there is to do with a comic besides reading it, spelled out in two columns. */
@Composable
internal fun ComicOptions(
    favorite: Boolean,
    trackingCount: Int,
    nextUpdate: Instant?,
    isUserIntervalMode: Boolean,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,
    onEditIntervalClicked: (() -> Unit)?,
    onEditCategory: (() -> Unit)?,
    onCoverClicked: () -> Unit,
    onEditNotesClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val daysToNextIssue = remember(nextUpdate) {
        nextUpdate?.let { Clock.System.now().daysUntil(it, TimeZone.currentSystemDefault()).coerceAtLeast(0) }
    }
    val options = buildList {
        add(
            ComicOption(
                text = stringResource(if (favorite) MR.strings.in_library else MR.strings.add_to_library),
                icon = if (favorite) MaterialSymbols.RoundedFilled.Favorite else MaterialSymbols.Rounded.Favorite,
                isOn = favorite,
                onLongClick = onEditCategory,
                onClick = onAddToLibraryClicked,
            ),
        )
        add(
            ComicOption(
                text = if (trackingCount == 0) {
                    stringResource(MR.strings.action_track_reading)
                } else {
                    pluralStringResource(MR.plurals.num_trackers, count = trackingCount, trackingCount)
                },
                icon = if (trackingCount == 0) MaterialSymbols.Rounded.Sync else MaterialSymbols.Rounded.Done,
                isOn = trackingCount > 0,
                onClick = onTrackingClicked,
            ),
        )
        add(
            ComicOption(
                text = stringResource(MR.strings.action_notes),
                icon = MaterialSymbols.Rounded.EditNote,
                onClick = onEditNotesClicked,
            ),
        )
        add(
            ComicOption(
                text = stringResource(MR.strings.manga_cover),
                icon = MaterialSymbols.Rounded.Image,
                onClick = onCoverClicked,
            ),
        )
        if (onWebViewClicked != null) {
            add(
                ComicOption(
                    text = stringResource(MR.strings.store_web_page),
                    icon = MaterialSymbols.Rounded.Public,
                    onLongClick = onWebViewLongClicked,
                    onClick = onWebViewClicked,
                ),
            )
        }
        if (onEditIntervalClicked != null) {
            add(
                ComicOption(
                    text = when (daysToNextIssue) {
                        null -> stringResource(MR.strings.comic_next_issue_unknown)
                        0 -> stringResource(MR.strings.comic_next_issue_soon)
                        else -> stringResource(
                            MR.strings.comic_next_issue_in,
                            pluralStringResource(MR.plurals.day, daysToNextIssue, daysToNextIssue),
                        )
                    },
                    icon = MaterialSymbols.Rounded.HourglassEmpty,
                    isOn = isUserIntervalMode,
                    onClick = onEditIntervalClicked,
                ),
            )
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEach { ComicOptionButton(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ComicOptionButton(option: ComicOption, modifier: Modifier = Modifier) {
    val color = if (option.isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(role = Role.Button, onLongClick = option.onLongClick, onClick = option.onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = option.icon, contentDescription = null, tint = color)
        Text(
            text = option.text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The cover, turned back on its spine as the comic is opened. Meant to lie over the page that the issues are on; once
 * it has been turned it's gone, and it doesn't come back when the screen does.
 */
@Composable
internal fun TurningCover(
    cover: MangaCover,
    modifier: Modifier = Modifier,
) {
    var isDone by rememberSaveable { mutableStateOf(false) }
    if (isDone) return

    var width by remember { mutableStateOf(0) }
    val largeCover = rememberCoverImage(cover, width.coerceAtLeast(1)).takeIf { width > 0 }
    val art = rememberSpineArt(cover)
    // The small copy is there at once, having just been on the shelf
    val picture = largeCover?.image ?: art.cover
    val isReady by rememberUpdatedState(largeCover?.image != null)
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withTimeoutOrNull(LongestWait) { snapshotFlow { isReady }.first { it } }
        turn.animateTo(180f, tween(durationMillis = 850, easing = PageEasing))
        isDone = true
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { width = it.width }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                rotationY = -turn.value
                cameraDistance = 16f * density
            }
            .drawBehind {
                if (turn.value > 90f) {
                    // The inside of the cover, which gives way to the page it comes down on
                    drawRect(SceneColors.Paper, alpha = ((180f - turn.value) / 45f).coerceIn(0f, 1f))
                    return@drawBehind
                }
                drawRect(art.color)
                picture?.let { drawCover(it, Size(size.width, size.height)) }
            },
    )
}

private val LongestWait = 350.milliseconds
private val PageEasing = CubicBezierEasing(0.45f, 0.05f, 0.25f, 1f)
