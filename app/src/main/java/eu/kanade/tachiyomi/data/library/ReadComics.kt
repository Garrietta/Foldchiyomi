package eu.kanade.tachiyomi.data.library

import dev.zacsweers.metro.Inject
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.track.interactor.AddTracks
import kotlinx.coroutines.flow.first
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Puts comics in the library because they're being read, so that they can be found again. */
@Inject
class ReadComics(
    private val libraryPreferences: LibraryPreferences,
    private val historyRepository: HistoryRepository,
    private val getManga: GetManga,
    private val getCategories: GetCategories,
    private val setMangaCategories: SetMangaCategories,
    private val updateManga: UpdateManga,
    private val addTracks: AddTracks,
    private val sourceManager: SourceManager,
) {

    /** @return whether it's in the library now and wasn't before. */
    suspend fun keep(manga: Manga): Boolean {
        if (manga.favorite || !libraryPreferences.addReadComics.get()) return false
        // Nobody is asked for a category in the middle of a comic. Without one it's for Gemini to find a place
        val defaultCategory = libraryPreferences.defaultCategory.get().toLong()
        val category = getCategories.await().find { it.id == defaultCategory && !it.isSystemCategory }
        setMangaCategories.await(manga.id, listOfNotNull(category?.id))
        if (!updateManga.awaitUpdateFavorite(manga.id, true)) return false
        addTracks.bindEnhancedTrackers(manga, sourceManager.getOrStub(manga.source))
        return true
    }

    /** Does the same once for what was read shortly before the app started doing it. */
    suspend fun catchUp() {
        if (libraryPreferences.hasAddedReadComics.get()) return
        recentlyReadOutsideLibrary(historyRepository.getHistory("").first(), Clock.System.now())
            .mapNotNull { getManga.await(it) }
            .forEach { keep(it) }
        libraryPreferences.hasAddedReadComics.set(true)
    }
}

/** Going back further than a month would bring back comics that were taken out of the library on purpose. */
internal fun recentlyReadOutsideLibrary(history: List<HistoryWithRelations>, now: Instant): List<Long> {
    val since = (now - 30.days).toEpochMilliseconds()
    return history
        .filter { !it.coverData.isMangaFavorite && (it.readAt?.time ?: 0) >= since }
        .map { it.mangaId }
        .distinct()
}
