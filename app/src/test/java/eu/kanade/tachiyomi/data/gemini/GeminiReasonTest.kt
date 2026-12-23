package eu.kanade.tachiyomi.data.gemini

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class GeminiReasonTest {

    @Test
    fun `an empty balance isn't a limit that goes away by itself`() {
        val message = "Your prepayment credits are depleted. Please go to AI Studio to manage your project and billing."
        reasonFor(402, message) shouldBe GeminiException.Reason.NoCredit
        reasonFor(429, message) shouldBe GeminiException.Reason.NoCredit
        reasonFor(402, "") shouldBe GeminiException.Reason.NoCredit
    }

    @Test
    fun `a used up allowance is a limit`() {
        reasonFor(429, "You exceeded your current quota") shouldBe GeminiException.Reason.OverLimit
    }

    @Test
    fun `only a complaint about the key is about the key`() {
        reasonFor(400, "API key not valid. Please pass a valid API key.") shouldBe GeminiException.Reason.BadKey
        reasonFor(400, "Unknown name responseFormat") shouldBe GeminiException.Reason.Other
        reasonFor(403, "") shouldBe GeminiException.Reason.BadKey
    }
}
