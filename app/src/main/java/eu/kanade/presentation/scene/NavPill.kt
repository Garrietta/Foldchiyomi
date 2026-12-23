package eu.kanade.presentation.scene

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.AppFontFamily

@Immutable
data class NavPillItem(
    val label: String,
    val icon: ImageVector,
    val isSelected: Boolean,
    val onClick: () -> Unit,
    val badge: String? = null,
    val badgeDescription: String? = null,
)

/** The way around the app. It floats over whatever page is open; only the place you're in is spelled out. */
@Composable
fun NavPill(
    items: List<NavPillItem>,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        if (isDark) Color(0xF526282D) else Color(0xF7FFFFFF),
        label = "navPill",
    )
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = background,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEach { NavPillButton(it, isDark) }
        }
    }
}

@Composable
private fun NavPillButton(item: NavPillItem, isDark: Boolean) {
    val background by animateColorAsState(
        when {
            !item.isSelected -> Color.Transparent
            isDark -> Color(0xFF3F5F80)
            else -> Color(0xFFD6E6F5)
        },
        label = "navPillButton",
    )
    val foreground by animateColorAsState(
        when {
            isDark && item.isSelected -> Color.White
            isDark -> Color(0xFFC9CBD1)
            item.isSelected -> Color(0xFF0E3F6D)
            else -> Color(0xFF4B4E55)
        },
        label = "navPillLabel",
    )
    Row(
        modifier = Modifier
            .height(46.dp)
            .defaultMinSize(minWidth = 52.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(background) }
            .selectable(selected = item.isSelected, role = Role.Tab, onClick = item.onClick)
            .semantics { contentDescription = listOfNotNull(item.label, item.badgeDescription).joinToString() }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Icon(imageVector = item.icon, contentDescription = null, tint = foreground)
            if (item.badge != null) {
                Badge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 13.dp)
                        .clearAndSetSemantics {},
                    containerColor = SceneColors.Blue,
                    contentColor = Color.White,
                ) {
                    Text(text = item.badge, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        AnimatedVisibility(
            visible = item.isSelected,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally(),
        ) {
            Text(
                text = item.label,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clearAndSetSemantics {},
                color = foreground,
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** The room to leave at the bottom of a page so that the pill doesn't cover the end of it. */
val NavPillSpace = 62.dp
