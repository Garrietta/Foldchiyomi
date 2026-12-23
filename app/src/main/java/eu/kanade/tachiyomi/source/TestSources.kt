package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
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
data class TestStore(val id: Long, val name: String, val comics: List<TestComic>)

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
        return Json.decodeFromString<List<TestStore>>(file.readText()).map(::TestSource)
    }
}
