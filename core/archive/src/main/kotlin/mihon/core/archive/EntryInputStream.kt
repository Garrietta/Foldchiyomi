package mihon.core.archive

import java.io.IOException
import java.io.InputStream

/**
 * One entry of an archive that is used again for the next one, so nothing may be read from it after [close].
 *
 * @param onClose is told whether the archive is still in order.
 */
internal class EntryInputStream(
    private val archive: InputStream,
    private val onClose: (isIntact: Boolean) -> Unit,
) : InputStream() {
    private var isClosed = false
    private var isIntact = true

    @Synchronized
    override fun read(): Int = reading { archive.read() }

    @Synchronized
    override fun read(b: ByteArray, off: Int, len: Int): Int = reading { archive.read(b, off, len) }

    private inline fun reading(block: () -> Int): Int {
        if (isClosed) throw IOException("The page has been closed")
        return try {
            block()
        } catch (e: Throwable) {
            isIntact = false
            throw e
        }
    }

    @Synchronized
    override fun close() {
        if (isClosed) return
        isClosed = true
        onClose(isIntact)
    }
}
