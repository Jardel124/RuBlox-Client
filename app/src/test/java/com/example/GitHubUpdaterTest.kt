package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.updater.GitHubReleaseAssetDto
import com.example.data.updater.GitHubReleaseDto
import com.example.data.updater.GitHubUpdateRepository
import com.example.data.updater.UpdateCheckResult
import com.example.data.updater.UpdateVersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubUpdaterTest {

    @Test
    fun `version comparator handles 4-part semver tags and suffixes`() {
        assertTrue(UpdateVersionComparator.isNewer("v0.0.2.2", "0.0.2.1"))
        assertTrue(UpdateVersionComparator.isNewer("v0.1.0", "0.0.2.1"))
        assertTrue(UpdateVersionComparator.isNewer("0.0.3.0-beta", "v0.0.2.1"))
        assertFalse(UpdateVersionComparator.isNewer("v0.0.2.1", "0.0.2.1"))
        assertFalse(UpdateVersionComparator.isNewer("v0.0.1.2", "0.0.2.1"))
        assertEquals(0, UpdateVersionComparator.compare("v1.2", "1.2.0.0"))
    }

    @Test
    fun `repo slug validator accepts only clean owner-repo slugs`() {
        assertTrue(UpdateVersionComparator.isValidRepoSlug("RuBlox-org/RuBlox"))
        assertTrue(UpdateVersionComparator.isValidRepoSlug("alice/my.app_1"))
        assertFalse(UpdateVersionComparator.isValidRepoSlug(""))
        assertFalse(UpdateVersionComparator.isValidRepoSlug("onlyone"))
        assertFalse(UpdateVersionComparator.isValidRepoSlug("https://github.com/a/b"))
        assertFalse(UpdateVersionComparator.isValidRepoSlug("a/b/c"))
    }

    @Test
    fun `parseReleaseCheckResult detects update, sha256 digest, draft, and missing apk`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = GitHubUpdateRepository(context)
        val validSha = "a".repeat(64)

        val newerDto = GitHubReleaseDto(
            tagName = "v0.0.2.5",
            name = "RuBlox v0.0.2.5",
            body = "Correções diversas",
            htmlUrl = "https://github.com/example/rublox/releases/tag/v0.0.2.5",
            draft = false,
            assets = listOf(
                GitHubReleaseAssetDto(
                    name = "RuBlox-v0.0.2.5.apk",
                    size = 22_000_000L,
                    browserDownloadUrl = "https://github.com/example/rublox/releases/download/v0.0.2.5/RuBlox-v0.0.2.5.apk",
                    digest = "sha256:$validSha",
                )
            ),
        )
        val updateRes = repo.parseReleaseCheckResult(newerDto, "0.0.2.1")
        assertTrue(updateRes is UpdateCheckResult.UpdateAvailable)
        val upd = (updateRes as UpdateCheckResult.UpdateAvailable).update
        assertEquals("v0.0.2.5", upd.versionTag)
        assertEquals(validSha, upd.expectedSha256)

        // Same version -> UpToDate
        val sameRes = repo.parseReleaseCheckResult(newerDto.copy(tagName = "v0.0.2.1"), "0.0.2.1")
        assertTrue(sameRes is UpdateCheckResult.UpToDate)

        // Draft -> UpToDate (ignored)
        val draftRes = repo.parseReleaseCheckResult(newerDto.copy(draft = true), "0.0.2.1")
        assertTrue(draftRes is UpdateCheckResult.UpToDate)

        // Missing APK -> Error
        val noApkRes = repo.parseReleaseCheckResult(newerDto.copy(assets = emptyList()), "0.0.2.1")
        assertTrue(noApkRes is UpdateCheckResult.Error)
    }

    @Test
    fun `computeSha256 produces known digest for test file`() {
        val temp = File.createTempFile("rublox_sha_test", ".bin")
        try {
            temp.writeText("rublox", Charsets.UTF_8)
            val hash = GitHubUpdateRepository.computeSha256(temp)
            assertNotNull(hash)
            assertEquals(64, hash.length)
            // Known SHA-256 of UTF-8 "rublox"
            assertEquals(
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest("rublox".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) },
                hash,
            )
        } finally {
            temp.delete()
        }
    }
}
