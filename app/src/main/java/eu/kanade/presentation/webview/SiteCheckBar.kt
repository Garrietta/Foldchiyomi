package eu.kanade.presentation.webview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

enum class SiteCheckStage { Looking, Trying, NotYet }

/** Below the page of a site that has a check to go through: says what it's for, and when it's done. */
@Composable
fun SiteCheckBar(
    sourceName: String,
    stage: SiteCheckStage,
    onGoOn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), shadowElevation = 8.dp) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Space.Edge, vertical = Space.Medium),
            horizontalArrangement = Arrangement.spacedBy(Space.Edge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when (stage) {
                    SiteCheckStage.NotYet -> stringResource(MR.strings.site_check_not_yet)
                    else -> stringResource(MR.strings.site_check_explanation, sourceName)
                },
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                style = Print.Detail,
            )
            Button(onClick = onGoOn, enabled = stage != SiteCheckStage.Trying) {
                Text(
                    text = stringResource(
                        if (stage == SiteCheckStage.Trying) {
                            MR.strings.site_check_trying
                        } else {
                            MR.strings.site_check_go_on
                        },
                    ),
                )
            }
        }
    }
}
