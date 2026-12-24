package eu.kanade.tachiyomi.data.gemini

import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class ComicFactsQuestionTest {

    private val json = Json { ignoreUnknownKeys = true }

    // Ids that can't be mistaken for the numbers the comics are given
    private val comics = listOf(comic(10, "Old Man Logan"), comic(20, "Saga"), comic(30, "Batman"), comic(40, "Batman"))

    private fun entry(number: Int, title: String, lead: String, family: String = lead, publisher: String = "Marvel") =
        """{"number":$number,"title":"$title","publisher":"$publisher","lead":"$lead","family":"$family","year":2016}"""

    private fun read(vararg entries: String) =
        ComicFactsQuestion.read(json, """{"comics":[${entries.joinToString()}]}""", comics)

    @Test
    fun `reads what a comic is`() {
        read(entry(1, "Old Man Logan", "Wolverine", "X-Men", "Marvel Comics")) shouldBe mapOf(
            10L to ComicFacts(publisher = "Marvel", lead = "Wolverine", family = "X-Men", year = 2016),
        )
    }

    @Test
    fun `a title counts for more than a number`() {
        read(entry(1, "Saga", "Saga")).keys shouldBe setOf(20L)
        // Unless there are more of that name, or none
        read(entry(4, "Batman", "Batman")).keys shouldBe setOf(40L)
        read(entry(1, "Wolverine: Old Man Logan", "Wolverine")).keys shouldBe setOf(10L)
    }

    @Test
    fun `nothing comes from nowhere or counts twice`() {
        read(entry(99, "Spawn", "Spawn"), entry(0, "", "Nobody"), entry(2, "Saga", " ")).shouldBeEmpty()
        read(entry(2, "Saga", "Saga"), entry(2, "Saga", "Batman")).getValue(20).lead shouldBe "Saga"
    }

    @Test
    fun `without a family it's the lead's own`() {
        read(entry(2, "Saga", "Saga", family = "")).getValue(20).family shouldBe "Saga"
    }

    @Test
    fun `reads JSON out of a code block, and nothing out of half an answer`() {
        val answer = "```json\n{\"comics\":[${entry(2, "Saga", "Saga")}]}\n```"
        ComicFactsQuestion.read(json, answer, comics).size shouldBe 1
        ComicFactsQuestion.read(json, """{"comics":[{"number":1,"tit""", comics).shouldBeEmpty()
    }

    @Test
    fun `asks about every comic, and for names that are in use`() {
        val question = ComicFactsQuestion.ask(comics, listOf(ComicFacts("Marvel", "Daredevil", "Street level")))
        question shouldContain """{"number":2,"title":"Saga"}"""
        question shouldContain "Daredevil, Street level"
        ComicFactsQuestion.ask(comics, emptyList()) shouldNotContain "in use already"
    }
}
