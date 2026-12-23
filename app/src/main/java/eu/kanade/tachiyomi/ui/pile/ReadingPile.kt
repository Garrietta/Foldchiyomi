package eu.kanade.tachiyomi.ui.pile

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.presentation.scene.ComicName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.GetIssueToRead
import tachiyomi.domain.history.model.LastRead
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover

/**
 * The comics that are being read, last one on top: the pile next to the bed.
 *
 * It makes itself. Reading a comic puts it on top, and finishing the last issue there is takes it off, so that whatever
 * is in it can be read on from where it was left. Nothing about it is stored, apart from what was taken off by hand.
 */
@Inject
@SingleIn(AppScope::class)
class ReadingPile(
    private val historyRepository: HistoryRepository,
    private val getIssueToRead: GetIssueToRead,
    private val getManga: GetManga,
    preferenceStore: PreferenceStore,
) {
    private val takenOff = preferenceStore.getStringSet(Preference.appStateKey("pile_taken_off"), emptySet())

    /** Whether it has been explained that the pile can be slid through. */
    val hasBeenExplained = preferenceStore.getBoolean(Preference.appStateKey("pile_explained"), false)

    val comics: Flow<List<PileComic>> = combine(
        historyRepository.getReadingPile(CONSIDERED),
        takenOff.changes(),
    ) { lastReads, takenOff -> pileOf(lastReads, takenOff) }
        .distinctUntilChanged()
        .mapLatest { lastReads -> lastReads.mapNotNull { describe(it) } }
        .catch { error ->
            logcat(LogPriority.ERROR, error)
            emit(emptyList())
        }
        .flowOn(Dispatchers.IO)

    private suspend fun describe(lastRead: LastRead): PileComic? {
        val issue = getIssueToRead.await(lastRead.mangaId, lastRead.chapterId) ?: return null
        val manga = getManga.await(lastRead.mangaId) ?: return null
        return PileComic(
            mangaId = manga.id,
            name = ComicName.of(manga.title).name,
            cover = manga.asMangaCover(),
            issue = issue,
        )
    }

    /** Takes a comic off until it's read again. */
    suspend fun takeOff(mangaId: Long) {
        val lastRead = historyRepository.getReadingPile(CONSIDERED).first().find { it.mangaId == mangaId } ?: return
        takenOff.set(takenOff.get().without(mangaId) + "$mangaId:${lastRead.readAt}")
    }

    companion object {
        const val MOST = 8

        // A few more than fit, for when some have been taken off
        private const val CONSIDERED = 24

        /** What is left once the comics are gone that haven't been read since they were taken off. */
        internal fun pileOf(lastReads: List<LastRead>, takenOff: Set<String>): List<LastRead> {
            val takenOffAt = takenOff.associate { entry ->
                entry.substringBefore(':').toLongOrNull() to (entry.substringAfter(':').toLongOrNull() ?: 0L)
            }
            return lastReads
                .distinctBy { it.mangaId }
                .filter { it.readAt > (takenOffAt[it.mangaId] ?: Long.MIN_VALUE) }
                .take(MOST)
        }

        private fun Set<String>.without(mangaId: Long): Set<String> {
            return filterTo(mutableSetOf()) { it.substringBefore(':') != mangaId.toString() }
        }
    }
}

@Immutable
data class PileComic(
    val mangaId: Long,
    val name: String,
    val cover: MangaCover,
    /** The issue that it's open at, or that comes next. */
    val issue: Chapter,
) {
    /** The page it was left at, counted from one. Null when the issue hasn't been started. */
    val page: Int? = issue.lastPageRead.takeIf { it > 0 }?.let { it.toInt() + 1 }
}
