package eu.kanade.tachiyomi.data.gemini

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga

class ShelfPlanTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun comic(id: Long, title: String) = LibraryManga(
        manga = Manga.create().copy(id = id, title = title),
        categories = emptyList(),
        totalChapters = 5,
        readCount = 1,
        bookmarkCount = 0,
        latestUpload = 0,
        chapterFetchedAt = 0,
        lastRead = 0,
    )

    // Ids that can't be mistaken for the numbers the comics are given
    private val library = listOf(comic(10, "Batman"), comic(20, "Saga"), comic(30, "Nightwing"), comic(40, "Hellboy"))

    @Test
    fun `Reads shelves in the order they were given`() {
        val answer = """{"shelves":[{"name":"Bat family","comics":[3,1]},{"name":"Image","comics":[2,4]}]}"""

        ShelfPlan.readShelves(json, answer, library)!!.shouldContainExactly(
            Shelf("Bat family", listOf(30, 10)),
            Shelf("Image", listOf(20, 40)),
        )
    }

    @Test
    fun `A comic can't stand in two places or come from nowhere`() {
        val answer = """{"shelves":[{"name":"A","comics":[1,1,99,0,-3]},{"name":"B","comics":[1,2]}]}"""

        ShelfPlan.readShelves(json, answer, library)!!.shouldContainExactly(
            Shelf("A", listOf(10)),
            Shelf("B", listOf(20)),
        )
    }

    @Test
    fun `Shelves of the same name are one shelf and nameless ones are none`() {
        val answer = """
            {"shelves":[{"name":" Image ","comics":[1]},{"name":"IMAGE","comics":[2]},{"name":" ","comics":[3]}]}
        """

        ShelfPlan.readShelves(json, answer, library)!!.shouldContainExactly(Shelf("Image", listOf(10, 20)))
    }

    @Test
    fun `Reads JSON out of a code block`() {
        val answer = "```json\n{\"shelves\":[{\"name\":\"All\",\"comics\":[1]}]}\n```"

        ShelfPlan.readShelves(json, answer, library)!!.shouldContainExactly(Shelf("All", listOf(10)))
    }

    @Test
    fun `An answer that was cut off or places nothing is no answer`() {
        ShelfPlan.readShelves(json, """{"shelves":[{"name":"A","com""", library).shouldBeNull()
        ShelfPlan.readShelves(json, """{"shelves":[]}""", library).shouldBeNull()
        ShelfPlan.readShelves(json, """{"shelves":[{"name":"A","comics":[77]}]}""", library).shouldBeNull()
    }

    @Test
    fun `New comics go next to the one they belong with`() {
        val newComics = listOf(comic(50, "Robin"), comic(60, "Monstress"), comic(70, "B.P.R.D."))
        // Numbered after the new ones: Batman 4, Nightwing 5, Saga 6
        val shelves = listOf("Bat family" to listOf(library[0], library[2]), "Image" to listOf(library[1]))
        val answer = """
            {"places":[
                {"comic":1,"shelf":"bat family","after":4},
                {"comic":2,"shelf":"Image","after":0},
                {"comic":3,"shelf":"Mike Mignola","after":0},
                {"comic":1,"shelf":"Image","after":6}
            ]}
        """

        ShelfPlan.readPlaces(json, answer, newComics, shelves)!!.shouldContainExactly(
            Shelf("Bat family", listOf(10, 50, 30)),
            Shelf("Image", listOf(60, 20)),
            Shelf("Mike Mignola", listOf(70)),
        )
    }

    @Test
    fun `A neighbour on another shelf only decides nothing`() {
        val shelves = listOf("A" to listOf(library[0]), "B" to listOf(library[1]))
        val answer = """{"places":[{"comic":1,"shelf":"B","after":2}]}"""

        ShelfPlan.readPlaces(json, answer, listOf(comic(50, "Robin")), shelves)!!.shouldContainExactly(
            Shelf("A", listOf(10)),
            Shelf("B", listOf(20, 50)),
        )
    }

    @Test
    fun `The question numbers every comic and names the shelves there are`() {
        val question = ShelfPlan.askForShelves(library, ownShelves = listOf("Favourites"))

        question shouldContain """{"number":4,"title":"Hellboy","issues":5,"read":1}"""
        question shouldContain "\"Favourites\""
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
