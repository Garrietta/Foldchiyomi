package mihon.feature.upcoming

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.components.spineShadow
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.theme.DisplayFontFamily
import kotlinx.datetime.LocalDate
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** What is expected next, day by day: the right page of Updates on an open phone. */
@Composable
fun UpcomingPage(
    items: List<UpcomingUIModel>,
    onClickUpcoming: (Manga) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = remember(items) { items.groupByDay() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .spineShadow(atEnd = false)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical)),
        contentPadding = PaddingValues(start = 32.dp, end = 20.dp, bottom = 24.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(MR.strings.label_upcoming),
                modifier = Modifier.padding(vertical = 18.dp),
                fontFamily = DisplayFontFamily,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            )
        }
        if (days.isEmpty()) {
            item(key = "none") {
                Text(
                    text = stringResource(MR.strings.upcoming_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(items = days, key = { it.date.toString() }) { day ->
            UpcomingDay(day = day, onClickUpcoming = onClickUpcoming)
        }
    }
}

@Composable
private fun UpcomingDay(
    day: Day,
    onClickUpcoming: (Manga) -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = 20.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = relativeDateText(day.date),
            modifier = Modifier.padding(vertical = 10.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            day.manga.forEach { manga ->
                Column(
                    modifier = Modifier.width(88.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MangaCover.Book(
                        data = manga,
                        onClick = { onClickUpcoming(manga) },
                    )
                    Text(
                        text = manga.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class Day(val date: LocalDate, val manga: List<Manga>)

private fun List<UpcomingUIModel>.groupByDay(): List<Day> {
    val days = mutableListOf<Pair<LocalDate, MutableList<Manga>>>()
    forEach {
        when (it) {
            is UpcomingUIModel.Header -> days += it.date to mutableListOf()
            is UpcomingUIModel.Item -> days.lastOrNull()?.second?.add(it.manga)
        }
    }
    return days.map { (date, manga) -> Day(date, manga) }
}
