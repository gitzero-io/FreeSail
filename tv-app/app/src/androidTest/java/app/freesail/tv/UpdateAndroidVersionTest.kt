package app.freesail.tv

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.install.ApkFiles
import app.freesail.tv.install.PendingInstalls
import app.freesail.tv.update.SelfUpdater
import app.freesail.tv.util.t
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The real updater reading a version file, told it runs on Android 6 or on a newer one. No network. */
class UpdateAndroidVersionTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    /** The app's own context, with settings of its own, so the test leaves FreeSail's alone. */
    private val context = object : ContextWrapper(target) {
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("test_$name", mode)
    }
    private val requests = mutableListOf<String>()
    private var minSdk: Int? = 24

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url.toString()
        requests += url
        val isFile = url == BuildConfig.VERSION_URL
        val sdk = minSdk?.let { ",\"min_sdk\":$it" }.orEmpty()
        val body = """{"version_code":${BuildConfig.VERSION_CODE + 1},"version_name":"9.9.9","url":"$APK","sha256":"${"a".repeat(64)}","size":4,"notes":"New"$sdk}"""
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body((if (isFile) body else "nope").toResponseBody("text/plain".toMediaType())).build()
    }.build()

    private val store = object : PendingInstalls.Store {
        private var v: String? = null
        override fun read() = v
        override fun write(value: String): Boolean { v = value; return true }
    }
    private fun updater(sdk: Int) = SelfUpdater(context, http, PendingInstalls(store), ApkFiles(File(target.cacheDir, "test-apks")), sdk)

    @After fun clean() {
        context.getSharedPreferences("freesail_update", Context.MODE_PRIVATE).edit().clear().commit()
        File(target.cacheDir, "test-apks").deleteRecursively()
    }

    private fun refusedOnAndroid6() = runBlocking {
        val u = updater(23)
        assertTrue("the check itself works", u.check())
        assertNull(u.available)
        assertFalse(u.highlight)
        assertFalse("not shown as an error", u.failed)
        assertEquals(t(R.string.upd_needs_android, "9.9.9", "7.0"), u.message)
        u.update()
        assertEquals("nothing was downloaded", listOf(BuildConfig.VERSION_URL), requests)
    }

    @Test fun android6IsToldWhyAndDownloadsNothing() = refusedOnAndroid6()

    @Test fun android6IsRefusedAVersionFileThatDoesNotSay() { minSdk = null; refusedOnAndroid6() }

    @Test fun android7IsOfferedItAndTheHashIsStillChecked() = runBlocking {
        val u = updater(24)
        u.check()
        assertNotNull(u.available)
        assertTrue(u.highlight)
        assertNull(u.message)
        u.update() // the file isn't what the version file promised
        assertEquals(listOf(BuildConfig.VERSION_URL, APK), requests)
        assertTrue(u.failed)
        assertEquals(t(R.string.hash_mismatch), u.message)
    }

    @Test fun android7IsOfferedTodaysVersionFile() = runBlocking {
        minSdk = null
        val u = updater(24)
        u.check()
        assertNotNull(u.available)
    }

    private companion object { val APK = BuildConfig.UPDATE_APK_PREFIX + "v9.9.9/FreeSail.apk" }
}
