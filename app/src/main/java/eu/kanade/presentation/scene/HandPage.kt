package eu.kanade.presentation.scene

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.tachiyomi.R
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.rounded.MoreHoriz
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** A place with a ledge to stand a comic on. */
enum class Ledge(@DrawableRes internal val image: Int, internal val isDark: Boolean) {
    Bookcase(R.drawable.scene_shelf_ledge, isDark = true),
    Store(R.drawable.scene_store_ledge, isDark = false),
}

/**
 * The comic that has been taken off the shelf, stood where it can be looked at, with what can be done with it below.
 *
 * It takes up either one page of the open phone or, when [fillsScreen], the whole cover screen.
 */
@Composable
fun HandPage(
    ledge: Ledge,
    title: String,
    status: String?,
    fillsScreen: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    comic: @Composable (maxHeight: Dp) -> Unit = {},
) {
    val scene = rememberSceneImage(ledge.image)
    val titleColor = if (ledge.isDark) Color.White else SceneColors.Ink
    val statusColor = if (ledge.isDark) SceneColors.OnWoodSoft else SceneColors.InkSoft

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val statusBar = statusBarHeight()
        val navigationBar = navigationBarHeight()
        val isWide = maxWidth > maxHeight && maxHeight < SidewaysBelow

        val zoom = if (fillsScreen && !isWide) FULL_SCREEN_ZOOM else 1f
        val belowLedge = when {
            isWide -> navigationBar + 28.dp
            fillsScreen -> InfoHeight + 50.dp + navigationBar + 16.dp
            else -> InfoHeight + 34.dp + navigationBar + NavPillSpace
        }
        val naturalScale = (maxWidth / SceneWidth).coerceAtLeast(1f) * zoom
        val ledgeTop = min(LedgeInScene * naturalScale, maxHeight - belowLedge)
        // The scene has to reach the bottom of the page from wherever its ledge has ended up
        val scale = maxOf(naturalScale, (maxHeight - ledgeTop) / (SceneHeight - LedgeInScene), ledgeTop / LedgeInScene)
        val comicSpace = max(ledgeTop - statusBar - (if (onBack != null && !isWide) 44.dp else 20.dp), 80.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val width = SceneWidth.toPx() * scale
                    drawSceneAt(
                        image = scene,
                        topLeft = Offset((size.width - width) / 2f, (ledgeTop - LedgeInScene * scale).toPx()),
                        width = width,
                    )
                },
        )

        val comicWidth = if (isWide) maxWidth * 0.46f else maxWidth
        Box(
            modifier = Modifier
                .width(comicWidth)
                .height(ledgeTop),
            contentAlignment = Alignment.BottomCenter,
        ) {
            comic(min(comicSpace, if (fillsScreen) 408.dp else 354.dp))
        }

        Column(
            modifier = if (isWide) {
                Modifier
                    .offset(x = comicWidth)
                    .width(maxWidth - comicWidth)
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 24.dp)
            } else {
                Modifier
                    .offset(y = ledgeTop + if (fillsScreen) 50.dp else 34.dp)
                    .width(maxWidth)
                    .padding(horizontal = 24.dp)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val titleSize = when {
                title.length <= 25 -> 28.sp
                title.length <= 34 -> 23.sp
                else -> 19.sp
            }
            Text(
                text = title,
                color = titleColor,
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleSize,
                lineHeight = titleSize * 1.2f,
                letterSpacing = (-0.3).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (status != null) {
                Text(
                    text = status,
                    modifier = Modifier.padding(top = 2.dp),
                    color = statusColor,
                    fontFamily = AppFontFamily,
                    fontSize = 15.5.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(13.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions()
            }
        }

        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(start = 8.dp, top = statusBar + 2.dp)
                    .size(48.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.AutoMirroredRounded.ArrowBack,
                    contentDescription = stringResource(MR.strings.action_put_back),
                    tint = titleColor,
                )
            }
        }
    }
}

/**
 * Brings something in from the side it was taken from. Restarts whenever [key] changes.
 *
 * @param isLoose whether it's something that would swing a little when moved by hand.
 */
@Composable
fun Modifier.takenFromShelf(key: Any?, isLoose: Boolean = true): Modifier {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(durationMillis = 420, easing = SettleEasing)) }
    return graphicsLayer {
        val remaining = 1f - progress.value
        alpha = (progress.value * 2.5f).coerceAtMost(1f)
        translationX = 72.dp.toPx() * remaining
        if (isLoose) {
            translationY = -26.dp.toPx() * remaining
            rotationZ = 3f * remaining
        }
        // A layer of its own would cut off the spine and the shadow, which are drawn past the edges
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

@Composable
fun HandButton(
    text: String,
    onClick: () -> Unit,
    onDark: Boolean,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(if (isMain) SceneColors.Blue else quietButtonColor(onDark)) }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (isMain) 28.dp else 23.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (isMain || onDark) Color.White else SceneColors.Ink,
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.5.sp,
            maxLines = 1,
        )
    }
}

@Immutable
data class HandMenuItem(
    val text: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** The round button with everything that isn't needed often. */
@Composable
fun HandMenuButton(
    items: List<HandMenuItem>,
    onDark: Boolean,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(quietButtonColor(onDark)) }
                .clickable(role = Role.Button) { isOpen = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.MoreHoriz,
                contentDescription = stringResource(MR.strings.action_menu_overflow_description),
                tint = if (onDark) Color.White else SceneColors.Ink,
            )
        }
        PaperTheme {
            DropdownMenu(
                expanded = isOpen,
                onDismissRequest = { isOpen = false },
                modifier = Modifier.width(244.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(text = item.text, fontSize = 16.sp) },
                        leadingIcon = { Icon(imageVector = item.icon, contentDescription = null) },
                        onClick = {
                            isOpen = false
                            item.onClick()
                        },
                    )
                }
            }
        }
    }
}

private fun quietButtonColor(onDark: Boolean): Color {
    return if (onDark) Color.White.copy(alpha = 0.16f) else SceneColors.Ink.copy(alpha = 0.09f)
}

private val SettleEasing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)

private val SceneHeight = 751.dp
private val LedgeInScene = 456.dp

/** Title, status line and buttons. */
private val InfoHeight = 132.dp
private val SidewaysBelow = 560.dp
private const val FULL_SCREEN_ZOOM = 1.14f
