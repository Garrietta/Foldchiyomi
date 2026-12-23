package eu.kanade.tachiyomi.data.updater

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.updaterEnabled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Looks on GitHub for a newer build of the app. */
@Inject
@SingleIn(AppScope::class)
class AppUpdateChecker(
    private val getApplicationRelease: GetApplicationRelease,
    preferenceStore: PreferenceStore,
) {
    private val shownBuild = preferenceStore.getInt(Preference.appStateKey("update_shown_build"), 0)
    private var lastChecked = Instant.DISTANT_PAST

    /** The build there is to update to, for as long as it's known. */
    val available: StateFlow<Release?>
        field = MutableStateFlow<Release?>(null)

    /** Returns the newest build, or null if this is it. */
    suspend fun checkNow(): Release? = withIOContext {
        val release = getApplicationRelease.await(GITHUB_REPO, installedBuild)
        lastChecked = Clock.System.now()
        available.value = release
        release
    }

    /** Looks now and then, however often it's called. */
    suspend fun checkIfDue() {
        if (updaterEnabled && Clock.System.now() - lastChecked >= CHECK_EVERY) checkNow()
    }

    /** Whether [release] hasn't been offered yet. Says so once for every build: after that it waits under More. */
    fun isFirstTimeFor(release: Release): Boolean {
        if (release.build <= shownBuild.get()) return false
        shownBuild.set(release.build)
        return true
    }
}

const val GITHUB_REPO: String = "Garrietta/Foldchiyomi"

const val RELEASES_URL = "https://github.com/$GITHUB_REPO/releases"

/** Which build this is. They're numbered by the commits that went into them. */
val installedBuild: Int = BuildConfig.COMMIT_COUNT.toIntOrNull() ?: 0

private val CHECK_EVERY = 3.hours
