package eu.kanade.tachiyomi.data.gemini

import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga

internal fun comic(id: Long, title: String, read: Long = 0) = LibraryManga(
    manga = Manga.create().copy(id = id, title = title),
    categories = emptyList(),
    totalChapters = 5,
    readCount = read,
    bookmarkCount = 0,
    latestUpload = 0,
    chapterFetchedAt = 0,
    lastRead = 0,
)
