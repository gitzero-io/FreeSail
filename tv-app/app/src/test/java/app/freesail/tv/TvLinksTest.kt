package app.freesail.tv

import app.freesail.tv.data.SentApp
import app.freesail.tv.data.TvLink
import app.freesail.tv.data.TvLinkCode
import app.freesail.tv.data.repo.LinkedStore
import app.freesail.tv.data.repo.TvLinkSource
import app.freesail.tv.data.repo.TvLinks
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.tvLinkLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** "Send to my TV" (decision 0022). */
class TvLinksTest {
    private class Server : TvLinkSource {
        var links = listOf(TvLink("l1", "Chrome on Mac"))
        var inbox = listOf(SentApp("s1", "a1", "Player", browser = "Chrome on Mac"), SentApp("s2", "a2", isAdult = true, browser = "Chrome on Mac"))
        var offline = false
        val told = mutableListOf<String>()
        var asked = 0
        private fun reach() { if (offline) throw IOException("offline") }
        override suspend fun startTvLink() = TvLinkCode("12345678", "")
        override suspend fun tvLinks(): List<TvLink> { reach(); return links }
        override suspend fun unlinkTv(linkId: String) { reach(); links = links.filter { it.id != linkId }; inbox = emptyList() }
        override suspend fun tvInbox(): List<SentApp> { asked++; reach(); return inbox }
        override suspend fun answerTvSend(sendId: String) { reach(); told += sendId; inbox = inbox.filter { it.id != sendId } }
    }
    private class Store(override var linked: Boolean) : LinkedStore

    /** The clock of [watch]: no real waiting, and it ends after [left] ms. */
    private var left = 0L
    private fun tv(server: Server, store: Store = Store(true), adult: Boolean = true) =
        TvLinks(server, store, adult, CoroutineScope(Dispatchers.Unconfined)) { ms -> left -= ms; if (left < 0) throw CancellationException("time is up") }

    private suspend fun TvLinks.watchFor(ms: Long) { left = ms; try { watch() } catch (_: CancellationException) { } }

    @Test fun aTvWithoutLinksNeverAsks() = runBlocking {
        val server = Server(); val tv = tv(server, Store(false))
        tv.watchFor(300_000)
        assertEquals(0, server.asked)
        tv.loadLinks() // the link screen saw a new one
        tv.watchFor(0)
        assertEquals(1, server.asked)
        assertEquals(listOf("s1", "s2"), tv.inbox.map { it.id })
    }

    @Test fun unlinkedInTheBrowserStopsAsking() = runBlocking {
        val server = Server().apply { links = emptyList() }; val store = Store(true); val tv = tv(server, store)
        tv.watchFor(60_000)
        assertFalse(store.linked)
        assertEquals(0, server.asked)
    }

    @Test fun anAnswerStaysAnsweredWhileOffline() = runBlocking {
        val server = Server(); val tv = tv(server)
        tv.loadInbox()
        server.offline = true
        tv.answer(tv.inbox.first())
        assertEquals(listOf("s2"), tv.inbox.map { it.id })
        server.offline = false
        tv.loadInbox() // tells the server first, then asks
        assertEquals(listOf("s1"), server.told)
        assertEquals(listOf("s2"), tv.inbox.map { it.id })
    }

    @Test fun asksLessOftenWhileOffline() = runBlocking {
        val server = Server().apply { offline = true }; val tv = tv(server)
        tv.watchFor(600_000)
        assertTrue("${server.asked}", server.asked in 5..9)
    }

    @Test fun thePlayBuildPutsAdultAppsAside() = runBlocking {
        val server = Server(); val tv = tv(server, adult = false)
        tv.loadInbox()
        assertEquals(listOf("s1"), tv.inbox.map { it.id })
        tv.loadInbox()
        assertEquals(listOf("s2"), server.told)
    }

    @Test fun unlinkingClearsWhatWasSent() = runBlocking {
        val server = Server(); val store = Store(true); val tv = tv(server, store)
        tv.loadInbox()
        tv.unlink(server.links.first())
        assertTrue(tv.inbox.isEmpty())
        assertFalse(store.linked)
    }

    @Test fun codeAndLink() {
        assertEquals("1234 5678", spacedCode("12345678"))
        assertEquals("642 198", spacedCode("642198"))
        assertEquals("https://example.org/tv/#c=12345678", tvLinkLink("https://example.org/tv/", "12345678"))
    }
}
