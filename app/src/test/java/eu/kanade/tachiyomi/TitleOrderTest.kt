package eu.kanade.tachiyomi

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.util.lang.compareToWithCollator

class TitleOrderTest {

    private fun inOrder(vararg titles: String) {
        titles.toList().shuffled(java.util.Random(7)).sortedWith(String::compareToWithCollator) shouldBe titles.toList()
        titles.toList().reversed().sortedWith(String::compareToWithCollator) shouldBe titles.toList()
    }

    @Test
    fun `Volumes go by number`() {
        inOrder("Bonewhite", "Bonewhite Volume 2", "Bonewhite Volume 3", "Bonewhite Volume 10", "Bonewhite Volume 21")
    }

    @Test
    fun `A number at the start doesn't get in the way`() {
        inOrder("9 Lives", "52", "100 Bullets", "Absolute Batman", "batman", "Catwoman")
    }

    @Test
    fun `Issues with something after their number stay together`() {
        inOrder("#1", "#1 Annual", "#2", "#2.5", "#10")
    }

    @Test
    fun `A very long number is no problem`() {
        inOrder("Agent 7", "Agent 99999999999999999999998", "Agent 99999999999999999999999")
    }
}
