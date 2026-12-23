package tachiyomi.domain.release.model

/**
 * A build of the app that can be installed on this phone.
 *
 * @param build counts up by at least one with every build, unlike [versionName].
 * @param info what changed since the build before it, as Markdown.
 * @param sha256 of the file at [downloadLink], if it's known.
 */
data class Release(
    val build: Int,
    val versionName: String,
    val info: String,
    val releaseLink: String,
    val downloadLink: String,
    val sha256: String?,
)
