package eu.kanade.presentation.scene

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ComicNamesTest {

    @Test
    fun `Takes the years off a title`() {
        ComicName.of("Absolute Batman (2024-)") shouldBe ComicName("Absolute Batman", 2024, null, isRunning = true)
        ComicName.of("Absolute Batman (2024- )") shouldBe ComicName("Absolute Batman", 2024, null, isRunning = true)
        ComicName.of("Batman (2016-2025)") shouldBe ComicName("Batman", 2016, 2025)
        ComicName.of("Saga (2012 – Present)") shouldBe ComicName("Saga", 2012, null, isRunning = true)
        ComicName.of("Batman: Year One (1987)") shouldBe ComicName("Batman: Year One", 1987)
    }

    @Test
    fun `Leaves other titles alone`() {
        ComicName.of("Spider-Man (Digital)") shouldBe ComicName("Spider-Man (Digital)")
        ComicName.of("(2024)") shouldBe ComicName("(2024)")
        ComicName.of("2000 AD") shouldBe ComicName("2000 AD")
    }

    @Test
    fun `Keeps a year where two series would read the same`() {
        shortComicNames(listOf("Batman (2011-2016)", "Batman (2016-)", "Saga (2012-)")) shouldBe
            listOf("Batman 2011", "Batman 2016", "Saga")
    }

    @Test
    fun `Finds the number an issue is known by`() {
        issueLabel("#25", 25.0, "Annual") shouldBe "#25"
        issueLabel("Absolute Batman #12.5 (2024)", 12.5, "Annual") shouldBe "#12.5"
        issueLabel("Issue 7", 7.0, "Annual") shouldBe "#7"
        issueLabel("Annual #1", 1.0, "Annual") shouldBe "Annual #1"
        issueLabel("The Long Halloween", -1.0, "Annual") shouldBe "The Long Halloween"
    }
}
