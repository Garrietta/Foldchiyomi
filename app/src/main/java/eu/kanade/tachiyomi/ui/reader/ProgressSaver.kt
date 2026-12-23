package eu.kanade.tachiyomi.ui.reader

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** How far an issue has been read. */
data class ReadingProgress(
    val chapterId: Long,
    val page: Int,
    val isRead: Boolean,
)

/**
 * Writes down the page that was reached, in the order that pages were reached.
 *
 * The first page is saved right away. When pages keep turning, only the last of them is saved every [interval]: each
 * write makes everything that shows progress look again, and an earlier page must never be saved after a later one.
 */
class ProgressSaver(
    private val scope: CoroutineScope,
    private val interval: Duration = 600.milliseconds,
    private val save: suspend (ReadingProgress) -> Unit,
) {
    private val pending = LinkedHashMap<Long, ReadingProgress>()
    private val writing = Mutex()
    private var job: Job? = null

    fun record(progress: ReadingProgress) = synchronized(pending) {
        // Taken out first, so that it moves to the end of the line
        pending.remove(progress.chapterId)
        pending[progress.chapterId] = progress
        if (job?.isActive != true) job = scope.launch { saveUntilQuiet() }
    }

    private suspend fun saveUntilQuiet() {
        while (true) {
            flush()
            delay(interval)
            synchronized(pending) {
                if (pending.isEmpty()) {
                    job = null
                    return
                }
            }
        }
    }

    /** Saves whatever hasn't been yet, for when there may not be a later. */
    suspend fun flush() = withContext(NonCancellable) {
        writing.withLock {
            while (true) save(takeNext() ?: break)
        }
    }

    private fun takeNext(): ReadingProgress? = synchronized(pending) {
        val first = pending.keys.firstOrNull() ?: return null
        pending.remove(first)
    }
}
