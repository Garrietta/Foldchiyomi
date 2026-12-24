package eu.kanade.tachiyomi.data.gemini

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga

class BoxPlanTest {

    private val facts = mutableMapOf<Long, ComicFacts>()
    private val library = mutableListOf<LibraryManga>()

    private fun add(
        title: String,
        lead: String = title,
        family: String = lead,
        publisher: String = "Marvel",
        year: Int = 0,
        read: Long = 0,
    ): Long {
        val id = 100L + library.size
        library += comic(id, title, read)
        facts[id] = ComicFacts(publisher, lead, family, year)
        return id
    }

    private fun boxes() = BoxPlan.arrange(library, facts)
    private fun titlesIn(box: String) = boxes().single { it.name == box }.comics.map { id ->
        library.single { it.id == id }.manga.title
    }

    @Test
    fun `heroes don't end up between the indies`() {
        add("Deadpool vs. Old Man Logan", "Deadpool", "X-Men")
        add("Deadpool Kills The Marvel Universe Again", "Deadpool", "X-Men")
        listOf("Daken: Dark Wolverine", "Hellverine", "2020 iWolverine", "Old Man Logan")
            .forEach { add(it, "Wolverine", "X-Men") }
        listOf("Dark Avengers", "Avengers: Twilight", "Aliens vs. Avengers").forEach { add(it, "Avengers") }
        add("Vision", family = "Avengers")
        add("The Immortal Thor", "Thor", "Avengers")
        add("Guardians of the Galaxy", family = "Cosmic Marvel")
        add("Absolute Flash", "Flash", "Justice League", "DC")
        add("Absolute Martian Manhunter", "Martian Manhunter", "Justice League", "DC")
        add("Kingdom Come", "Justice League", publisher = "DC")
        add("The Power Fantasy", publisher = "Image")
        add("Essential Judge Dredd: Judgement Day", "Judge Dredd", publisher = "2000 AD")

        boxes().map { it.name } shouldContainExactly
            listOf("X-Men", "Avengers", "Justice League", BoxPlan.EVERYTHING_ELSE)
        titlesIn(BoxPlan.EVERYTHING_ELSE) shouldContainExactly
            listOf("Essential Judge Dredd: Judgement Day", "Guardians of the Galaxy", "The Power Fantasy")
    }

    @Test
    fun `every comic is in exactly one box`() {
        repeat(150) { add("Comic $it", "Lead ${it % 37}", "Family ${it % 11}", listOf("Marvel", "DC", "")[it % 3]) }
        repeat(5) { library += comic(900L + it, "Unknown $it") }
        boxes().flatMap { it.comics } shouldContainExactlyInAnyOrder library.map { it.id }
        titlesIn(BoxPlan.EVERYTHING_ELSE) shouldContain "Unknown 3"
    }

    @Test
    fun `there are never more boxes than anyone would look through`() {
        repeat(400) { add("Comic $it", "Lead ${it % 80}") }
        boxes().size shouldBe 18
        repeat(400) { add("Another $it", "Lead ${it % 40}", "Family ${it % 8}") }
        boxes().size shouldBe 18
        boxes().flatMap { it.comics }.size shouldBe 800
    }

    @Test
    fun `a character with enough comics gets out of a big family`() {
        repeat(9) { add("Batman $it", "Batman") }
        repeat(5) { add("Nightwing $it", "Nightwing", "Batman") }
        repeat(2) { add("Robin $it", "Robin", "Batman") }
        boxes().map { it.name to it.comics.size } shouldContainExactlyInAnyOrder
            listOf("Batman" to 11, "Nightwing" to 5)
    }

    @Test
    fun `a family isn't taken apart until hardly anything is left of it`() {
        repeat(8) { add("Wolverine $it", "Wolverine", "X-Men") }
        repeat(6) { add("Deadpool $it", "Deadpool", "X-Men") }
        add("Cable", family = "X-Men")
        boxes().map { it.name to it.comics.size } shouldContainExactlyInAnyOrder listOf("Wolverine" to 8, "X-Men" to 7)
    }

    @Test
    fun `a family of one character has the name of that one`() {
        repeat(4) { add("Wolverine $it", "Wolverine", "X-Men") }
        boxes().map { it.name } shouldContainExactly listOf("Wolverine")
    }

    @Test
    fun `what's left of a publisher is more of it, if there's any elsewhere`() {
        repeat(5) { add("Spider-Man $it", "Spider-Man") }
        listOf("Moon Knight", "Eternals", "Runaways", "Namor").forEach { add(it) }
        listOf("Saga", "Monstress", "Spawn", "Chew").forEach { add(it, publisher = "Image") }
        boxes().map { it.name } shouldContainExactlyInAnyOrder listOf("Spider-Man", "More Marvel", "Image")
    }

    @Test
    fun `spelling doesn't make for another box`() {
        listOf("Spider-Man", "Spider-Man", "Spiderman", "spider man").forEach { add("A", it) }
        boxes().map { it.name to it.comics.size } shouldContainExactly listOf("Spider-Man" to 4)
    }

    @Test
    fun `the most read comes first, and comics stand in the order they came out`() {
        repeat(4) { add("Hulk $it", "Hulk") }
        add("Batman: Year One", "Batman", publisher = "DC", year = 1987, read = 3)
        add("Batman", "Batman", publisher = "DC", year = 1940)
        add("Batman and something", "Batman", publisher = "DC")
        add("Absolute Batman", "Batman", publisher = "DC", year = 2024, read = 9)
        boxes().map { it.name } shouldContainExactly listOf("Batman", "Hulk")
        titlesIn("Batman") shouldContainExactly
            listOf("Batman", "Batman: Year One", "Absolute Batman", "Batman and something")
    }

    @Test
    fun `a new comic goes with its own kind, whatever the box is called by now`() {
        val old = List(3) { add("Spider-Man $it", "Spider-Man") } + List(3) { add("Venom $it", "Venom", "Spider-Man") }
        val indie = add("Saga", publisher = "Image")
        val boxes = listOf(Box("Spidey", old), Box("Image", listOf(indie)), Box("Empty", emptyList()))

        BoxPlan.add(add("Spider-Gwen", "Spider-Man"), boxes, facts)[0].comics.indexOf(107) shouldBe 3
        BoxPlan.add(add("Carnage", family = "Spider-Man"), boxes, facts)[0].comics.last() shouldBe 108
        BoxPlan.add(add("Chew", publisher = "Image"), boxes, facts)[1].comics shouldContainExactly listOf(indie, 109)
        val withNew = BoxPlan.add(add("Hellboy", publisher = "Dark Horse"), boxes, facts)
        withNew.map { it.name } shouldContainExactly listOf("Spidey", "Image", "Empty", BoxPlan.EVERYTHING_ELSE)
        BoxPlan.add(999, withNew, facts).map { it.name } shouldNotContain ""
        BoxPlan.add(999, withNew, facts).last().comics shouldContainExactly listOf(110, 999)
    }
}
