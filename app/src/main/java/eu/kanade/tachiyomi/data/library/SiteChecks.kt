package eu.kanade.tachiyomi.data.library

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.interceptor.CloudflareBypassException
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager

/**
 * A source that wants to see a browser, and maybe the person in front of it, before it lets the app in.
 *
 * @param url the page to open for it.
 * @param comics what's waiting to be updated until then.
 */
@Serializable
data class SiteCheck(
    val sourceId: Long,
    val sourceName: String,
    val url: String,
    val comics: List<Long>,
)

/**
 * Keeps track of which sources have to be visited. The check itself is between the site and whoever opens its page:
 * all that happens here is not to bother a site that has said no, and to go on where it stopped once it says yes.
 */
@Inject
@SingleIn(AppScope::class)
class SiteChecks(
    preferenceStore: PreferenceStore,
    private val json: Json,
    private val sourceManager: SourceManager,
    private val getManga: GetManga,
) {
    private val saved = preferenceStore.getString(Preference.appStateKey("site_checks"), "")

    /** One that hasn't been mentioned yet. */
    val news: StateFlow<SiteCheck?>
        field = MutableStateFlow<SiteCheck?>(waiting().firstOrNull())

    /** The ids of sources that somebody has just gone through the check of. */
    val passed: SharedFlow<Long>
        field = MutableSharedFlow<Long>(extraBufferCapacity = 1)

    fun announce(check: SiteCheck) {
        passed.tryEmit(check.sourceId)
    }

    fun acknowledge(check: SiteCheck) {
        news.compareAndSet(check, null)
    }

    fun get(sourceId: Long): SiteCheck? = waiting().find { it.sourceId == sourceId }

    /** @return null if there's no page that could be opened. */
    @Synchronized
    fun add(source: Source, manga: Manga, comics: List<Long>): SiteCheck? {
        if (source !is HttpSource) return null
        val url = try {
            source.getMangaUrl(manga.toSManga())
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            source.getHomeUrl()
        }
        val check = SiteCheck(
            sourceId = source.id,
            sourceName = source.name,
            url = url,
            comics = (get(source.id)?.comics.orEmpty() + comics).distinct(),
        )
        save(waiting().filter { it.sourceId != source.id } + check)
        news.value = check
        return check
    }

    /**
     * Takes [updated] off the list of a source that has let the app in.
     *
     * @return whether there are others that can be updated as well now.
     */
    @Synchronized
    fun letIn(sourceId: Long, updated: Collection<Long>): Boolean {
        val check = get(sourceId) ?: return false
        val left = check.comics - updated.toSet()
        val others = waiting().filter { it.sourceId != sourceId }
        save(if (left.isEmpty()) others else others + check.copy(comics = left))
        news.compareAndSet(check, null)
        return left.isNotEmpty()
    }

    /** Asks for one of the comics to find out. */
    suspend fun isThrough(sourceId: Long): Boolean {
        val source = sourceManager.get(sourceId) ?: return true
        val manga = get(sourceId)?.comics?.firstNotNullOfOrNull { getManga.await(it) } ?: return true
        return try {
            withIOContext {
                source.getMangaUpdate(
                    manga = manga.toSManga(),
                    chapters = emptyList(),
                    fetchDetails = false,
                    fetchChapters = true,
                )
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Anything else that's wrong has nothing to do with being let in
            !e.asksForBrowser()
        }
    }

    private fun waiting(): List<SiteCheck> {
        val text = saved.get().ifEmpty { return emptyList() }
        return try {
            json.decodeFromString(text)
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    private fun save(checks: List<SiteCheck>) = saved.set(if (checks.isEmpty()) "" else json.encodeToString(checks))
}

/**
 * Whether this is a site that wants to be opened in a browser first. Extensions have checks of their own to deal with,
 * and all they can do is to say so in words.
 */
internal fun Throwable.asksForBrowser(): Boolean {
    return generateSequence(this) { it.cause }
        // One could be its own cause in a roundabout way
        .take(8)
        .any { e ->
            when (e) {
                is CloudflareBypassException -> true
                is HttpException -> e.code == 403
                else -> e.message?.contains("WebView", ignoreCase = true) == true
            }
        }
}
