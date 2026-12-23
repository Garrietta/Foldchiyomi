package eu.kanade.presentation.reader.appbars

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderBottomBar(
    readingMode: ReadingMode,
    onClickReadingMode: () -> Unit,
    orientation: ReaderOrientation,
    onClickOrientation: () -> Unit,
    cropEnabled: Boolean,
    onClickCropBorder: () -> Unit,
    onClickSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null where there is no spread to shift - a single page, or a webtoon. */
    onClickShiftSpread: (() -> Unit)? = null,
    bubbleZoomEnabled: Boolean = false,
    /** Null where the viewer has no bubble zoom. */
    onClickBubbleZoom: (() -> Unit)? = null,
    /** Labelled buttons in two groups, one for each thumb, leaving the fold clear. */
    splitAtFold: Boolean = false,
) {
    val readingModeTool = Tool(
        icon = painterResource(readingMode.iconRes),
        label = stringResource(MR.strings.viewer),
        onClick = onClickReadingMode,
    )
    val orientationTool = Tool(
        icon = rememberVectorPainter(orientation.icon),
        label = stringResource(MR.strings.rotation_type),
        onClick = onClickOrientation,
    )
    val cropTool = Tool(
        icon = painterResource(if (cropEnabled) R.drawable.ic_crop_24dp else R.drawable.ic_crop_off_24dp),
        label = stringResource(MR.strings.reader_bar_crop),
        onClick = onClickCropBorder,
        checked = cropEnabled,
    )
    val shiftSpreadTool = onClickShiftSpread?.let {
        Tool(
            icon = painterResource(R.drawable.ic_shift_spread_24dp),
            label = stringResource(MR.strings.reader_bar_shift),
            onClick = it,
        )
    }
    val bubbleZoomTool = onClickBubbleZoom?.let {
        Tool(
            icon = painterResource(R.drawable.ic_bubble_zoom_24dp),
            label = stringResource(MR.strings.pref_bubble_zoom),
            onClick = it,
            checked = bubbleZoomEnabled,
        )
    }
    val settingsTool = Tool(
        icon = rememberVectorPainter(MaterialSymbols.Rounded.Settings),
        label = stringResource(MR.strings.action_settings),
        onClick = onClickSettings,
    )
    val firstTools = listOf(readingModeTool, orientationTool, cropTool)
    val lastTools = listOfNotNull(shiftSpreadTool, bubbleZoomTool, settingsTool)

    Row(
        modifier = modifier
            .pointerInput(Unit) {},
        horizontalArrangement = if (splitAtFold) Arrangement.Start else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (splitAtFold) {
            firstTools.forEach { LabelledTool(it) }
            Spacer(modifier = Modifier.weight(1f))
            lastTools.forEach { LabelledTool(it) }
        } else {
            (firstTools + lastTools).forEach { tool ->
                IconButton(
                    onClick = tool.onClick,
                    modifier = Modifier.semantics { tool.checked?.let { selected = it } },
                ) {
                    Icon(
                        painter = tool.icon,
                        contentDescription = tool.label,
                        tint = if (tool.checked == true) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelledTool(tool: Tool) {
    val checked = tool.checked == true
    Surface(
        onClick = tool.onClick,
        modifier = Modifier
            .width(96.dp)
            .height(64.dp)
            .semantics {
                role = Role.Button
                tool.checked?.let { selected = it }
            },
        shape = RoundedCornerShape(12.dp),
        color = if (checked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(painter = tool.icon, contentDescription = null)
            Text(
                text = tool.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private class Tool(
    val icon: Painter,
    val label: String,
    val onClick: () -> Unit,
    /** Null for a button that opens something rather than turning it on or off. */
    val checked: Boolean? = null,
)
