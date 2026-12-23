package eu.kanade.tachiyomi.ui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Duration.Companion.seconds

/** What to pick up again: the last series read that still has something left to read. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ContinueReadingViewModel(
    private val getHistory: GetHistory,
    private val getNextChapters: GetNextChapters,
) : ViewModel() {

    val state: StateFlow<ContinueReading?> = getHistory.subscribe("")
        .map { it.take(HISTORY_LOOKBACK) }
        .distinctUntilChanged()
        .map { history -> history.firstNotNullOfOrNull { findNext(it) } }
        .catch { error ->
            logcat(LogPriority.ERROR, error)
            emit(null)
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    private suspend fun findNext(history: HistoryWithRelations): ContinueReading? {
        val chapter = getNextChapters.await(history.mangaId, history.chapterId, onlyUnread = false)
            .firstOrNull()
            ?: return null
        return ContinueReading(
            mangaId = history.mangaId,
            chapterId = chapter.id,
            title = history.title,
            chapterName = chapter.name,
            page = (chapter.lastPageRead + 1).toInt().takeIf { chapter.lastPageRead > 0 },
            cover = history.coverData,
        )
    }

    private companion object {
        const val HISTORY_LOOKBACK = 10
    }
}

@Immutable
data class ContinueReading(
    val mangaId: Long,
    val chapterId: Long,
    val title: String,
    val chapterName: String,
    /** Null when the chapter hasn't been started. */
    val page: Int?,
    val cover: MangaCover,
)
