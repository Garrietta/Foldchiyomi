package eu.kanade.tachiyomi.data.gemini

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga

class SettledFactsTest {

    private val facts = mutableMapOf<Long, ComicFacts>()
    private val library = mutableListOf<LibraryManga>()

    private fun add(title: String, lead: String, family: String = lead, publisher: String = "Marvel"): Long {
        val id = 100L + library.size
        library += comic(id, title)
        facts[id] = ComicFacts(publisher, lead, family)
        return id
    }

    private fun lead(id: Long) = settle(library, facts).getValue(id).lead
    private fun family(id: Long) = settle(library, facts).getValue(id).family

    private fun boxes() = BoxPlan.arrange(library, settle(library, facts))
    private fun titles(box: Box) = box.comics.map { id -> library.single { it.id == id }.manga.title }

    private fun addHulks() {
        listOf("Mythos: Hulk", "Immortal Hulk", "Hulk", "Immortal Hulk: Time Of Monsters")
            .forEach { add(it, "Hulk", "Avengers") }
    }

    private fun addMarvel() {
        add("Annihilation 2099", "Marvel Universe", "Marvel Events")
        add("Thanos Wins by Donny Cates", "Thanos", "Cosmic Marvel")
        add("Guardians of the Galaxy", "Guardians of the Galaxy", "Cosmic Marvel")
        add("Strange Academy: Blood Hunt", "Strange Academy")
    }

    @Test
    fun `everything about the Hulk is in one box, whatever Gemini said about his family`() {
        addHulks()
        addMarvel()
        repeat(60) { add("Batman $it", "Batman", publisher = "DC") }
        add("The Incredible Hulk (2023-)", "Hulk")
        add("The Infernal Hulk (2025-)", "The Hulk", "Hulk")

        boxes().map { it.name to it.comics.size } shouldContainExactlyInAnyOrder
            listOf("Batman" to 60, "Hulk" to 6, "More Marvel" to 4)
    }

    @Test
    fun `the same name with more words is the same name`() {
        addHulks()
        val incredible = add("The Incredible Hulk (2023-)", "The Incredible Hulk")
        val future = add("Hulk 2099", "Incredible Hulk 2099", "2099")
        val cousin = add("Sensational She-Hulk", "She-Hulk")

        lead(incredible) shouldBe "Hulk"
        lead(future) shouldBe "Hulk"
        family(future) shouldBe "Avengers"
        lead(cousin) shouldBe "She-Hulk"
    }

    @Test
    fun `a name isn't given up for one that hardly any comic has, or somebody else's`() {
        repeat(3) { add("Captain America $it", "Captain America") }
        add("America", "America")
        repeat(3) { add("The Flash $it", "The Flash", publisher = "DC") }
        val gordon = add("Flash Gordon", "Flash Gordon", publisher = "Mad Cave")
        add("Marvels", "Marvel")
        val captain = add("Captain Marvel", "Captain Marvel")

        lead(100) shouldBe "Captain America"
        lead(gordon) shouldBe "Flash Gordon"
        lead(captain) shouldBe "Captain Marvel"
    }

    @Test
    fun `a title has a say in who it's about`() {
        addHulks()
        repeat(2) { add("Wolverine $it", "Wolverine", "X-Men") }
        val doctor = add("The Incredible Hulk's Last Stand", "Bruce Banner", "Bruce Banner")
        val team = add("The Incredible Hulk (2023-)", "Avengers")
        val daken = add("Daken: Dark Wolverine", "Daken", "X-Men")

        lead(doctor) shouldBe "Hulk"
        family(doctor) shouldBe "Avengers"
        lead(team) shouldBe "Hulk"
        lead(daken) shouldBe "Daken"
    }

    @Test
    fun `when two meet it's about the one named first`() {
        addHulks()
        repeat(5) { add("Wolverine $it", "Wolverine", "X-Men") }
        repeat(5) { add("The Amazing Spider-Man $it", "Spider-Man") }
        val versus = listOf(
            add("The Infernal Hulk vs. Wolverine (2026-)", "Wolverine", "X-Men"),
            add("The Infernal Hulk vs. Spider-Man (2026-)", "Spider-Man"),
            add("The Infernal Hulk vs. Avengers (2026-)", "Avengers"),
            add("The Infernal Hulk vs. Fantastic Four (2026-)", "Infernal Hulk"),
        )
        val visitors = add("Aliens vs. Avengers", "Avengers")

        versus.map(::lead).distinct() shouldBe listOf("Hulk")
        versus.map(::family).distinct() shouldBe listOf("Avengers")
        lead(visitors) shouldBe "Avengers"
    }

    @Test
    fun `comics that were left over go to their own box, and the others stay where they are`() {
        addHulks()
        addMarvel()
        val incredible = add("The Incredible Hulk (2023-)", "Hulk")
        val byHand = add("Hulk: Grand Design", "Hulk")
        val unknown = 999L
        val before = listOf(
            Box("Hulk", listOf(100, 101, 102, 103)),
            Box("Favourites", listOf(byHand)),
            Box("More Marvel", listOf(incredible, 104, 105, 106, 107, unknown)),
        )

        val after = BoxPlan.tidy(before, settle(library, facts))

        after.map { it.name } shouldBe before.map { it.name }
        titles(after[0]) shouldBe listOf(
            "Mythos: Hulk",
            "Immortal Hulk",
            "Hulk",
            "Immortal Hulk: Time Of Monsters",
            "The Incredible Hulk (2023-)",
        )
        after[1] shouldBe before[1]
        after[2].comics shouldBe listOf(104L, 105L, 106L, 107L, unknown)
        BoxPlan.tidy(after, settle(library, facts)) shouldBe after
    }

    @Test
    fun `a new comic goes to a box of its own before one for what's left over`() {
        addHulks()
        addMarvel()
        val boxes = listOf(Box("Hulk", listOf(100)), Box("More Marvel", listOf(101, 102, 103, 104)))
        val versus = add("The Infernal Hulk vs. Avengers (2026-)", "Hulk", "Marvel Events")

        BoxPlan.add(versus, boxes, settle(library, facts))[0].comics shouldBe listOf(100L, versus)
    }
}
