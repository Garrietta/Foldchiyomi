package eu.kanade.presentation.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import eu.kanade.presentation.util.formatChapterNumber
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * A series the way it would be printed: "Absolute Batman (2024-)" is Absolute Batman, which has run from 2024 to now.
 */
@Immutable
data class ComicName(
    val name: String,
    val firstYear: Int? = null,
    val lastYear: Int? = null,
    val isRunning: Boolean = false,
) {
    /** "2024 to now", or null when the title says nothing about it. */
    val years: String?
        @Composable
        @ReadOnlyComposable
        get() = when {
            firstYear == null -> null
            isRunning -> stringResource(MR.strings.comic_years_running, firstYear)
            lastYear != null && lastYear != firstYear -> stringResource(MR.strings.comic_years, firstYear, lastYear)
            else -> firstYear.toString()
        }

    companion object {
        private val yearsAtEnd = Regex(
            """\s*\((\d{4})\s*(?:([-\u2013\u2014])\s*(\d{4}|present|now|ongoing)?\s*)?\)\s*$""",
            RegexOption.IGNORE_CASE,
        )

        fun of(title: String): ComicName {
            val match = yearsAtEnd.find(title) ?: return ComicName(title.trim())
            val name = title.substring(0, match.range.first).trim()
            if (name.isEmpty()) return ComicName(title.trim())
            val lastYear = match.groupValues[3].toIntOrNull()
            return ComicName(
                name = name,
                firstYear = match.groupValues[1].toInt(),
                lastYear = lastYear,
                isRunning = match.groupValues[2].isNotEmpty() && lastYear == null,
            )
        }
    }
}

/** Drops the years that tell apart series of the same name, unless two of [titles] would then read the same. */
fun shortComicNames(titles: List<String>): List<String> {
    val names = titles.map(ComicName::of)
    val shared = names.groupingBy { it.name }.eachCount()
    return names.map {
        if (shared.getValue(it.name) > 1 && it.firstYear != null) "${it.name} ${it.firstYear}" else it.name
    }
}

private val numbered = Regex("""#\s?([\w.\u00BC-\u00BE]+)""")
private val annual = Regex("""\bannual\b""", RegexOption.IGNORE_CASE)

/** "#25" for an issue that has a number, however its source words it, and otherwise the name it was given. */
fun issueLabel(name: String, number: Double, annualName: String): String {
    val printed = numbered.find(name)?.groupValues?.get(1)?.trimEnd('.')?.ifEmpty { null }
    val label = when {
        printed != null -> "#$printed"
        number >= 0 -> "#${formatChapterNumber(number)}"
        else -> return name.trim()
    }
    return if (annual.containsMatchIn(name)) "$annualName $label" else label
}

@Composable
@ReadOnlyComposable
fun Chapter.issueLabel(): String {
    return issueLabel(name, chapterNumber, stringResource(MR.strings.issue_annual))
}
