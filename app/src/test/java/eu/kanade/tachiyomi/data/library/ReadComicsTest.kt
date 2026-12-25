package eu.kanade.tachiyomi.data.library

import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.track.interactor.AddTracks
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import java.util.Date
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

class ReadComicsTest {

    private val preferences = LibraryPreferences(InMemoryPreferenceStore())
    private val setMangaCategories = mockk<SetMangaCategories>(relaxed = true)
    private val updateManga = mockk<UpdateManga> { coEvery { awaitUpdateFavorite(any(), any()) } returns true }
    private val getCategories = mockk<GetCategories> {
        coEvery { await() } returns listOf(
            Category(id = 0, name = "", order = 0, flags = 0),
            Category(id = 5, name = "Hulk", order = 1, flags = 0),
        )
    }
    private val readComics = ReadComics(
        libraryPreferences = preferences,
        historyRepository = mockk(),
        getManga = mockk(),
        getCategories = getCategories,
        setMangaCategories = setMangaCategories,
        updateManga = updateManga,
        addTracks = mockk<AddTracks>(relaxed = true),
        sourceManager = mockk(relaxed = true),
    )

    private val comic = Manga.create().copy(id = 7, title = "The Infernal Hulk vs. Avengers")

    @Test
    fun `a comic that's read is in the library, without a category for Gemini to decide`() = runTest {
        readComics.keep(comic) shouldBe true
        coVerify(exactly = 1) { updateManga.awaitUpdateFavorite(7, true) }
        coVerify(exactly = 1) { setMangaCategories.await(7, emptyList()) }
    }

    @Test
    fun `one that's there already is left alone`() = runTest {
        readComics.keep(comic.copy(favoriteAt = 1)) shouldBe false
        coVerify(exactly = 0) { updateManga.awaitUpdateFavorite(any(), any()) }
        coVerify(exactly = 0) { setMangaCategories.await(any(), any()) }
    }

    @Test
    fun `only what was read lately and isn't there is added afterwards`() {
        val now = Clock.System.now()
        fun read(id: Long, ago: Duration, isInLibrary: Boolean = false) = HistoryWithRelations(
            id = id,
            chapterId = id,
            mangaId = id,
            title = "",
            chapterNumber = 1.0,
            readAt = Date((now - ago).toEpochMilliseconds()),
            readDuration = 0,
            coverData = MangaCover(id, 1, isInLibrary, null, 0),
        )

        val history = listOf(
            read(1, 1.days),
            read(2, 2.days, isInLibrary = true),
            read(3, 29.days),
            read(4, 90.days),
            read(1, 3.days),
        )
        recentlyReadOutsideLibrary(history, now) shouldBe listOf(1L, 3L)
    }
}
