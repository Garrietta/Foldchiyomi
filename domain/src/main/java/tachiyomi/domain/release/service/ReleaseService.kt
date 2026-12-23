package tachiyomi.domain.release.service

import tachiyomi.domain.release.model.Release

interface ReleaseService {

    /** The latest builds in [repository] that work on this phone, in any order. */
    suspend fun getBuilds(repository: String): List<Release>
}
