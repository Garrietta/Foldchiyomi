package eu.kanade.presentation.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.spreadPage
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.pile.status
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.pile.PileComic
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * What's behind the last page of the last issue there is. Reading doesn't have to stop there: the rest of the pile is
 * laid out to go on with.
 *
 * It lies over the empty page at the end of the comic, and only its buttons can be touched, so that a swipe still turns
 * back.
 *
 * @param nextIssue when the next one is expected, if it is.
 */
@Composable
fun CaughtUp(
    name: String,
    lastIssue: String,
    nextIssue: String?,
    pile: List<PileComic>,
    isOnDark: Boolean,
    onRead: (PileComic) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (isOnDark) Color.White else Color.Black
    val farewell: @Composable (Modifier) -> Unit = { inner ->
        Farewell(
            name = name,
            lastIssue = lastIssue,
            nextIssue = nextIssue,
            color = color,
            isOnDark = isOnDark,
            onLeave = onLeave,
            modifier = inner,
        )
    }
    if (isTabletUi()) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .spreadPage()
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                farewell(Modifier)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                GoOnWith(pile = pile.take(MOST_ON_PAGE), color = color, onRead = onRead)
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .systemBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            farewell(Modifier)
            GoOnWith(pile = pile.take(MOST_IN_ROW), color = color, onRead = onRead)
        }
    }
}

@Composable
private fun Farewell(
    name: String,
    lastIssue: String,
    nextIssue: String?,
    color: Color,
    isOnDark: Boolean,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = Space.Page),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(MR.strings.caught_up, name),
            color = color,
            style = Print.Title,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when (nextIssue) {
                null -> stringResource(MR.strings.caught_up_last, lastIssue)
                else -> stringResource(MR.strings.caught_up_next, lastIssue, nextIssue)
            },
            modifier = Modifier.padding(top = Space.Near, bottom = Space.Wide),
            color = color.copy(alpha = 0.76f),
            style = Print.Body,
            textAlign = TextAlign.Center,
        )
        HandButton(text = stringResource(MR.strings.caught_up_leave), onClick = onLeave, onDark = isOnDark)
    }
}

@Composable
private fun GoOnWith(pile: List<PileComic>, color: Color, onRead: (PileComic) -> Unit) {
    if (pile.isEmpty()) return
    Column(
        modifier = Modifier.padding(horizontal = Space.Wide),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Wide),
    ) {
        Text(
            text = stringResource(MR.strings.caught_up_go_on),
            color = color,
            style = Print.Heading,
        )
        pile.chunked(MOST_IN_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Edge)) {
                row.forEach { comic ->
                    ComicToGoOnWith(
                        comic = comic,
                        color = color,
                        onClick = { onRead(comic) },
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = 116.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicToGoOnWith(comic: PileComic, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MangaCover.Book(
            data = comic.cover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shadow(6.dp, Corners.Print),
            shape = Corners.Print,
        )
        Text(
            text = comic.name,
            modifier = Modifier.padding(top = Space.Near),
            color = color,
            style = Print.Tag,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = comic.status(),
            color = color.copy(alpha = 0.7f),
            style = Print.Tag,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MOST_IN_ROW = 3
private const val MOST_ON_PAGE = 6
