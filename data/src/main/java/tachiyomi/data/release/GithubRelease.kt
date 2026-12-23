package tachiyomi.data.release

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import tachiyomi.domain.release.model.Release

/** A release as GitHub describes it. */
@Serializable
data class GithubRelease(
    @SerialName("tag_name")
    val tag: String,
    @SerialName("name")
    val title: String? = null,
    @SerialName("body")
    val info: String? = null,
    @SerialName("html_url")
    val releaseLink: String,
    @SerialName("draft")
    val isDraft: Boolean = false,
    @SerialName("prerelease")
    val isPrerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

/** @param digest is something like "sha256:0123…". */
@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url")
    val downloadLink: String,
    val digest: String? = null,
)

/**
 * Returns null for a release that isn't a build of the app, or has nothing for this phone.
 *
 * @param abis what the phone can run, best first.
 */
internal fun GithubRelease.toRelease(abis: List<String>): Release? {
    if (isDraft || isPrerelease) return null
    val build = buildTag.matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    val asset = (abis + UNIVERSAL).firstNotNullOfOrNull { abi -> assets.find { it.name.endsWith("-$abi.apk") } }
        ?: return null
    return Release(
        build = build,
        versionName = title?.let { versionInTitle.find(it)?.value }.orEmpty(),
        info = info.orEmpty(),
        releaseLink = releaseLink,
        downloadLink = asset.downloadLink,
        sha256 = asset.digest?.substringAfter("sha256:", missingDelimiterValue = "")?.ifEmpty { null },
    )
}

private const val UNIVERSAL = "universal"
private val buildTag = Regex("""build-(\d+)""")
private val versionInTitle = Regex("""\d+(?:\.\d+)+""")
