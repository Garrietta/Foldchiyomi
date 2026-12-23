package eu.kanade.tachiyomi.data.gemini

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.DeleteCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.NewCategory
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.model.plus
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.repository.MangaRepository
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

/**
 * Has Gemini arrange the library: once as a whole, and after that by finding a place for whatever is added to it. A
 * shelf is a category, so that everything else that knows about categories goes on working, and comics that are moved
 * by hand stay where they were put.
 */
@Inject
@SingleIn(AppScope::class)
class GeminiLibrarySorter(
    private val api: GeminiApi,
    private val preferences: GeminiPreferences,
    private val libraryPreferences: LibraryPreferences,
    private val getLibraryManga: GetLibraryManga,
    private val mangaRepository: MangaRepository,
    private val categoryRepository: CategoryRepository,
    private val deleteCategory: DeleteCategory,
    private val json: Json,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val hasStarted = AtomicBoolean(false)

    val isSorting: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** How the last sort went, until somebody has been told. */
    val news: StateFlow<News?>
        field = MutableStateFlow<News?>(null)

    val canUndo: Flow<Boolean> = preferences.undo.changes().map { it.isNotEmpty() }

    /** Keeps the library sorted from here on, for as long as there's a key and the setting is on. */
    fun start() {
        if (!hasStarted.compareAndSet(false, true)) return
        scope.launch {
            preferences.isActiveAsFlow()
                .distinctUntilChanged()
                .flatMapLatest { isActive ->
                    // Only the ids: this goes on for as long as the app runs, and following the library itself would
                    // have all of it read again for every page that is turned
                    if (isActive) mangaRepository.getFavoriteIdsAsFlow().map { it.toSet() } else emptyFlow()
                }
                .distinctUntilChanged()
                // Comics tend to be added a few at a time
                .debounce(SETTLE_TIME)
                .conflate()
                .collect(::catchUp)
        }
    }

    fun acknowledge(news: News) {
        this.news.compareAndSet(news, null)
    }

    private suspend fun catchUp(ids: Set<Long>) {
        val placed = preferences.placed.get()
        when {
            ids.size < FEWEST_TO_SORT -> {}
            placed.isEmpty() -> run(Kind.WholeLibrary) { sortWholeLibrary() }
            ids.any { it.toString() !in placed } -> run(Kind.NewComics) {
                placeNewComics()
                null
            }
        }
    }

    /** Starts over with the whole library, whatever state it's in. */
    fun sortAgain() {
        preferences.sortsLibrary.set(true)
        scope.launch { run(Kind.WholeLibrary) { sortWholeLibrary() } }
    }

    /** Puts everything back where it was before the last sort, and leaves it at that. */
    fun undo() {
        preferences.sortsLibrary.set(false)
        scope.launch {
            mutex.withLock {
                val before = try {
                    json.decodeFromString<Snapshot>(preferences.undo.get())
                } catch (_: SerializationException) {
                    return@withLock
                }
                restore(before)
                news.value = News.Undone
            }
        }
    }

    private suspend fun run(kind: Kind, block: suspend () -> News?) = mutex.withLock {
        isSorting.value = true
        try {
            // Finding a place for a new comic isn't worth interrupting anyone for
            block()?.let { news.value = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            news.value = News.Failed(e, isAboutWholeLibrary = kind == Kind.WholeLibrary)
        } finally {
            isSorting.value = false
        }
    }

    private suspend fun sortWholeLibrary(): News? {
        val library = getLibraryManga.await()
        if (library.isEmpty()) return null
        // A very long list would be cut off halfway through the answer, so the rest is placed on the finished shelves
        val (first, rest) = library
            .sortedByDescending { it.lastRead }
            .let { it.take(MOST_AT_ONCE) to it.drop(MOST_AT_ONCE) }

        val made = preferences.madeCategories.get()
        val ownShelves = categoryRepository.getAll()
            .filter { !it.isSystemCategory && it.id.toString() !in made }
            .map { it.name }

        val answer = api.ask(
            instructions = ShelfPlan.instructions,
            question = ShelfPlan.askForShelves(first, ownShelves),
            schema = ShelfPlan.shelvesSchema,
        )
        var shelves = ShelfPlan.readShelves(json, answer, first)
            ?: throw GeminiException(GeminiException.Reason.Unreadable)

        val byId = library.associateBy { it.id }
        val forgotten = first.filter { comic -> shelves.none { comic.id in it.comics } }
        (forgotten + rest).chunked(MOST_AT_ONCE).forEach { batch ->
            shelves = askForPlaces(batch, shelves, byId) ?: return@forEach
        }

        val before = takeSnapshot(library)
        withNonCancellableContext {
            preferences.undo.set(json.encodeToString(before))
            apply(shelves, library, isWholeLibrary = true)
            preferences.placed.set(library.mapTo(mutableSetOf()) { it.id.toString() })
        }
        return News.Sorted(comics = shelves.sumOf { it.comics.size }, shelves = shelves.size)
    }

    private suspend fun placeNewComics() {
        val library = getLibraryManga.await()
        val placed = preferences.placed.get()
        // One that has a category already was put there by the person who added it
        val (toPlace, spokenFor) = library
            .filter { it.id.toString() !in placed }
            .partition { comic -> comic.categories.all { it == Category.UNCATEGORIZED_ID } }
        val ids = library.mapTo(mutableSetOf()) { it.id.toString() }
        if (toPlace.isEmpty()) {
            preferences.placed.set(placed.intersect(ids) + spokenFor.map { it.id.toString() })
            return
        }

        val places = libraryPreferences.arrangedOrder.get().withIndex().associate { (place, id) -> id to place }
        val settled = library
            .filter { comic -> comic !in toPlace }
            .sortedBy { places[it.id] ?: Int.MAX_VALUE }
        val shelves = categoryRepository.getAll()
            .filterNot { it.isSystemCategory }
            .map { category -> Shelf(category.name, settled.filter { category.id in it.categories }.map { it.id }) }

        val byId = library.associateBy { it.id }
        toPlace.chunked(MOST_AT_ONCE).fold(shelves) { current, batch ->
            val next = askForPlaces(batch, current, byId)
                ?: throw GeminiException(GeminiException.Reason.Unreadable)
            withNonCancellableContext {
                apply(next, batch, isWholeLibrary = false)
                preferences.placed.set(
                    preferences.placed.get().intersect(ids) + (batch + spokenFor).map { it.id.toString() },
                )
            }
            next
        }
    }

    private suspend fun askForPlaces(
        comics: List<LibraryManga>,
        shelves: List<Shelf>,
        byId: Map<Long, LibraryManga>,
    ): List<Shelf>? {
        val standing = shelves.map { shelf -> shelf.name to shelf.comics.mapNotNull(byId::get) }
        val answer = api.ask(
            instructions = ShelfPlan.instructions,
            question = ShelfPlan.askForPlaces(comics, standing),
            schema = ShelfPlan.placesSchema,
        )
        return ShelfPlan.readPlaces(json, answer, comics, standing)
    }

    /** @param moving the comics to put on their shelf, the others being there already. */
    private suspend fun apply(shelves: List<Shelf>, moving: List<LibraryManga>, isWholeLibrary: Boolean) {
        val arranged = LibrarySort(LibrarySort.Type.Arranged, LibrarySort.Direction.Ascending)
        val known = categoryRepository.getAll().filterNot { it.isSystemCategory }
        val missing = shelves.filter { shelf -> known.none { it.name.equals(shelf.name, ignoreCase = true) } }
        if (missing.isNotEmpty()) {
            categoryRepository.insertAll(missing.map { NewCategory(name = it.name, flags = arranged.flag) })
        }

        val categories = categoryRepository.getAll().filterNot { it.isSystemCategory }
        val knownIds = known.map { it.id }.toSet()
        val made = preferences.madeCategories.get() +
            categories.filter { it.id !in knownIds }.map { it.id.toString() }
        preferences.madeCategories.set(made)

        val movingIds = moving.map { it.id }.toSet()
        val onShelves = shelves.mapNotNull { shelf ->
            categories.find { it.name.equals(shelf.name, ignoreCase = true) }?.let { it to shelf.comics }
        }
        onShelves.forEach { (category, comics) ->
            comics.filter { it in movingIds }.forEach { mangaRepository.setMangaCategories(it, listOf(category.id)) }
        }
        libraryPreferences.arrangedOrder.set(onShelves.flatMap { (_, comics) -> comics }.distinct())

        if (isWholeLibrary) {
            // Shelves from an earlier sort that nothing stands on any more
            val inUse = onShelves.map { (category, _) -> category.id }
            categories.filter { it.id !in inUse && it.id.toString() in made }.forEach { deleteCategory.await(it.id) }
            val others = categories.map { it.id }.filter { it !in inUse && it.toString() !in made }
            categoryRepository.updateAllOrders(inUse + others)

            libraryPreferences.sortingMode.set(arranged)
            categoryRepository.updateAllFlags(arranged.flag)
            libraryPreferences.lastUsedCategory.set(0)
        }
    }

    private suspend fun takeSnapshot(library: List<LibraryManga>): Snapshot {
        val categories = categoryRepository.getAll()
        return Snapshot(
            comics = library.associate { comic ->
                comic.id to comic.categories.filter { it != Category.UNCATEGORIZED_ID }
            },
            categories = categories.map { SavedCategory(it.id, it.name, it.flags) },
            sort = libraryPreferences.sortingMode.get().serialize(),
            order = libraryPreferences.arrangedOrder.get(),
            madeCategories = preferences.madeCategories.get(),
        )
    }

    private suspend fun restore(before: Snapshot) = withNonCancellableContext {
        val now = categoryRepository.getAll().filterNot { it.isSystemCategory }
        val saved = before.categories.filter { it.id != Category.UNCATEGORIZED_ID }

        // A shelf that was cleared away comes back under a new id
        val gone = saved.filter { category -> now.none { it.id == category.id } }
        if (gone.isNotEmpty()) categoryRepository.insertAll(gone.map { NewCategory(it.name, it.flags) })
        val nowIds = now.map { it.id }.toSet()
        val returned = categoryRepository.getAll().filter { !it.isSystemCategory && it.id !in nowIds }
        val newIds = saved.associate { category ->
            category.id to (returned.find { it.name == category.name && category in gone }?.id ?: category.id)
        }

        before.comics.forEach { (comic, categories) ->
            mangaRepository.setMangaCategories(comic, categories.mapNotNull(newIds::get))
        }
        val savedIds = saved.map { it.id }.toSet()
        val made = preferences.madeCategories.get()
        now.filter { it.id !in savedIds && it.id.toString() in made }.forEach { deleteCategory.await(it.id) }

        before.categories.forEach { categoryRepository.updateFlags(newIds[it.id] ?: it.id, it.flags) }
        categoryRepository.updateAllOrders(
            saved.mapNotNull { newIds[it.id] } +
                categoryRepository.getAll()
                    .filter { !it.isSystemCategory && it.id !in newIds.values }
                    .map { it.id },
        )
        libraryPreferences.sortingMode.set(LibrarySort.deserialize(before.sort))
        libraryPreferences.arrangedOrder.set(before.order)
        libraryPreferences.lastUsedCategory.set(0)
        preferences.madeCategories.set(
            before.madeCategories.mapNotNullTo(mutableSetOf()) { newIds[it.toLongOrNull()]?.toString() },
        )
        preferences.undo.set("")
    }

    private enum class Kind { WholeLibrary, NewComics }

    sealed interface News {
        data class Sorted(val comics: Int, val shelves: Int) : News
        data class Failed(val error: Exception, val isAboutWholeLibrary: Boolean) : News
        data object Undone : News
    }

    @Serializable
    private data class Snapshot(
        val comics: Map<Long, List<Long>>,
        val categories: List<SavedCategory>,
        val sort: String,
        val order: List<Long>,
        val madeCategories: Set<String>,
    )

    @Serializable
    private data class SavedCategory(val id: Long, val name: String, val flags: Long)

    private companion object {
        val SETTLE_TIME = 4.seconds
        const val FEWEST_TO_SORT = 4
        const val MOST_AT_ONCE = 500
    }
}
