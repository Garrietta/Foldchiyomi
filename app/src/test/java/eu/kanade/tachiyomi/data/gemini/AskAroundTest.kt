package eu.kanade.tachiyomi.data.gemini

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.time.Duration.Companion.seconds

class AskAroundTest {

    private val asked = mutableListOf<String>()
    private val pauses = listOf(3.seconds, 12.seconds)

    private fun fail(reason: GeminiException.Reason): Nothing = throw GeminiException(reason)

    private suspend fun ask(answer: (model: String, times: Int) -> String): String {
        return askAround(listOf("a", "b"), pauses) { model ->
            asked += model
            answer(model, asked.count { it == model })
        }
    }

    @Test
    fun `asks another model when one is busy, and all of them again later`() = runTest {
        ask { model, times ->
            if (model == "b" && times == 2) "yes" else fail(GeminiException.Reason.Busy)
        } shouldBe "yes"
        asked shouldContainExactly listOf("a", "b", "a", "b")
    }

    @Test
    fun `gives up when nobody has time`() = runTest {
        shouldThrow<GeminiException> { ask { _, _ -> fail(GeminiException.Reason.OverLimit) } }
            .reason shouldBe GeminiException.Reason.OverLimit
        asked.size shouldBe 6
    }

    @Test
    fun `taking too long is being busy, but having no connection isn't`() = runTest {
        ask { model, _ -> if (model == "a") throw IOException("timeout", InterruptedIOException()) else "yes" } shouldBe
            "yes"
        shouldThrow<IOException> { ask { _, _ -> throw IOException("no route") } }
    }

    @Test
    fun `doesn't ask again what won't change`() = runTest {
        shouldThrow<GeminiException> { ask { _, _ -> fail(GeminiException.Reason.BadKey) } }
        asked shouldContainExactly listOf("a")
        asked.clear()
        shouldThrow<GeminiException> { ask { _, _ -> fail(GeminiException.Reason.NoSuchModel) } }
            .reason shouldBe GeminiException.Reason.NoSuchModel
        asked shouldContainExactly listOf("a", "b")
    }

    @Test
    fun `a model that's gone isn't asked twice`() = runTest {
        ask { model, times ->
            when {
                model == "a" -> fail(GeminiException.Reason.NoSuchModel)
                times < 3 -> fail(GeminiException.Reason.Busy)
                else -> "yes"
            }
        } shouldBe "yes"
        asked shouldContainExactly listOf("a", "b", "b", "b")
    }

    @Test
    fun `Picks the newest flash model that can answer`() {
        val usable = listOf("generateContent")
        newestFlashModel(
            listOf(
                GeminiModel("models/gemini-3.8-flash", usable),
                GeminiModel("models/gemini-3.10-flash", usable),
                GeminiModel("models/gemini-3.5-flash-lite", usable),
                GeminiModel("models/gemini-4.0-flash", listOf("embedContent")),
                GeminiModel("models/gemini-4-argon", usable),
            ),
        ) shouldBe "gemini-3.10-flash"
        newestFlashModel(emptyList()).shouldBeNull()
    }
}
