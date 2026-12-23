package tachiyomi.domain.history.model

/** The issue a comic was left at. */
data class LastRead(
    val mangaId: Long,
    val chapterId: Long,
    val readAt: Long,
)
