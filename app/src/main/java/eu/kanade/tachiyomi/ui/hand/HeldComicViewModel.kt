package eu.kanade.tachiyomi.ui.hand

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.chapter.interactor.SetReadStatus
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.scene.ComicName
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.pile.ReadingPile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import logcat.LogPriority
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.history.interactor.GetIssueToRead
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import kotlin.time.Duration.Companion.seconds

/** The comic that has been taken off a shelf to look at, before deciding whether to open it. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class HeldComicViewModel(
    private val getMangaWithChapters: GetMangaWithChapters,
    private val getIssueToRead: GetIssueToRead,
    private val getNextChapters: GetNextChapters,
    private val readingPile: ReadingPile,
    uiPreferences: UiPreferences,
    private val setReadStatus: SetReadStatus,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
    private val sourceManager: SourceManager,
    private val downloadManager: DownloadManager,
    trackerManager: TrackerManager,
) : ViewModel() {

    /** The comic that was asked for, as opposed to one put there so that the page isn't empty. */
    val pickedId: StateFlow<Long?>
        field = MutableStateFlow<Long?>(null)

    /** The issue of it that was asked for. Null for the comic as a whole. */
    private val pickedIssueId = MutableStateFlow<Long?>(null)

    private val suggestion = MutableStateFlow(Suggestion(null, null))
    private val fetchingId = MutableStateFlow<Long?>(null)

    val held: StateFlow<HeldComic?> = combine(pickedId, pickedIssueId, suggestion) { picked, issue, suggestion ->
        if (picked != null) Suggestion(picked, issue) else suggestion
    }
        .distinctUntilChanged()
        .flatMapLatest { (id, issueId) -> if (id == null) flowOf(null) else subscribe(id, issueId) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    val canTrack: StateFlow<Boolean> = trackerManager.loggedInTrackersFlow()
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), false)

    /** Whether there's a pile to be seen, and so to take anything off. */
    val showsPile: StateFlow<Boolean> = uiPreferences.showPileInDock.stateIn(viewModelScope)

    /** Which comics are being read. */
    val onPile: StateFlow<Set<Long>> = readingPile.comics
        .map { comics -> comics.mapTo(mutableSetOf()) { it.mangaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), emptySet())

    private fun subscribe(id: Long, issueId: Long?): Flow<HeldComic?> {
        return flow<HeldComic?> {
            getMangaWithChapters.subscribe(id, applyScanlatorFilter = true)
                .combine(fetchingId) { (manga, chapters), fetchingId ->
                    describe(manga, chapters, issueId, isFetching = fetchingId == id)
                }
                .collect { emit(it) }
        }
            .catch { error ->
                // It was deleted while being held
                logcat(LogPriority.WARN, error)
                emit(null)
            }
    }

    private suspend fun describe(
        manga: Manga,
        chapters: List<Chapter>,
        issueId: Long?,
        isFetching: Boolean,
    ): HeldComic {
        val inOrder = chapters.sortedWith(getChapterSort(manga, sortDescending = false))
        val next = getIssueToRead.await(manga.id)
        val picked = inOrder.find { it.id == issueId }
        val name = ComicName.of(manga.title)
        return HeldComic(
            manga = manga,
            name = name,
            total = chapters.size,
            unread = chapters.count { !it.read },
            hasProgress = chapters.any { it.read || it.lastPageRead > 0 },
            next = picked ?: next ?: inOrder.firstOrNull(),
            behindAt = next.takeIf { picked != null && it != null && it.id != picked.id },
            isAllRead = chapters.isNotEmpty() && chapters.all { it.read },
            isRunning = name.isRunning || manga.status.toInt() == SManga.ONGOING,
            isLocal = manga.isLocal(),
            isFetching = isFetching,
        )
    }

    fun pick(mangaId: Long, issueId: Long? = null) {
        pickedIssueId.value = issueId
        pickedId.value = mangaId
    }

    fun putBack() {
        pickedId.value = null
    }

    /** Holds [mangaId] for as long as nothing else has been picked. */
    fun suggest(mangaId: Long?, issueId: Long? = null) {
        suggestion.value = Suggestion(mangaId, issueId)
    }

    fun takeOffPile(manga: Manga) {
        viewModelScope.launchNonCancellable { readingPile.takeOff(manga.id) }
    }

    /** Asks the source about a comic that has only been seen on its shelf so far. */
    fun fetchIfNew(manga: Manga) {
        viewModelScope.launchIO {
            val needsChapters = getMangaWithChapters.awaitChapters(manga.id).isEmpty()
            if (manga.initialized && !needsChapters) return@launchIO
            fetchingId.value = manga.id
            try {
                updateMangaFromRemote(manga, fetchDetails = !manga.initialized, fetchChapters = needsChapters)
                    .onFailure { logcat(LogPriority.WARN, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
            } finally {
                fetchingId.compareAndSet(manga.id, null)
            }
        }
    }

    fun markAll(manga: Manga, read: Boolean) {
        viewModelScope.launchNonCancellable { setReadStatus.await(manga = manga, read = read) }
    }

    /** Downloads the next [amount] unread issues, or every one of them. */
    fun download(manga: Manga, amount: Int?) {
        viewModelScope.launchNonCancellable {
            val wanted = getNextChapters.await(manga.id).filterNot { chapter ->
                downloadManager.getQueuedDownloadOrNull(chapter.id) != null ||
                    downloadManager.isChapterDownloaded(
                        chapter.name,
                        chapter.scanlator,
                        chapter.url,
                        manga.title,
                        manga.source,
                    )
            }
            downloadManager.downloadChapters(manga, if (amount == null) wanted else wanted.take(amount))
        }
    }

    suspend fun getWebUrl(manga: Manga): String? {
        val source = sourceManager.get(manga.source) as? HttpSource ?: return null
        return try {
            source.getMangaUrl(manga.toSManga())
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            null
        }
    }
}

private data class Suggestion(val mangaId: Long?, val issueId: Long?)

@Immutable
data class HeldComic(
    val manga: Manga,
    val name: ComicName,
    val total: Int,
    val unread: Int,
    val hasProgress: Boolean,
    /** What "Read" opens. Null until there's anything to read. */
    val next: Chapter?,
    /** Where reading had got to, when [next] was asked for and isn't what comes next. */
    val behindAt: Chapter?,
    val isAllRead: Boolean,
    val isRunning: Boolean,
    val isLocal: Boolean,
    /** Its issues are being asked for right now. */
    val isFetching: Boolean,
)
