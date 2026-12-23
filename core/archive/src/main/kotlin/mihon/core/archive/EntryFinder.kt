package mihon.core.archive

import java.io.Closeable
import java.io.IOException

/**
 * Finds entries in something that can only be gone through from front to back.
 *
 * Pages are nearly always asked for in the order they're stored in. An archive that has just been read is therefore put
 * aside at the place it got to, and the search for the next entry goes on from there. In a solid archive starting over
 * means unpacking everything that comes before the page, so for the last page of an issue that's the whole issue.
 *
 * @param A an open archive, somewhere between its first and its last entry.
 * @param next moves an archive to its next entry and returns the name of it, or null at the end.
 */
internal class EntryFinder<A : Any>(
    private val open: () -> A,
    private val next: (A) -> String?,
    private val close: (A) -> Unit,
) : Closeable {
    /** [place] is how many entries of [archive] have gone by, counting the one it's at. */
    class Found<A : Any>(val archive: A, val place: Int)

    private val lock = Any()
    private val places = HashMap<String, Int>()
    private var aside: Found<A>? = null
    private var isClosed = false

    /** Returns an archive that is at the entry called [name]. Give it back with [putAside], or close it. */
    fun find(name: String): Found<A>? {
        takeAside(name)?.let { found -> search(found, name)?.let { return it } }
        return search(Found(open(), place = 0), name)
    }

    /** Keeps the archive for the entry after the one it's at. */
    fun putAside(found: Found<A>) {
        val unused = synchronized(lock) {
            if (isClosed) found else aside.also { aside = found }
        }
        unused?.let { close(it.archive) }
    }

    /** The one that was put aside, unless it's known to be past [name] already. */
    private fun takeAside(name: String): Found<A>? = synchronized(lock) {
        if (isClosed) throw IOException("The archive has been closed")
        val place = places[name]
        aside?.takeIf { place == null || place > it.place }?.also { aside = null }
    }

    private fun search(from: Found<A>, name: String): Found<A>? {
        var place = from.place
        try {
            while (true) {
                val entry = next(from.archive) ?: break
                place++
                synchronized(lock) { places.putIfAbsent(entry, place) }
                if (entry == name) return Found(from.archive, place)
            }
        } catch (e: Throwable) {
            close(from.archive)
            throw e
        }
        close(from.archive)
        return null
    }

    override fun close() {
        val unused = synchronized(lock) {
            isClosed = true
            aside.also { aside = null }
        }
        unused?.let { close(it.archive) }
    }
}
