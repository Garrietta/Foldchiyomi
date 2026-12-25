package eu.kanade.tachiyomi.data.gemini

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.repository.MangaRepository
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the library in boxes: once as a whole, and after that by finding a place for whatever is added to it. Gemini
 * says what the comics are and [BoxPlan] what that means. A box is a category, so that everything else that knows about
 * categories goes on working, and comics that are moved by hand stay where they were put.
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

    /** Goes up when it's time to try again. */
    private val attempt = MutableStateFlow(0)

    /** How many times in a row Gemini couldn't be reached. */
    private var failures = 0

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
                    if (!isActive) return@flatMapLatest emptyFlow()
                    val ids = mangaRepository.getFavoriteIdsAsFlow()
                        .map { it.toSet() }
                        .distinctUntilChanged()
                        // Comics tend to be added a few at a time
                        .debounce(SETTLE_TIME)
                    combine(ids, attempt) { current, _ -> current }
                }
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
            preferences.isSortPending.get() -> run(Kind.WholeLibrary) { sortWholeLibrary() }
            placed.isEmpty() -> run(Kind.WholeLibrary, isAskedFor = true) { sortWholeLibrary() }
            else -> {
                if (preferences.sortedBy.get() < BoxPlan.VERSION) {
                    run(Kind.NewComics) {
                        tidyUp()
                        null
                    }
                }
                if (ids.any { it.toString() !in placed }) {
                    run(Kind.NewComics) {
                        placeNewComics()
                        null
                    }
                }
            }
        }
    }

    /** Starts over with the whole library, whatever state it's in. */
    fun sortAgain() {
        preferences.sortsLibrary.set(true)
        // One that wasn't finished goes on where it was. Otherwise the answers from last time weren't good enough
        if (!preferences.isSortPending.get()) preferences.facts.set("")
        preferences.isSortPending.set(true)
        scope.launch {
            run(Kind.WholeLibrary, isAskedFor = true) {
                if (preferences.isSortPending.get()) sortWholeLibrary() else null
            }
        }
    }

    /** Puts everything back where it was before the last sort, and leaves it at that. */
    fun undo() {
        preferences.sortsLibrary.set(false)
        preferences.isSortPending.set(false)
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

    /** @param isAskedFor whether somebody is waiting for it, and wants to know when it doesn't work out. */
    private suspend fun run(
        kind: Kind,
        isAskedFor: Boolean = false,
        block: suspend () -> News?,
    ) = mutex.withLock {
        isSorting.value = true
        try {
            // Finding a place for a new comic isn't worth interrupting anyone for
            block()?.let { news.value = it }
            failures = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            val isTemporary = e is IOException || (e as? GeminiException)?.isTemporary == true
            if (isTemporary) {
                if (kind == Kind.WholeLibrary) preferences.isSortPending.set(true)
                tryAgainLater()
            }
            if (!isTemporary || isAskedFor) {
                news.value = News.Failed(e, isAboutWholeLibrary = kind == Kind.WholeLibrary, goesOn = isTemporary)
            }
        } finally {
            isSorting.value = false
        }
    }

    private fun tryAgainLater() {
        val pause = PAUSES[failures.coerceAtMost(PAUSES.lastIndex)]
        failures++
        scope.launch {
            delay(pause)
            attempt.update { it + 1 }
        }
    }

    private suspend fun sortWholeLibrary(): News? {
        val library = getLibraryManga.await()
        if (library.isEmpty()) return null
        val boxes = BoxPlan.arrange(library, lookUp(library))

        val before = takeSnapshot(library)
        withNonCancellableContext {
            preferences.undo.set(json.encodeToString(before))
            apply(boxes, library, isWholeLibrary = true)
            preferences.placed.set(library.mapTo(mutableSetOf()) { it.id.toString() })
            preferences.isSortPending.set(false)
            preferences.sortedBy.set(BoxPlan.VERSION)
        }
        return News.Sorted(comics = library.size, boxes = boxes.size)
    }

    private suspend fun placeNewComics() {
        val library = getLibraryManga.await()
        val placed = preferences.placed.get()
        // One that has a category already was put there by the person who added it
        val (toPlace, spokenFor) = library
            .filter { it.id.toString() !in placed }
            .partition { comic -> comic.categories.all { it == Category.UNCATEGORIZED_ID } }
        val ids = library.mapTo(mutableSetOf()) { it.id.toString() }

        if (toPlace.isNotEmpty()) {
            val boxes = currentBoxes(library - toPlace.toSet())
            val facts = lookUp(library)
            val filled = toPlace.fold(boxes) { current, comic -> BoxPlan.add(comic.id, current, facts) }
            withNonCancellableContext { apply(filled, toPlace, isWholeLibrary = false) }
        }
        preferences.placed.set(placed.intersect(ids) + (toPlace + spokenFor).map { it.id.toString() })
    }

    /**
     * Has what the last version of the sorter got wrong put right, without starting over: it only takes what's known
     * already, and comics only move when they were left over before and have a box of their own now.
     */
    private suspend fun tidyUp() {
        val library = getLibraryManga.await()
        // Being in more than one is somebody's own idea
        val inOneBox = library.filter { it.categories.size == 1 }.map { it.id }.toSet()
        val before = currentBoxes(library)
        val after = BoxPlan.tidy(before, settle(library, knownFacts()).filterKeys(inOneBox::contains))
        val moved = library.filter { comic ->
            before.find { comic.id in it.comics }?.name != after.find { comic.id in it.comics }?.name
        }
        withNonCancellableContext {
            if (moved.isNotEmpty()) apply(after, moved, isWholeLibrary = false)
            preferences.sortedBy.set(BoxPlan.VERSION)
        }
    }

    /** The boxes as they are on the shelves. */
    private suspend fun currentBoxes(library: List<LibraryManga>): List<Box> {
        val places = libraryPreferences.arrangedOrder.get().withIndex().associate { (place, id) -> id to place }
        val inOrder = library.sortedBy { places[it.id] ?: Int.MAX_VALUE }
        return categoryRepository.getAll()
            .filterNot { it.isSystemCategory }
            .map { category -> Box(category.name, inOrder.filter { category.id in it.categories }.map { it.id }) }
    }

    /** What each of these comics is. Without the few that even Gemini has nothing to say about. */
    private suspend fun lookUp(library: List<LibraryManga>): Map<Long, ComicFacts> {
        val ids = library.mapTo(mutableSetOf()) { it.id }
        var facts = knownFacts().filterKeys(ids::contains)
        // Now and then one is skipped, so those are asked about again
        repeat(2) {
            library.filter { it.id !in facts }.chunked(MOST_AT_ONCE).forEach { batch ->
                val answer = api.ask(
                    instructions = ComicFactsQuestion.instructions,
                    question = ComicFactsQuestion.ask(batch, settle(library, facts).values),
                    schema = ComicFactsQuestion.schema,
                )
                facts = facts + ComicFactsQuestion.read(json, answer, batch)
                // Right away, so that whatever has been answered counts if the rest can't be asked now
                preferences.facts.set(json.encodeToString(facts))
            }
        }
        // Without this many it would be sorting by not knowing
        if (facts.size < library.size * 3 / 4) throw GeminiException(GeminiException.Reason.Unreadable)
        return settle(library, facts)
    }

    private fun knownFacts(): Map<Long, ComicFacts> {
        val saved = preferences.facts.get().ifEmpty { return emptyMap() }
        return try {
            json.decodeFromString(saved)
        } catch (_: SerializationException) {
            emptyMap()
        }
    }

    /** @param moving the comics to put in their box, the others being there already. */
    private suspend fun apply(boxes: List<Box>, moving: List<LibraryManga>, isWholeLibrary: Boolean) {
        val arranged = LibrarySort(LibrarySort.Type.Arranged, LibrarySort.Direction.Ascending)
        val known = categoryRepository.getAll().filterNot { it.isSystemCategory }
        val missing = boxes.filter { box -> known.none { it.name.equals(box.name, ignoreCase = true) } }
        if (missing.isNotEmpty()) {
            categoryRepository.insertAll(missing.map { NewCategory(name = it.name, flags = arranged.flag) })
        }

        val categories = categoryRepository.getAll().filterNot { it.isSystemCategory }
        val knownIds = known.map { it.id }.toSet()
        val made = preferences.madeCategories.get() +
            categories.filter { it.id !in knownIds }.map { it.id.toString() }
        preferences.madeCategories.set(made)

        val movingIds = moving.map { it.id }.toSet()
        val inBoxes = boxes.mapNotNull { box ->
            categories.find { it.name.equals(box.name, ignoreCase = true) }?.let { it to box.comics }
        }
        inBoxes.forEach { (category, comics) ->
            comics.filter { it in movingIds }.forEach { mangaRepository.setMangaCategories(it, listOf(category.id)) }
        }
        libraryPreferences.arrangedOrder.set(inBoxes.flatMap { (_, comics) -> comics }.distinct())

        if (isWholeLibrary) {
            // Boxes that have just been emptied are cleared away, and ones that were empty already are left alone
            val inUse = inBoxes.map { (category, _) -> category.id }
            val emptied = moving.flatMapTo(mutableSetOf()) { it.categories }
            val (toDelete, toKeep) = categories
                .filter { it.id !in inUse }
                .partition { it.id in emptied || it.id.toString() in made }
            toDelete.forEach { deleteCategory.await(it.id) }
            val others = toKeep.map { it.id }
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

        // A box that was cleared away comes back under a new id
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
        data class Sorted(val comics: Int, val boxes: Int) : News

        /** @param goesOn whether it's tried again without anyone having to do anything. */
        data class Failed(val error: Exception, val isAboutWholeLibrary: Boolean, val goesOn: Boolean) : News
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
        const val MOST_AT_ONCE = 40

        /** Between one attempt and the next, for as long as the app is around. It also tries when it's started. */
        val PAUSES = listOf(1.minutes, 3.minutes, 10.minutes, 30.minutes)
    }
}
