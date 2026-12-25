package eu.kanade.tachiyomi.source

import android.net.Uri
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Never merged: made-up stores for the screenshots. */
@Serializable
data class TestComic(
    val t: String, val by: String, val blurb: String, val tags: String, val status: Int, val cover: String, val n: Int,
)

@Serializable
data class TestStore(
    val id: Long,
    val name: String,
    val comics: List<TestComic>,
    /** Where the pretend site is that wants to see a browser first. */
    val site: String? = null,
    val atOnce: Int = 1,
)

/** Like an extension for a site with a check of its own: it can only say so. */
class GuardedTestSource(private val store: TestStore) : HttpSource() {
    private val plain = TestSource(store)
    override val id = store.id
    override val name = store.name
    override val lang = "en"
    override val supportsLatest = true
    override val baseUrl = store.site!!
    override fun getMangaUrl(manga: SManga) = baseUrl + "/comic/" + Uri.encode(manga.url.drop(1))
    override suspend fun getPopularManga(page: Int) = plain.getPopularManga(page)
    override suspend fun getLatestUpdates(page: Int) = plain.getLatestUpdates(page)
    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
        plain.getSearchManga(page, query, filters)
    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate = coroutineScope {
        List(store.atOnce) {
            async {
                client.newCall(GET(getMangaUrl(manga), headers)).awaitSuccess().use { response ->
                    if ("Are you a person" in response.body.string()) {
                        throw Exception("Open in WebView to bypass site protection")
                    }
                }
            }
        }.awaitAll()
        plain.getMangaUpdate(manga, chapters, fetchDetails, fetchChapters)
    }
    override suspend fun getPageList(chapter: SChapter): List<Page> =
        List(4) { Page(it, imageUrl = "$baseUrl/page/${it + 1}.jpg") }
}

class TestSource(private val store: TestStore) : Source {
    override val id = store.id
    override val name = store.name
    override val lang = "en"
    override val supportsLatest = true
    override fun toString() = "$name (EN)"
    private fun List<TestComic>.page(page: Int) = MangasPage(
        drop((page - 1) * 20).take(20).map { it.toSManga() },
        size > page * 20,
    )
    private fun TestComic.toSManga() = SManga.create().also {
        it.url = "/$t"
        it.title = t
        it.author = by
        it.artist = by
        it.description = blurb
        it.genre = tags
        it.status = status
        it.thumbnail_url = cover
        it.initialized = true
    }
    override suspend fun getPopularManga(page: Int) = store.comics.page(page)
    override suspend fun getLatestUpdates(page: Int) = store.comics.reversed().page(page)
    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
        store.comics.filter { query.lowercase() in it.t.lowercase() }.page(page)
    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        delay(300)
        val comic = store.comics.first { "/${it.t}" == manga.url }
        return SMangaUpdate(
            comic.toSManga(),
            (comic.n downTo 1).map { number ->
                SChapter.create().also {
                    it.url = "/${comic.t}/$number"
                    it.name = "#$number"
                    it.chapter_number = number.toFloat()
                    it.date_upload = System.currentTimeMillis() - (comic.n - number) * 30L * 86400000L
                }
            },
        )
    }
    override suspend fun getPageList(chapter: SChapter): List<Page> = emptyList()
}

object TestSources {
    fun load(): List<Source> {
        val file = File("/data/data/app.foldchiyomi.foss/files/test_sources.json")
        if (!file.canRead()) return emptyList()
        return Json.decodeFromString<List<TestStore>>(file.readText())
            .map { if (it.site != null) GuardedTestSource(it) else TestSource(it) }
    }
}
