package mihon.core.archive

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.IOException

class EntryFinderTest {

    private class Tape(val names: List<String>) {
        var at = -1
        var isClosed = false
    }

    private val names = List(20) { "page $it" }
    private val tapes = mutableListOf<Tape>()
    private var steps = 0
    private val finder = EntryFinder(
        open = { Tape(names).also { tapes += it } },
        next = {
            it.isClosed shouldBe false
            steps++
            it.names.getOrNull(++it.at)
        },
        close = { it.isClosed = true },
    )

    private fun read(name: String): String? = finder.find(name)?.let {
        it.archive.names[it.archive.at].also { _ -> finder.putAside(it) }
    }

    @Test
    fun `pages in order take one pass through the archive`() {
        names.forEach { read(it) shouldBe it }
        steps shouldBe names.size
        tapes.size shouldBe 1
    }

    @Test
    fun `going back starts over without running to the end first`() {
        read("page 10")
        read("page 3") shouldBe "page 3"
        steps shouldBe 11 + 4
        tapes.map { it.isClosed } shouldBe listOf(true, false)
    }

    @Test
    fun `the same page twice is found again`() {
        read("page 4") shouldBe "page 4"
        read("page 4") shouldBe "page 4"
    }

    @Test
    fun `two pages at once each have their own place`() {
        val first = finder.find("page 1")!!
        val second = finder.find("page 2")!!
        (first.archive === second.archive) shouldBe false
        finder.putAside(first)
        finder.putAside(second)
        tapes.count { !it.isClosed } shouldBe 1
        read("page 3") shouldBe "page 3"
    }

    @Test
    fun `a page that isn't there is looked for from the start too`() {
        read("page 5")
        read("no such page") shouldBe null
        tapes.all { it.isClosed } shouldBe true
        read("page 0") shouldBe "page 0"
    }

    @Test
    fun `nothing stays open after closing`() {
        read("page 5")
        val inUse = finder.find("page 6")!!
        finder.close()
        inUse.archive.isClosed shouldBe false
        finder.putAside(inUse)
        tapes.all { it.isClosed } shouldBe true
        shouldThrow<IOException> { finder.find("page 7") }
    }
}
