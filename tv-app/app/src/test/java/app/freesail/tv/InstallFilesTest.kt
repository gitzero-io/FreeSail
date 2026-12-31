package app.freesail.tv

import app.freesail.tv.data.Version
import app.freesail.tv.data.VersionBuild
import app.freesail.tv.install.BuildCodes
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.abiOf
import app.freesail.tv.install.bestFile
import app.freesail.tv.install.filesOf
import app.freesail.tv.install.installState
import app.freesail.tv.install.runsOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which file of a version a TV installs (decision 0039). */
class InstallFilesTest {
    private val tv64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
    private val tv32 = listOf("armeabi-v7a", "armeabi")
    private val cert = "c".repeat(64)
    private fun version(file: String, vararg builds: String, minSdk: Int = 23) = Version(
        id = "v", versionCode = 10, versionName = "1.0", minSdk = minSdk, apkUrl = "https://github.com/x/y/releases/download/v1/$file",
        fileSha256 = "a".repeat(64), certSha256 = cert,
        builds = builds.mapIndexed { i, abi -> VersionBuild(abi, "https://github.com/x/y/releases/download/v1/$abi.apk", 11L + i, 23, "$i".repeat(64), 5, cert) },
    )

    @Test fun processorInTheFileName() {
        assertEquals("arm64-v8a", abiOf("https://x/arm-things/v2rayNG_2.3.15_arm64-v8a.apk"))
        assertEquals("armeabi-v7a", abiOf("https://x/VLC-Android-3.7.1-armeabi-v7a.apk"))
        assertEquals("armeabi-v7a", abiOf("https://x/cobalt-arm.apk?x=arm64"))
        assertEquals("armeabi-v7a", abiOf("https://x/LocalSend-1.19.1-android-arm32v7.apk"))
        assertEquals("x86_64", abiOf("https://x/app-x86_64.apk"))
        assertEquals("x86", abiOf("https://x/app-x86.apk"))
        assertEquals("universal", abiOf("https://x/Bravearm64Universal.apk"))
        assertNull(abiOf("https://x/arm64/Alarm-Charm.apk"))
    }

    @Test fun theListedFileWheneverItRuns() {
        assertEquals("universal", bestFile(version("app-universal.apk", "arm64-v8a"), tv64, 30).abi)
        assertNull(bestFile(version("app.apk", "arm64-v8a"), tv64, 30).abi)
        assertEquals("armeabi-v7a", bestFile(version("app-armeabi-v7a.apk", "arm64-v8a"), tv64, 30).abi)
    }

    @Test fun anotherBuildWhenItCannotRun() {
        assertEquals("armeabi-v7a", bestFile(version("app-arm64-v8a.apk", "x86", "universal", "armeabi-v7a"), tv32, 30).abi)
        assertEquals("universal", bestFile(version("app-arm64-v8a.apk", "x86", "universal"), tv32, 30).abi)
        assertEquals("arm64-v8a", bestFile(version("app-x86.apk", "armeabi-v7a", "arm64-v8a"), tv64, 30).abi)
        // Its own hash, signer and version code go with it.
        val f = bestFile(version("app-arm64-v8a.apk", "armeabi-v7a"), tv32, 30)
        assertEquals(listOf<Any?>("0".repeat(64), 11L, 10L, "v"), listOf(f.sha256, f.versionCode, f.listedCode, f.versionId))
    }

    @Test fun theListedFileWhenNoneFits() = assertEquals("arm64-v8a", bestFile(version("app-arm64-v8a.apk", "x86"), tv32, 30).abi)

    @Test fun onlyWhatThisTvCanInstall() {
        val v = version("app-arm64-v8a.apk", "armeabi-v7a", "x86", "universal", minSdk = 31)
        assertEquals(listOf("armeabi-v7a", "universal"), filesOf(v).filter { it.runsOn(tv64, 30) }.map { it.abi })
    }

    @Test fun aBuildWithAnotherCodeIsNotAnUpdateOfItself() {
        val saved = mutableMapOf<String, String?>()
        val codes = BuildCodes({ saved[it] }) { pkg, c -> saved[pkg] = c }
        val build = filesOf(version("app-universal.apk", "armeabi-v7a")).last().copy(versionCode = 7)
        fun state(installed: Long, listed: Long) = installState(codes.asListed("p", InstalledInfo(installed, cert)), listed, cert)
        assertEquals(InstallState.UpdateAvailable, state(7, 10))
        codes.installing("p", build)
        assertEquals(InstallState.UpToDate, state(7, 10))
        assertEquals("the next version is", InstallState.UpdateAvailable, state(7, 20))
        assertEquals("nor another copy", InstallState.UpdateAvailable, state(6, 10))
        codes.installing("p", filesOf(version("app-universal.apk")).first())
        assertEquals(InstallState.UpdateAvailable, state(7, 10))
    }
}
