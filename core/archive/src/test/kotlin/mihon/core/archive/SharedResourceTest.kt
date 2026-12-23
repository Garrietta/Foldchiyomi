package mihon.core.archive

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SharedResourceTest {

    @Test
    fun `It is freed at once when nobody is using it`() {
        var freed = 0
        val resource = SharedResource { freed++ }

        resource.close()
        resource.close()

        freed shouldBe 1
    }

    @Test
    fun `It outlives being closed for as long as somebody is using it`() {
        var freed = 0
        val resource = SharedResource { freed++ }
        resource.acquire() shouldBe true
        resource.acquire() shouldBe true

        resource.close()
        freed shouldBe 0
        resource.release()
        freed shouldBe 0
        resource.release()

        freed shouldBe 1
    }

    @Test
    fun `Nobody new gets to use it once it has been closed`() {
        val resource = SharedResource {}
        resource.close()

        resource.acquire() shouldBe false
    }
}
