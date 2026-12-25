package eu.kanade.tachiyomi.data.gemini

import tachiyomi.domain.library.model.LibraryManga

/** A box and the comics in it, from front to back. */
data class Box(val name: String, val comics: List<Long>)

/**
 * Divides comics over boxes by what they are.
 *
 * A family gets a box. In a big one, a character with enough comics gets one as well. What there's too little of for a
 * box goes with the rest of its publisher, and only what's left after that goes in one for everything else.
 */
internal object BoxPlan {

    const val EVERYTHING_ELSE = "Everything else"

    /** Goes up when comics that are left over could have a box by the rules of today. */
    const val VERSION = 1

    /** More of them than this is no longer something to look through. The ones by publisher come on top. */
    private const val MOST_THEMED = 17
    private const val BIG_FAMILY = 3

    fun arrange(library: List<LibraryManga>, facts: Map<Long, ComicFacts>): List<Box> {
        val smallest = when {
            library.size < 12 -> 2
            library.size < 60 -> 3
            library.size < 250 -> 4
            else -> 5
        }
        val comics = library.mapNotNull { comic -> facts[comic.id]?.let { Known(comic, it) } }
        val leftOver = library.filter { it.id !in facts }.toMutableList()

        val families = comics.groupBy { it.facts.family.asKey() }.values.sortedByDescending { it.size }
        val large = families.filter { it.size >= smallest }.take(MOST_THEMED)
        var room = MOST_THEMED - large.size
        val divided = large.flatMap { family ->
            divideFamily(family, smallest, mostApart = room).also { room -= it.size - 1 }
        }

        // Too few for a box, but there may be one with their name on it already
        val names = divided.associate { (name, _) -> name.asKey() to name }
        fun boxFor(comic: Known) = names[comic.facts.lead.asKey()] ?: names[comic.facts.family.asKey()]
        val (joining, loose) = families.drop(large.size).flatten().partition { boxFor(it) != null }
        val themed = (divided + joining.map { boxFor(it)!! to listOf(it) })
            // A family can have the name of a character in another one
            .groupBy { (name, _) -> name.asKey() }
            .values
            .map { same -> same.first().first to same.flatMap { (_, box) -> box } }

        val general = mutableListOf<Pair<String, List<Known>>>()
        loose.groupBy { it.facts.publisher.asKey() }.forEach { (publisher, ofPublisher) ->
            if (publisher.isEmpty() || ofPublisher.size < smallest) {
                leftOver += ofPublisher.map { it.comic }
            } else {
                val name = nameOf(ofPublisher) { it.publisher }
                val hasOthers = themed.any { (_, box) -> box.any { it.facts.publisher.asKey() == publisher } }
                general += (if (hasOthers) moreOf(name) else name) to ofPublisher
            }
        }

        // What this person reads most comes first
        val byReading = compareByDescending<Pair<String, List<Known>>> { (_, box) -> box.sumOf { it.comic.readCount } }
            .thenByDescending { (_, box) -> box.size }
        val boxes = (themed.sortedWith(byReading) + general.sortedWith(byReading))
            .groupBy { (name, _) -> name.asKey() }
            .values
            .map { same -> Box(same.first().first, inOrder(same.flatMap { (_, box) -> box })) }
        if (leftOver.isEmpty()) return boxes
        val rest = leftOver.sortedBy { it.manga.title.lowercase() }.map { it.id }
        return boxes + Box(EVERYTHING_ELSE, rest)
    }

    /** @param mostApart how many characters can get a box of their own. */
    private fun divideFamily(family: List<Known>, smallest: Int, mostApart: Int): List<Pair<String, List<Known>>> {
        val familyName = nameOf(family) { it.family }
        val leads = family.groupBy { it.facts.lead.asKey() }
        if (leads.size == 1) return listOf(nameOf(family) { it.lead } to family)

        val apart = if (family.size < smallest * BIG_FAMILY) {
            mutableListOf<List<Known>>()
        } else {
            leads.filter { (lead, comics) -> lead != familyName.asKey() && comics.size >= smallest }
                .values
                .sortedByDescending { it.size }
                .take(mostApart)
                .toMutableList()
        }
        var others = family - apart.flatten().toSet()
        // Not so many that hardly anything stays behind
        while (others.isNotEmpty() && others.size < smallest) others = others + apart.removeAt(apart.lastIndex)

        val boxes = apart.map { comics -> nameOf(comics) { it.lead } to comics }
        return if (others.isEmpty()) boxes else boxes + (familyName to others)
    }

    /** Everyone's series next to each other, whoever has the most first, and each in the order they came out. */
    private fun inOrder(box: List<Known>): List<Long> {
        return box.groupBy { it.facts.lead.asKey() }
            .values
            .sortedByDescending { it.size }
            .flatMap { comics ->
                comics.sortedWith(
                    compareBy<Known> { if (it.facts.year == 0) Int.MAX_VALUE else it.facts.year }
                        .thenBy { it.comic.manga.title.lowercase() },
                )
            }
            .map { it.comic.id }
    }

    /**
     * Puts a new comic with its own kind. That's where most of them are now, wherever they were put at first and
     * whatever the box has been called since.
     */
    fun add(comic: Long, boxes: List<Box>, facts: Map<Long, ComicFacts>): List<Box> {
        val own = facts[comic]
        val box = if (own == null) {
            null
        } else {
            ownBox(own, boxes, facts)
                ?: boxes.withMost(own, facts) { it.lead }
                ?: boxes.withMost(own, facts) { it.family }
                ?: boxes.called(moreOf(own.publisher))
                ?: boxes.called(own.publisher)
        }
        val place = box ?: boxes.called(EVERYTHING_ELSE) ?: return boxes + Box(EVERYTHING_ELSE, listOf(comic))
        return put(comic, place, boxes, facts)
    }

    /** Gets comics that have a box of their own out of the ones for whatever is left over, and touches nothing else. */
    fun tidy(boxes: List<Box>, facts: Map<Long, ComicFacts>): List<Box> {
        val leftOvers = boxes.filter { it.isForLeftOvers(facts) }.flatMap { it.comics }
        return leftOvers.fold(boxes) { current, comic ->
            val own = facts[comic] ?: return@fold current
            if (ownBox(own, current, facts) == null) return@fold current
            val without = current.map { box -> box.copy(comics = box.comics - comic) }
            // Looked up again, since taking the comic out made for other boxes
            ownBox(own, without, facts)?.let { put(comic, it, without, facts) } ?: current
        }
    }

    /** The one with the most comics about the same character, or that is named after it or its family. */
    private fun ownBox(own: ComicFacts, boxes: List<Box>, facts: Map<Long, ComicFacts>): Box? {
        val themed = boxes.filterNot { it.isForLeftOvers(facts) }
        return themed.withMost(own, facts) { it.lead } ?: themed.called(own.lead) ?: themed.called(own.family)
    }

    private fun List<Box>.withMost(
        own: ComicFacts,
        facts: Map<Long, ComicFacts>,
        what: (ComicFacts) -> String,
    ): Box? {
        val wanted = what(own).asKey().ifEmpty { return null }
        fun Box.count() = comics.count { id -> facts[id]?.let(what)?.asKey() == wanted }
        return maxByOrNull { it.count() }?.takeIf { it.count() > 0 }
    }

    private fun List<Box>.called(name: String): Box? {
        val wanted = name.asKey().ifEmpty { return null }
        return find { it.name.asKey() == wanted }
    }

    private fun Box.isForLeftOvers(facts: Map<Long, ComicFacts>): Boolean {
        val key = name.asKey()
        return key == EVERYTHING_ELSE.asKey() ||
            facts.values.any { key == it.publisher.asKey() || key == moreOf(it.publisher).asKey() }
    }

    private fun put(comic: Long, box: Box, boxes: List<Box>, facts: Map<Long, ComicFacts>): List<Box> {
        val own = facts[comic]
        val neighbour = box.comics.indexOfLast { id ->
            own != null && facts[id]?.lead?.asKey() == own.lead.asKey()
        }
        val place = if (neighbour < 0) box.comics.size else neighbour + 1
        val comics = box.comics.take(place) + comic + box.comics.drop(place)
        return boxes.map { if (it === box) it.copy(comics = comics) else it }
    }

    private fun moreOf(publisher: String) = "More $publisher"

    /** The spelling that's used the most. */
    private fun nameOf(comics: List<Known>, what: (ComicFacts) -> String): String {
        return comics.groupingBy { what(it.facts) }.eachCount().maxBy { it.value }.key
    }

    private class Known(val comic: LibraryManga, val facts: ComicFacts)
}
