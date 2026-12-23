package tachiyomi.domain.release.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

@Inject
class GetApplicationRelease(
    private val service: ReleaseService,
) {
    /** The newest build after [installedBuild], with what changed in every one since then. Null if there isn't any. */
    suspend fun await(repository: String, installedBuild: Int): Release? {
        val newer = service.getBuilds(repository)
            .filter { it.build > installedBuild }
            .sortedByDescending { it.build }
        val newest = newer.firstOrNull() ?: return null
        return newest.copy(info = newer.map { it.info.trim() }.filter { it.isNotEmpty() }.joinToString("\n"))
    }
}
