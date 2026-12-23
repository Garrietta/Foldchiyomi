package eu.kanade.tachiyomi.ui.updates

import eu.kanade.tachiyomi.data.download.model.Download
import io.kotest.matchers.shouldBe
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.updates.model.UpdatesWithRelations

class NewIssuesTest {
    private val monday = 1L
    private val tuesday = 2L

    private fun issue(comic: Long, number: Int, day: Long, read: Boolean = false) = UpdatesItem(
        update = UpdatesWithRelations(
            mangaId = comic,
            mangaTitle = "Comic $comic",
            chapterId = comic * 100 + number,
            chapterName = "#$number",
            scanlator = null,
            chapterUrl = "",
            read = read,
            bookmark = false,
            lastPageRead = 0,
            sourceId = 1,
            dateFetch = day,
            coverData = MangaCover(comic, 1, true, null, 0),
        ),
        downloadStateProvider = { Download.State.NOT_DOWNLOADED },
        downloadProgressProvider = { 0 },
    )

    private fun List<UpdatesItem>.days() = byDay { LocalDate(2026, 12, it.update.dateFetch.toInt()) }

    @Test
    fun `Every day gets a rack of its own, newest first`() {
        val days = listOf(issue(1, 5, tuesday), issue(2, 9, tuesday), issue(1, 4, monday)).days()

        days.map { it.date.day } shouldBe listOf(2, 1)
        days.map { day -> day.stacks.map { it.mangaId } } shouldBe listOf(listOf(1L, 2L), listOf(1L))
    }

    @Test
    fun `Issues of one comic that came in together are one stack, in reading order`() {
        val stack = listOf(issue(1, 12, monday), issue(1, 11, monday), issue(1, 10, monday))
            .days().single().stacks.single()

        stack.issues.map { it.update.chapterName } shouldBe listOf("#10", "#11", "#12")
        stack.isRead shouldBe false
    }

    @Test
    fun `A stack opens at the first issue that hasn't been read`() {
        val stack = listOf(
            issue(1, 12, monday),
            issue(1, 11, monday),
            issue(1, 10, monday, read = true),
        ).days().single().stacks.single()

        stack.next.chapterName shouldBe "#11"
    }

    @Test
    fun `A stack that has been read opens at the newest`() {
        val stack = listOf(issue(1, 12, monday, read = true), issue(1, 11, monday, read = true))
            .days().single().stacks.single()

        stack.isRead shouldBe true
        stack.next.chapterName shouldBe "#12"
    }
}
