package mihon.core.archive

/** Puts [free] off until whoever is using something has finished with it. It is called once, from [close] on. */
internal class SharedResource(private val free: () -> Unit) {
    private var users = 0
    private var isClosed = false

    /** Returns false when it's too late to start using it. */
    @Synchronized
    fun acquire(): Boolean {
        if (isClosed) return false
        users++
        return true
    }

    @Synchronized
    fun release() {
        check(users > 0) { "Released more often than acquired" }
        users--
        if (isClosed && users == 0) free()
    }

    @Synchronized
    fun close() {
        if (isClosed) return
        isClosed = true
        if (users == 0) free()
    }
}
