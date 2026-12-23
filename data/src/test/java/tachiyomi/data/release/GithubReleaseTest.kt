package tachiyomi.data.release

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class GithubReleaseTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun release(tag: String = "build-70", extra: String = "", apks: List<String> = listOf("arm64-v8a")) = """
        {"tag_name": "$tag", "name": "Foldchiyomi 1.8.2, build 70", "body": "- Something", "html_url": "page", $extra
        "assets": [${
        apks.joinToString {
            """{"name": "Foldchiyomi-1.8.2-build-70-$it.apk", "browser_download_url": "$it", "digest": "sha256:ab12"}"""
        }
    }]}
    """.let { json.decodeFromString<GithubRelease>(it) }

    @Test
    fun `a build is read with its number, version and checksum`() {
        val release = release().toRelease(listOf("arm64-v8a"))!!
        release.build shouldBe 70
        release.versionName shouldBe "1.8.2"
        release.info shouldBe "- Something"
        release.downloadLink shouldBe "arm64-v8a"
        release.sha256 shouldBe "ab12"
    }

    @Test
    fun `the file made for the phone goes before the one for all of them`() {
        val both = release(apks = listOf("universal", "x86_64", "arm64-v8a"))
        both.toRelease(listOf("arm64-v8a", "armeabi-v7a"))!!.downloadLink shouldBe "arm64-v8a"
        both.toRelease(listOf("x86"))!!.downloadLink shouldBe "universal"
        release().toRelease(listOf("x86_64")) shouldBe null
    }

    @Test
    fun `other releases are left out`() {
        val abis = listOf("arm64-v8a")
        release(tag = "v1.8.2").toRelease(abis) shouldBe null
        release(extra = "\"draft\": true,").toRelease(abis) shouldBe null
        release(extra = "\"prerelease\": true,").toRelease(abis) shouldBe null
    }

    @Test
    fun `a release without a description or checksum is still one`() {
        val bare = json.decodeFromString<GithubRelease>(
            """{"tag_name": "build-3", "name": null, "body": null, "html_url": "page",
                "assets": [{"name": "a-universal.apk", "browser_download_url": "a", "digest": null}]}""",
        ).toRelease(listOf("arm64-v8a"))!!
        bare.info shouldBe ""
        bare.sha256 shouldBe null
    }
}
