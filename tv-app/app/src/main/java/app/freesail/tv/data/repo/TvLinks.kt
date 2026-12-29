package app.freesail.tv.data.repo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.SentApp
import app.freesail.tv.data.TvLink
import app.freesail.tv.data.TvLinkCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The calls behind "Send to my TV" (FreeSailApi; a fake in tests). */
interface TvLinkSource {
    suspend fun startTvLink(): TvLinkCode
    suspend fun tvLinks(): List<TvLink>
    suspend fun unlinkTv(linkId: String)
    suspend fun tvInbox(): List<SentApp>
    suspend fun answerTvSend(sendId: String)
}

/** Remembers whether anything is linked, so a TV that never linked a browser never asks the server. */
interface LinkedStore { var linked: Boolean }

/**
 * "Send to my TV" (decision 0022): the browsers that may send apps here, and what waits for an
 * answer. Called on the main thread.
 */
class TvLinks(
    private val api: TvLinkSource,
    private val store: LinkedStore,
    /** Google Play's build has no 18+ apps: what is sent there is put aside. */
    private val adultAllowed: Boolean,
    private val scope: CoroutineScope,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** The linked browsers, newest first (Compose state); null until they have loaded. */
    var links by mutableStateOf<List<TvLink>?>(null); private set
    /** What was sent and not answered, oldest first (Compose state). */
    var inbox by mutableStateOf<List<SentApp>>(emptyList()); private set

    /** Answered here; the server may not know yet, so they don't come back meanwhile. */
    private val answered = mutableSetOf<String>()
    private val untold = mutableSetOf<String>()

    suspend fun newCode(): TvLinkCode = api.startTvLink()

    suspend fun loadLinks(): List<TvLink> = api.tvLinks().also {
        links = it
        store.linked = it.isNotEmpty()
        if (it.isEmpty()) inbox = emptyList()
    }

    /** What that browser sent and nobody answered goes too. */
    suspend fun unlink(link: TvLink) {
        api.unlinkTv(link.id)
        loadLinks()
        if (store.linked) loadInbox()
    }

    suspend fun loadInbox() {
        untold.toList().forEach { tell(it) }
        val all = api.tvInbox()
        val (shown, hidden) = all.partition { adultAllowed || !it.isAdult }
        hidden.forEach { if (answered.add(it.id)) untold += it.id }
        inbox = shown.filter { it.id !in answered }
    }

    /** Installed or not now: either way it isn't asked again. */
    fun answer(sent: SentApp) {
        answered += sent.id
        untold += sent.id
        inbox = inbox.filter { it.id != sent.id }
        scope.launch { quietly { tell(sent.id) } }
    }

    private suspend fun tell(id: String) {
        api.answerTvSend(id)
        untold -= id
    }

    /** Looks for sent apps until cancelled; less often while the server can't be reached. */
    suspend fun watch() {
        var wait = POLL_MS
        if (store.linked) quietly { loadLinks() } // unlinked in the browser: no need to go on asking
        while (true) {
            if (store.linked) wait = if (quietly { loadInbox() }) POLL_MS else (wait * 2).coerceAtMost(MAX_POLL_MS)
            pause(wait)
        }
    }

    private suspend fun quietly(job: suspend () -> Unit): Boolean = try {
        job(); true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    companion object {
        const val POLL_MS = 10_000L
        const val MAX_POLL_MS = 120_000L
    }
}
