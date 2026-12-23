package eu.kanade.presentation.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DockSlideTest {

    private var ticks = 0
    private val slide = DockSlide(
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks++
            }
        },
    ).apply { repeat(4) { spans[it] = Rect(it * 50f, 0f, it * 50f + 50f, 46f) } }

    private fun follow(x: Float, y: Float = 20f) = slide.follow(Offset(x, y), farAbove = -72f)

    @Test
    fun `the marker goes with the finger and lights up the nearest place`() {
        follow(110f)
        slide.finger shouldBe 110f
        slide.lit shouldBe 2
        slide.chosen(from = 0, speed = 0f, flick = 400f) shouldBe 2
    }

    @Test
    fun `it can be felt once for every place`() {
        listOf(20f, 30f, 60f, 70f, 120f).forEach { follow(it) }
        ticks shouldBe 3
    }

    @Test
    fun `the marker stays on the bar`() {
        follow(500f)
        slide.finger shouldBe 175f
        slide.lit shouldBe 3
        follow(-90f)
        slide.finger shouldBe 25f
        slide.lit shouldBe 0
    }

    @Test
    fun `far above the bar means none of them`() {
        follow(110f)
        follow(110f, y = -80f)
        slide.lit shouldBe null
        slide.chosen(from = 0, speed = 900f, flick = 400f) shouldBe null
    }

    @Test
    fun `a short flick goes one place along, and nowhere at the end`() {
        follow(70f)
        slide.chosen(from = 1, speed = 900f, flick = 400f) shouldBe 2
        slide.chosen(from = 1, speed = -900f, flick = 400f) shouldBe 0
        slide.chosen(from = 1, speed = 100f, flick = 400f) shouldBe 1
        slide.letGo()
        follow(20f)
        slide.chosen(from = 0, speed = -900f, flick = 400f) shouldBe 0
    }

    @Test
    fun `coming back to where it was isn't a flick`() {
        follow(70f)
        follow(110f)
        follow(80f)
        slide.chosen(from = 1, speed = -900f, flick = 400f) shouldBe 1
        slide.letGo()
        follow(70f)
        slide.chosen(from = 1, speed = -900f, flick = 400f) shouldBe 0
    }

    @Test
    fun `a place that's wider than the others is lit all along it`() {
        slide.spans[0] = Rect(0f, 0f, 60f, 46f)
        slide.spans[1] = Rect(60f, 0f, 200f, 46f)
        slide.spans[2] = Rect(200f, 0f, 260f, 46f)
        slide.spans[3] = Rect(260f, 0f, 320f, 46f)
        follow(65f)
        slide.lit shouldBe 1
        follow(195f)
        slide.lit shouldBe 1
        slide.chosen(from = 1, speed = 900f, flick = 400f) shouldBe 2
        follow(205f)
        slide.lit shouldBe 2
        follow(5f)
        slide.finger shouldBe 30f
    }

    @Test
    fun `nothing is lit after letting go`() {
        follow(110f)
        slide.letGo()
        slide.lit shouldBe null
        slide.finger shouldBe null
    }
}
