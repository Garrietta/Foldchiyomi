package eu.kanade.tachiyomi.ui.pile

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.history.model.LastRead

class ReadingPileTest {

    private fun read(comic: Long, at: Long) = LastRead(mangaId = comic, chapterId = comic * 10, readAt = at)

    private fun pile(lastReads: List<LastRead>, takenOff: Set<String> = emptySet()) =
        ReadingPile.pileOf(lastReads, takenOff).map { it.mangaId }

    @Test
    fun `It keeps the order comics were read in`() {
        pile(listOf(read(3, at = 300), read(1, at = 200), read(2, at = 100))) shouldBe listOf(3L, 1L, 2L)
    }

    @Test
    fun `It never gets taller than fits`() {
        pile((1L..30L).map { read(it, at = 1000 - it) }).size shouldBe ReadingPile.MOST
    }

    @Test
    fun `A comic that was taken off stays off until it's read again`() {
        pile(listOf(read(1, at = 200)), setOf("1:200")).shouldBeEmpty()
        pile(listOf(read(1, at = 201)), setOf("1:200")) shouldBe listOf(1L)
    }

    @Test
    fun `Taking one off makes room for the next`() {
        val lastReads = (1L..12L).map { read(it, at = 1000 - it) }
        pile(lastReads, setOf("1:999", "2:998")) shouldBe (3L..10L).toList()
    }

    @Test
    fun `Something unreadable in the settings is no reason to lose the pile`() {
        pile(listOf(read(1, at = 200)), setOf("", "x:y", "7")) shouldBe listOf(1L)
    }
}
