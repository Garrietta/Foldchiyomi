package eu.kanade.tachiyomi.data.gemini

import tachiyomi.domain.library.model.LibraryManga

/**
 * Makes what's known about the comics agree with itself.
 *
 * Comics are asked about in batches and on different days, and Gemini doesn't always say the same: that one series is
 * about the Hulk and the next about the Incredible Hulk, or that he belongs to the Avengers here and to nobody there.
 * Each of those can be defended, but together they put his comics in two boxes. So the same name in different words is
 * one name, the title has a say in who a comic is about, and everyone has a single family.
 */
internal fun settle(library: List<LibraryManga>, facts: Map<Long, ComicFacts>): Map<Long, ComicFacts> {
    val sameNames = joinNames(facts)
    val leads = leadsIn(sameNames.values)
    val fromTitles = library.mapNotNull { comic ->
        sameNames[comic.id]?.let { own -> comic.id to (leadInTitle(comic.manga.title, own, leads) ?: own) }
    }.toMap()

    // The family that most of them were said to have. When it's a draw, the one that more others are in
    val familySizes = fromTitles.values.groupingBy { it.family.asKey() }.eachCount()
    val families = fromTitles.values
        .filter { it.family.isNotBlank() }
        .groupBy { it.lead.asKey() }
        .mapValues { (_, same) ->
            same.groupBy { it.family.asKey() }
                .values
                .maxWith(compareBy<List<ComicFacts>> { it.size }.thenBy { familySizes[it.first().family.asKey()] })
                .first()
                .family
        }
    return fromTitles.mapValues { (_, own) -> own.copy(family = families[own.lead.asKey()] ?: own.lead) }
}

private class Lead(val key: String, val name: String, val publisher: String, val count: Int)

private fun leadsIn(facts: Collection<ComicFacts>): List<Lead> {
    // An event can be said to be about everyone at Marvel, which doesn't make that a character
    val publishers = facts.map { it.publisher.asKey() }.toSet()
    return facts.groupBy { it.lead.asKey() to it.publisher.asKey() }
        .filterKeys { (key, _) -> key.length >= SHORTEST_NAME && key !in publishers }
        .map { (key, same) ->
            val name = same.groupingBy { it.lead }.eachCount().maxBy { it.value }.key
            Lead(key.first, name, key.second, same.size)
        }
}

/** The Incredible Hulk is the Hulk, as long as there are more comics that say so. */
private fun joinNames(facts: Map<Long, ComicFacts>): Map<Long, ComicFacts> {
    val leads = leadsIn(facts.values)
    val shorter = leads.associate { lead ->
        val words = lead.name.words()
        (lead.key to lead.publisher) to leads
            .filter { it.key != lead.key && it.publisher == lead.publisher && it.count >= lead.count }
            .firstIn(words)
    }
    return facts.mapValues { (_, own) ->
        var name = own.lead
        // It ends, because every next name is a part of the last one
        while (true) name = shorter[name.asKey() to own.publisher.asKey()]?.name ?: break
        own.copy(lead = name)
    }
}

/** Somebody who has more comics here and is named in the title, when the one it's said to be about isn't. */
private fun leadInTitle(title: String, own: ComicFacts, leads: List<Lead>): ComicFacts? {
    // Whoever is named first when two meet, since the other one is visiting
    val words = title.split(versus, limit = 2).first().words()
    if (words.placeOf(own.lead.asKey()) >= 0) return null
    val named = leads
        .filter { it.count >= 2 && it.publisher == own.publisher.asKey() }
        .firstIn(words)
        ?: return null
    // The family was that of the other one. A blank one doesn't count, so it gets the one that this lead has
    return own.copy(lead = named.name, family = "")
}

private fun List<Lead>.firstIn(words: List<String>): Lead? {
    return filter { words.placeOf(it.key) >= 0 }
        .minWithOrNull(compareBy<Lead> { words.placeOf(it.key) }.thenByDescending { it.key.length })
}

/** Whole words only: there's no Hulk in She-Hulk, and no Batman in Batmania. */
private fun String.words(): List<String> {
    return lowercase()
        .replace(possessive, "")
        .split(betweenWords)
        .map { it.filter(Char::isLetterOrDigit) }
        .filter { it.isNotEmpty() }
}

/** @return where in these words the name with this [key] starts, however many of them it takes. */
private fun List<String>.placeOf(key: String): Int = indices.firstOrNull { start ->
    var soFar = ""
    subList(start, size).any { word ->
        soFar += word
        soFar == key
    }
} ?: -1

private const val SHORTEST_NAME = 3
private val versus = Regex("\\s(vs\\.?|versus)\\s", RegexOption.IGNORE_CASE)
private val possessive = Regex("['’]s\\b")
private val betweenWords = Regex("[^\\p{L}\\p{N}'’-]+")
