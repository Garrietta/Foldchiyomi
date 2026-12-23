package eu.kanade.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.pile.PileBackdrop
import eu.kanade.presentation.pile.PileInDock
import eu.kanade.presentation.pile.PileState
import eu.kanade.presentation.pile.SpreadPile
import eu.kanade.presentation.pile.rememberPileState
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.tachiyomi.ui.pile.PileComic
import kotlinx.coroutines.delay
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Immutable
data class DockPlace(
    val label: String,
    val icon: ImageVector,
    val isSelected: Boolean,
    val onClick: () -> Unit,
    val badge: String? = null,
    val badgeDescription: String? = null,
)

/**
 * The way around the app. On the left are the places there are, and on the right the comics that are being read: from
 * wherever this is on screen, any of those is one slide of the thumb away.
 *
 * It wants the whole of a page, which it leaves alone apart from the dock along the bottom and, for as long as the
 * pile is being looked through, the comics spread out above that.
 *
 * @param isDark whether the page behind it is.
 * @param isVisible false while something else needs the bottom of the page.
 * @param explainsPile whether to say what can be done with the pile.
 */
@Composable
fun HomeDock(
    places: List<DockPlace>,
    comics: List<PileComic>,
    onRead: (PileComic) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    explainsPile: Boolean = false,
    onExplained: () -> Unit = {},
    pileState: PileState = rememberPileState(),
) {
    LaunchedEffect(isVisible) { if (!isVisible) pileState.close() }
    LaunchedEffect(explainsPile, pileState.isOpen, comics.size) {
        if (!explainsPile || comics.size < 2) return@LaunchedEffect
        // Whoever has found out doesn't need to be told
        if (!pileState.isOpen) delay(EXPLAINED_FOR)
        onExplained()
    }

    Box(modifier = modifier.fillMaxSize()) {
        PileBackdrop(comics = comics, state = pileState, onRead = onRead)
        AnimatedVisibility(
            visible = isVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(bottom = Space.Small),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            Column(horizontalAlignment = Alignment.End) {
                AnimatedVisibility(
                    visible = explainsPile && comics.size > 1 && !pileState.isOpen,
                    enter = fadeIn(Motion.fade()),
                    exit = fadeOut(Motion.fade()),
                ) {
                    PileNote()
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // With nothing next to them there's room to say where you are
                    Places(places = places, isDark = isDark, showsName = comics.isEmpty())
                    PileInDock(comics = comics, state = pileState, onRead = onRead)
                }
            }
        }
        if (isVisible) SpreadPile(comics = comics, state = pileState)
    }
}

/** A note stuck above the pile, the first time there is one. Low enough not to cover the buttons above it. */
@Composable
private fun PileNote() {
    Text(
        text = stringResource(MR.strings.pile_explained),
        modifier = Modifier
            .padding(bottom = Space.Small)
            .shadow(6.dp, Corners.Card)
            .drawBehind { drawRect(SceneColors.Paper) }
            .padding(horizontal = Space.Near, vertical = Space.Small),
        color = SceneColors.Ink,
        style = Print.Tag,
    )
}

@Composable
private fun Places(places: List<DockPlace>, isDark: Boolean, showsName: Boolean) {
    val background by animateColorAsState(if (isDark) DarkDock else LightDock, label = "dock")
    Surface(
        shape = Corners.Button,
        color = background,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .padding(Space.Small)
                .selectableGroup(),
        ) {
            places.forEach { Place(it, isDark, showsName) }
        }
    }
}

@Composable
private fun Place(place: DockPlace, isDark: Boolean, showsName: Boolean) {
    val background by animateColorAsState(
        when {
            !place.isSelected -> Color.Transparent
            isDark -> Color(0xFF3F5F80)
            else -> Color(0xFFD6E6F5)
        },
        label = "place",
    )
    val foreground by animateColorAsState(
        when {
            isDark && place.isSelected -> Color.White
            isDark -> Color(0xFFC9CBD1)
            place.isSelected -> Color(0xFF0E3F6D)
            else -> Color(0xFF4B4E55)
        },
        label = "placeIcon",
    )
    TooltipBox(
        positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(place.label) } },
        state = rememberTooltipState(),
        focusable = false,
    ) {
        Row(
            modifier = Modifier
                .height(PlaceHeight)
                .widthIn(min = PlaceWidth)
                .clip(Corners.Button)
                .drawBehind { drawRect(background) }
                .selectable(selected = place.isSelected, role = Role.Tab, onClick = place.onClick)
                .semantics { contentDescription = listOfNotNull(place.label, place.badgeDescription).joinToString() }
                .padding(horizontal = Space.Medium),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Icon(imageVector = place.icon, contentDescription = null, tint = foreground)
                if (place.badge != null) {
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
            AnimatedVisibility(visible = showsName && place.isSelected) {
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
}

/** The room to leave at the bottom of a page so that the dock doesn't cover the end of it. */
val HomeDockSpace = 64.dp

private val PlaceHeight = 46.dp
private val PlaceWidth = 50.dp
private val DarkDock = Color(0xF526282D)
private val LightDock = Color(0xF7FFFFFF)
private val EXPLAINED_FOR = 9.seconds
