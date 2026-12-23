package tachiyomi.domain.history

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.firstUnreadFrom

class IssueToReadTest {

    /** 'r' has been read, '.' hasn't. */
    private fun issues(state: String) = state.mapIndexed { index, c ->
        Chapter.create().copy(id = index.toLong(), chapterNumber = index + 1.0, read = c == 'r')
    }

    private fun next(state: String, start: Int) = issues(state).firstUnreadFrom(start)?.chapterNumber

    @Test
    fun `An issue that was put down halfway is picked up again`() {
        next("rr...", start = 2) shouldBe 3.0
    }

    @Test
    fun `After a finished issue comes the next one`() {
        next("rrr..", start = 2) shouldBe 4.0
    }

    @Test
    fun `Issues that were read already are passed over`() {
        next("rrrr.", start = 1) shouldBe 5.0
    }

    @Test
    fun `Skipped issues are only for when there is nothing after`() {
        next("r..rr", start = 4) shouldBe 2.0
    }

    @Test
    fun `A comic that was never opened starts at the beginning`() {
        next("...", start = -1) shouldBe 1.0
    }

    @Test
    fun `Nothing is left of a finished comic`() {
        next("rrr", start = 2) shouldBe null
    }
}
