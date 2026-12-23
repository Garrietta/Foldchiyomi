package eu.kanade.tachiyomi.data.cache

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ChapterCacheSizeTest {
    private val megabyte = 1024L * 1024

    @Test
    fun `A phone that is nearly full keeps the size it always had`() {
        cacheSize(300 * megabyte) shouldBe 100 * megabyte
    }

    @Test
    fun `It grows with the space there is, up to a limit`() {
        cacheSize(10_000 * megabyte) shouldBe 200 * megabyte
        cacheSize(200_000 * megabyte) shouldBe 512 * megabyte
    }
}
