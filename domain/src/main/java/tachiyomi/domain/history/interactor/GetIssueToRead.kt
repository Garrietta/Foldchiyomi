package tachiyomi.domain.history.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.chapter.model.Chapter

/** Which issue of a comic to go on with. */
@Inject
class GetIssueToRead(
    private val getHistory: GetHistory,
    private val getNextChapters: GetNextChapters,
) {

    /** Null when everything has been read. */
    suspend fun await(mangaId: Long): Chapter? {
        val lastRead = getHistory.await(mangaId).maxByOrNull { it.readAt?.time ?: 0L }
        return await(mangaId, lastRead?.chapterId)
    }

    suspend fun await(mangaId: Long, lastReadId: Long?): Chapter? {
        val issues = getNextChapters.await(mangaId, onlyUnread = false)
        return issues.firstUnreadFrom(issues.indexOfFirst { it.id == lastReadId })
    }
}

/**
 * The issue at [start] itself if it isn't finished, and otherwise the first one after it that isn't. Issues that were
 * skipped over come last, since they were probably skipped for a reason.
 */
internal fun List<Chapter>.firstUnreadFrom(start: Int): Chapter? {
    val from = start.coerceAtLeast(0)
    return (from until size).firstOrNull { !this[it].read }?.let(::get)
        ?: firstOrNull { !it.read }
}
