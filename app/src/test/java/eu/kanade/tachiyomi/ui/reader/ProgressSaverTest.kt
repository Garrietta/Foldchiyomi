package eu.kanade.tachiyomi.ui.reader

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressSaverTest {

    private fun page(number: Int, chapter: Long = 1, isRead: Boolean = false) = ReadingProgress(chapter, number, isRead)

    @Test
    fun `The first page is saved right away`() = runTest {
        val saved = mutableListOf<ReadingProgress>()
        val saver = ProgressSaver(backgroundScope, 600.milliseconds) { saved += it }

        saver.record(page(3))
        runCurrent()

        saved shouldBe listOf(page(3))
    }

    @Test
    fun `Flipping through pages only saves the last one of them`() = runTest {
        val saved = mutableListOf<ReadingProgress>()
        val saver = ProgressSaver(backgroundScope, 600.milliseconds) { saved += it }

        repeat(20) {
            saver.record(page(it))
            advanceTimeBy(20.milliseconds)
        }
        advanceTimeBy(1200.milliseconds)

        saved.first() shouldBe page(0)
        saved.last() shouldBe page(19)
        saved.size shouldBe 2
    }

    @Test
    fun `A slow write never ends up after a later one`() = runTest {
        val saved = mutableListOf<ReadingProgress>()
        val saver = ProgressSaver(backgroundScope, 100.milliseconds) {
            // The earlier the page, the longer it takes
            delay((500 - it.page * 100L).coerceAtLeast(0).milliseconds)
            saved += it
        }

        (0..4).forEach {
            saver.record(page(it))
            advanceTimeBy(110.milliseconds)
        }
        advanceTimeBy(3000.milliseconds)

        saved shouldBe saved.sortedBy { it.page }
        saved.last() shouldBe page(4)
    }

    @Test
    fun `Leaving saves what was still waiting`() = runTest {
        val saved = mutableListOf<ReadingProgress>()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val saver = ProgressSaver(scope, 600.milliseconds) { saved += it }

        saver.record(page(1))
        runCurrent()
        saver.record(page(2))
        saver.record(page(0, chapter = 2))
        scope.cancel()
        saver.flush()

        saved shouldBe listOf(page(1), page(2), page(0, chapter = 2))
    }

    @Test
    fun `It starts again after a quiet spell`() = runTest {
        val saved = mutableListOf<ReadingProgress>()
        val saver = ProgressSaver(backgroundScope, 600.milliseconds) { saved += it }

        saver.record(page(1))
        advanceTimeBy(5000.milliseconds)
        saved.clear()
        saved.shouldBeEmpty()
        saver.record(page(2, isRead = true))
        runCurrent()

        saved shouldBe listOf(page(2, isRead = true))
    }
}
