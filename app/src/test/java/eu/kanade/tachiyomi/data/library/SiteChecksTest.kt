package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.interceptor.CloudflareBypassException
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import java.io.IOException

@Execution(ExecutionMode.CONCURRENT)
class SiteChecksTest {

    private val shop = shop(7, "Corner shop")
    private val sourceManager = mockk<SourceManager> { coEvery { get(7) } returns shop }
    private val getManga = mockk<GetManga> { coEvery { await(any()) } answers { comic(firstArg()) } }
    private val checks = SiteChecks(InMemoryPreferenceStore(), Json, sourceManager, getManga)

    private fun shop(id: Long, name: String) = mockk<HttpSource> {
        every { this@mockk.id } returns id
        every { this@mockk.name } returns name
        every { getMangaUrl(any()) } returns "https://shop$id.example/comic"
        every { getHomeUrl() } returns "https://shop$id.example"
    }

    private fun comic(id: Long) = Manga.create().copy(id = id, url = "/$id", title = "Comic $id")

    @Test
    fun `a site that wants to see a browser is told apart from one that is broken`() {
        IOException("Failed", CloudflareBypassException()).asksForBrowser() shouldBe true
        Exception("Open in WebView to bypass site protection").asksForBrowser() shouldBe true
        IOException(Exception("Please solve the captcha in Webview")).asksForBrowser() shouldBe true
        HttpException(403).asksForBrowser() shouldBe true

        HttpException(404).asksForBrowser() shouldBe false
        HttpException(503).asksForBrowser() shouldBe false
        IOException("timeout").asksForBrowser() shouldBe false
        Exception().asksForBrowser() shouldBe false
    }

    @Test
    fun `a cause that goes round in circles comes to an end`() {
        val first = Exception("a")
        val second = Exception("b", first)
        first.initCause(second)

        first.asksForBrowser() shouldBe false
    }

    @Test
    fun `comics that wait for the same site are kept together`() {
        checks.add(shop, comic(1), listOf(1, 2))
        checks.add(shop, comic(3), listOf(2, 3))
        checks.add(shop(8, "Other shop"), comic(4), listOf(4))

        checks.get(7) shouldBe SiteCheck(7, "Corner shop", "https://shop7.example/comic", listOf(1, 2, 3))
        checks.get(8)?.comics shouldBe listOf(4L)
    }

    @Test
    fun `a site without a page can't be opened`() {
        checks.add(mockk<Source>(), comic(1), listOf(1)) shouldBe null
    }

    @Test
    fun `the front page will do if the comic has none`() {
        every { shop.getMangaUrl(any()) } throws UnsupportedOperationException()

        checks.add(shop, comic(1), listOf(1))?.url shouldBe "https://shop7.example"
    }

    @Test
    fun `once the site lets the app in, what's left is what still waits`() {
        checks.add(shop, comic(1), listOf(1, 2, 3))

        checks.letIn(7, listOf(1, 9)) shouldBe true
        checks.get(7)?.comics shouldBe listOf(2L, 3L)
        checks.news.value shouldBe null

        checks.letIn(7, listOf(2, 3)) shouldBe false
        checks.get(7) shouldBe null
        checks.letIn(7, listOf(2, 3)) shouldBe false
    }

    @Test
    fun `it's through when the site answers, even if the answer is no use`() = runTest {
        checks.add(shop, comic(1), listOf(1))

        coEvery { shop.getMangaUpdate(any(), any(), any(), any()) } throws
            Exception("Open in WebView to bypass site protection")
        checks.isThrough(7) shouldBe false

        coEvery { shop.getMangaUpdate(any(), any(), any(), any()) } throws HttpException(404)
        checks.isThrough(7) shouldBe true

        coEvery { shop.getMangaUpdate(any(), any(), any(), any()) } returns mockk<SMangaUpdate>()
        checks.isThrough(7) shouldBe true
    }
}
