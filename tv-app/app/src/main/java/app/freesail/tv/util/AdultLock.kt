package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Where [AdultLock] and [RatePrompts] keep their few values (SharedPreferences; a map in tests). Null removes a value. */
interface LockStore {
    fun read(key: String): String?
    fun write(values: Map<String, String?>)
}

/** What a PIN did. */
sealed interface PinResult {
    data object Opened : PinResult
    /** [left]: tries before the next wait. */
    data class Wrong(val left: Int) : PinResult
    data class Wait(val seconds: Long) : PinResult
}

/**
 * The lock on the 18+ section (decision 0017): off until someone says they are over 18 and
 * chooses a 4-digit PIN, then opened with that PIN each time.
 *
 * - Open only in memory, so a restart locks it. Leaving the section locks it at once
 *   (MainActivity), and so does being away from FreeSail for [AWAY_MS].
 * - The PIN is kept as a salted hash. Wrong tries survive a restart: after [TRIES] there is a
 *   wait, twice as long each time up to [MAX_WAIT_MS].
 * - No birth date is asked for or kept, and nothing about this leaves the TV.
 *
 * It keeps children out; it doesn't prove anyone's age. Resetting FreeSail's data removes it.
 * [create] and [open] hash the PIN, which takes a moment: call them off the main thread.
 */
class AdultLock(private val store: LockStore, private val clock: () -> Long = System::currentTimeMillis) {
    /** Whether a PIN has been chosen (Compose state). */
    var enabled by mutableStateOf(store.read(HASH) != null && store.read(SALT) != null); private set
    /** Whether the section may be shown right now (Compose state). */
    var unlocked by mutableStateOf(false); private set
    private var leftAt: Long? = null

    /** Turns the section on with [pin]. False when it's already on, or [pin] isn't 4 digits. */
    @Synchronized
    fun create(pin: String): Boolean {
        if (enabled || !isPin(pin)) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        store.write(mapOf(SALT to salt.hex(), HASH to hash(pin, salt).hex(), FAILS to null, UNTIL to null))
        enabled = true
        unlocked = true
        return true
    }

    @Synchronized
    fun open(pin: String): PinResult {
        val wait = waitSeconds()
        if (wait > 0) return PinResult.Wait(wait)
        val salt = store.read(SALT)?.unhex()
        val saved = store.read(HASH)?.unhex()
        if (salt != null && saved != null && isPin(pin) && MessageDigest.isEqual(hash(pin, salt), saved)) {
            store.write(mapOf(FAILS to null, UNTIL to null))
            unlocked = true
            return PinResult.Opened
        }
        val fails = (store.read(FAILS)?.toIntOrNull() ?: 0) + 1
        if (fails % TRIES != 0) {
            store.write(mapOf(FAILS to fails.toString()))
            return PinResult.Wrong(TRIES - fails % TRIES)
        }
        val waitMs = (FIRST_WAIT_MS shl (fails / TRIES - 1).coerceAtMost(10)).coerceAtMost(MAX_WAIT_MS)
        store.write(mapOf(FAILS to fails.toString(), UNTIL to (clock() + waitMs).toString()))
        return PinResult.Wait(waitMs / 1000)
    }

    /** How long until the next try; 0 when one is allowed. Never more than [MAX_WAIT_MS], in case the TV's clock was set back. */
    fun waitSeconds(): Long {
        val until = store.read(UNTIL)?.toLongOrNull() ?: return 0
        return ((until - clock()).coerceIn(0, MAX_WAIT_MS) + 999) / 1000
    }

    fun lock() { unlocked = false }

    /** Removes the PIN and hides the section again. Only while it's open. */
    @Synchronized
    fun turnOff(): Boolean {
        if (!unlocked) return false
        store.write(mapOf(SALT to null, HASH to null, FAILS to null, UNTIL to null))
        unlocked = false
        enabled = false
        return true
    }

    /** FreeSail is no longer on screen. Android's own install screen counts too, so it isn't locked at once. */
    fun away() { leftAt = clock() }

    fun back() {
        val left = leftAt ?: return
        leftAt = null
        if (clock() - left !in 0 until AWAY_MS) lock() // also when the clock was set back
    }

    companion object {
        const val PIN_LENGTH = 4
        const val TRIES = 5
        const val FIRST_WAIT_MS = 60_000L
        const val MAX_WAIT_MS = 30 * 60_000L
        const val AWAY_MS = 2 * 60_000L

        private const val SALT = "adult_salt"
        private const val HASH = "adult_hash"
        private const val FAILS = "adult_fails"
        private const val UNTIL = "adult_until"

        fun isPin(s: String): Boolean = s.length == PIN_LENGTH && s.all { it in '0'..'9' }

        // HmacSHA1, because Android 7 (our oldest) has no SHA-256 version.
        private fun hash(pin: String, salt: ByteArray): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 10_000, 160)).encoded

        private fun ByteArray.hex() = joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        private fun String.unhex(): ByteArray? =
            if (length % 2 != 0) null else runCatching { chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
    }
}
