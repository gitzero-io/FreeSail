package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * This TV's apps under a code, for setting up another TV (decision 0040). Off until somebody asks for the code.
 * From then on the list follows what is installed here ([keep]); the server gives an account the same code every time.
 */
class SharedAppList(
    private val store: LockStore,
    private val save: suspend (List<String>) -> String,
    private val stop: suspend () -> Unit,
) {
    private val lock = Mutex()
    private var saved: Set<String>? = store.read(APPS)?.split(',')?.filter(String::isNotEmpty)?.toSet()

    /** The code while the list is shared, else null (Compose state). */
    var code by mutableStateOf(store.read(CODE)); private set

    /** Shares [apps] (catalog ids). Throws when the server can't be reached. */
    suspend fun start(apps: List<String>) = lock.withLock { send(apps) }

    /** The apps on this TV are now [apps]: saves them if the list is shared and they changed. A failure is tried again next time. */
    suspend fun keep(apps: List<String>) = lock.withLock {
        if (code == null || apps.toSet() == saved) return@withLock
        try { send(apps) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    suspend fun stop() = lock.withLock {
        stop.invoke()
        store.write(mapOf(CODE to null, APPS to null))
        saved = null
        code = null
    }

    private suspend fun send(apps: List<String>) {
        val given = save(apps)
        store.write(mapOf(CODE to given, APPS to apps.joinToString(",")))
        saved = apps.toSet()
        code = given
    }

    private companion object { const val CODE = "code"; const val APPS = "apps" }
}
