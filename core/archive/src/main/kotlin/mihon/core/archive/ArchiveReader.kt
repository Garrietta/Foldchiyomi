package mihon.core.archive

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/**
 * An archive that is read straight from memory it has been mapped to.
 *
 * A page can still be decoding when the reader moves on and closes its archive. Reading memory that is no longer mapped
 * takes the whole app down, so the mapping outlives [close] for as long as any stream of it is open.
 */
class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
    private val address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)
    private val mapping = SharedResource { Os.munmap(address, size) }
    private val finder = EntryFinder(
        open = ::open,
        next = { it.getNextEntry()?.name },
        close = ArchiveInputStream::close,
    )

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T = open().use {
        block(generateSequence { it.getNextEntry() })
    }

    fun getInputStream(entryName: String): InputStream? {
        val found = finder.find(entryName) ?: return null
        return EntryInputStream(found.archive) { isIntact ->
            if (isIntact) finder.putAside(found) else found.archive.close()
        }
    }

    private fun open(): ArchiveInputStream {
        if (!mapping.acquire()) throw IOException("The archive has been closed")
        return try {
            ArchiveInputStream(address, size, onClose = mapping::release)
        } catch (e: Throwable) {
            mapping.release()
            throw e
        }
    }

    override fun close() {
        finder.close()
        mapping.close()
    }
}
