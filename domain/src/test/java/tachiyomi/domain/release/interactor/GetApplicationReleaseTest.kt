package tachiyomi.domain.release.interactor

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

class GetApplicationReleaseTest {

    private val service = mockk<ReleaseService>()
    private val getApplicationRelease = GetApplicationRelease(service)

    private fun release(build: Int, info: String = "- Change $build") = Release(
        build = build,
        versionName = "1.8.2",
        info = info,
        releaseLink = "https://example.com/$build",
        downloadLink = "https://example.com/$build.apk",
        sha256 = null,
    )

    @Test
    fun `the newest build is offered with everything since the installed one`() = runTest {
        coEvery { service.getBuilds("repo") } returns listOf(release(64), release(66), release(65), release(63))
        val update = getApplicationRelease.await("repo", installedBuild = 64)!!
        update.build shouldBe 66
        update.downloadLink shouldBe "https://example.com/66.apk"
        update.info shouldBe "- Change 66\n- Change 65"
    }

    @Test
    fun `nothing is offered when the installed build is the newest or newer`() = runTest {
        coEvery { service.getBuilds("repo") } returns listOf(release(64), release(63))
        getApplicationRelease.await("repo", installedBuild = 64) shouldBe null
        getApplicationRelease.await("repo", installedBuild = 90) shouldBe null
    }

    @Test
    fun `nothing is offered when there are no builds yet`() = runTest {
        coEvery { service.getBuilds("repo") } returns emptyList()
        getApplicationRelease.await("repo", installedBuild = 1) shouldBe null
    }

    @Test
    fun `a build with nothing to say doesn't leave a gap`() = runTest {
        coEvery { service.getBuilds("repo") } returns listOf(release(3), release(2, info = " \n"), release(1))
        getApplicationRelease.await("repo", installedBuild = 0)!!.info shouldBe "- Change 3\n- Change 1"
    }
}
