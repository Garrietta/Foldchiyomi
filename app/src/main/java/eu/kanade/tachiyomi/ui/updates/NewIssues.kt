package eu.kanade.tachiyomi.ui.updates

import androidx.compose.runtime.Immutable
import kotlinx.datetime.LocalDate
import tachiyomi.domain.chapter.service.ChapterRecognition

/** What came in on one day. */
@Immutable
data class NewIssuesDay(
    val date: LocalDate,
    val stacks: List<IssueStack>,
)

/** The issues of one comic that came in on the same day, in the order they're read. */
@Immutable
data class IssueStack(val issues: List<UpdatesItem>) {
    private val any = issues.first().update

    val mangaId = any.mangaId
    val title = any.mangaTitle
    val cover = any.coverData

    val isRead = issues.all { it.update.read }
    val isSelected = issues.all { it.selected }

    /** The one to open: the first that hasn't been read, or the newest when they all have. */
    val next = (issues.firstOrNull { !it.update.read } ?: issues.last()).update
}

/** [UpdatesItem]s come newest first, and that's the order that days and the comics of a day are kept in. */
internal fun List<UpdatesItem>.byDay(dateOf: (UpdatesItem) -> LocalDate): List<NewIssuesDay> {
    return groupBy(dateOf).map { (date, items) ->
        NewIssuesDay(
            date = date,
            stacks = items
                .groupBy { it.update.mangaId }
                .map { (_, issues) -> IssueStack(issues.asReversed().sortedBy { it.number() }) },
        )
    }
}

internal fun UpdatesItem.number(): Double {
    return ChapterRecognition.parseChapterNumber(update.mangaTitle, update.chapterName)
}
