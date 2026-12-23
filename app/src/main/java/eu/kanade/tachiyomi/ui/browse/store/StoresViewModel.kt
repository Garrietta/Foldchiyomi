package eu.kanade.tachiyomi.ui.browse.store

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.source.interactor.GetEnabledSources
import eu.kanade.domain.source.interactor.ToggleSource
import eu.kanade.domain.source.interactor.ToggleSourcePin
import eu.kanade.presentation.browse.components.StoreLook
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class StoresViewModel(
    getEnabledSources: GetEnabledSources,
    getLibraryManga: GetLibraryManga,
    extensionManager: ExtensionManager,
    private val mangaRepository: MangaRepository,
    private val sourceManager: SourceManager,
    private val toggleSource: ToggleSource,
    private val toggleSourcePin: ToggleSourcePin,
) : ViewModel() {

    val selectedId: StateFlow<Long?>
        field = MutableStateFlow<Long?>(null)

    /** Null until the sources are known. */
    val stores: StateFlow<List<Store>?> = combine(
        getEnabledSources.subscribe(),
        getLibraryManga.subscribe()
            .map { library -> library.groupingBy { it.manga.source }.eachCount() }
            .distinctUntilChanged(),
        extensionManager.loadedExtensionsFlow.map { extensions ->
            extensions.filter { it.hasUpdate }.flatMapTo(mutableSetOf()) { ext -> ext.sources.map { it.id } }
        },
    ) { sources, countsOnShelf, sourcesToUpdate ->
        val inOrder = sources
            .filterNot { it.isUsedLast }
            .sortedWith(compareBy({ it.isLocal() }, { Pin.Actual !in it.pin }))
        val looks = StoreLook.assign(inOrder.map { source -> source.id.takeIf { !source.isLocal() } })
        inOrder.mapIndexed { index, source ->
            val implementation = sourceManager.get(source.id)
            Store(
                source = source,
                look = looks[index],
                window = mangaRepository.getNewestCovers(source.id, looks[index].windowSize),
                countOnShelf = countsOnShelf[source.id] ?: 0,
                hasUpdate = source.id in sourcesToUpdate,
                hasSettings = implementation is ConfigurableSource,
                webUrl = (implementation as? HttpSource)?.getHomeUrl(),
            )
        }
    }
        .catch { logcat(LogPriority.ERROR, it) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    fun select(id: Long) {
        selectedId.value = id
    }

    fun togglePin(source: Source) {
        toggleSourcePin.await(source)
    }

    fun close(source: Source) {
        toggleSource.await(source)
    }
}

@Immutable
data class Store(
    val source: Source,
    val look: StoreLook,
    val window: List<MangaCover>,
    val countOnShelf: Int,
    val hasUpdate: Boolean,
    val hasSettings: Boolean,
    val webUrl: String?,
) {
    val isPinned = Pin.Pinned in source.pin
    val isLocal = source.isLocal()
}
