package app.freesail.tv.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.R

/**
 * FreeSail's two sounds, a ship's bell: one strike when a download is done, two when there are updates.
 * They only ring while FreeSail is on screen, never over a film in another app, and can be turned off in Settings.
 */
class Bells(private val store: LockStore, private val play: (Int) -> Unit) {
    var on by mutableStateOf(store.read(OFF) == null); private set

    /** Is FreeSail on screen? Set by the activity. */
    @Volatile var onScreen = false

    /** An app, or FreeSail's own update, is downloaded and checked. */
    fun downloaded() = ring(R.raw.bell_one)

    /**
     * [updates] is everything that has an update now, one text per app and version. Rings when one of them wasn't there
     * before, so each update is announced once. While the sound is off they are remembered too: turning it on doesn't
     * announce old ones.
     */
    fun updates(updates: Set<String>) {
        val known = store.read(KNOWN)?.split('\n')?.toSet().orEmpty()
        if (updates == known || updates.isEmpty() && known.isEmpty()) return
        store.write(mapOf(KNOWN to updates.joinToString("\n").ifEmpty { null }))
        if (!known.containsAll(updates)) ring(R.raw.bell_two)
    }

    /** Turning it on lets you hear it. */
    fun change(on: Boolean) {
        this.on = on
        store.write(mapOf(OFF to if (on) null else "1"))
        if (on) ring(R.raw.bell_one)
    }

    private fun ring(@RawRes sound: Int) { if (on && onScreen) play(sound) }

    companion object {
        private const val OFF = "off"
        private const val KNOWN = "known"

        /** Plays [sound] once, at the volume of the TV's own system sounds. A TV that can't play it stays quiet. */
        fun play(context: Context, @RawRes sound: Int) {
            try {
                val how = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                MediaPlayer.create(context, sound, how, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply {
                    setOnCompletionListener { it.release() }
                    setOnErrorListener { player, _, _ -> player.release(); true }
                    start()
                }
            } catch (_: Exception) {
                // A sound is never worth an error.
            }
        }
    }
}
