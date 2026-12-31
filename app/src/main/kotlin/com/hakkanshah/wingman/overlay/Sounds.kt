package com.hakkanshah.wingman.overlay

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.core.sound.Pace
import com.hakkanshah.wingman.data.SoundStyle

/** What a sound is for. */
enum class Sound { TICK, CHOSEN, READY, USED }

/** The files are made by video/sounds.py, in the order of [Sound]. */
private val files = mapOf(
    SoundStyle.SOFT to listOf(R.raw.soft_tick, R.raw.soft_chosen, R.raw.soft_ready, R.raw.soft_used),
    SoundStyle.DROP to listOf(R.raw.drop_tick, R.raw.drop_chosen, R.raw.drop_ready, R.raw.drop_used),
    SoundStyle.WOOD to listOf(R.raw.wood_tick, R.raw.wood_chosen, R.raw.wood_ready, R.raw.wood_used),
)

/** The small sounds of the glass, in the style that was picked. */
class Sounds(context: Context, val style: SoundStyle) {
    private val player = SoundPlayer(context, files[style].orEmpty())
    private val pace = Pace(TICK_GAP_MS)

    fun play(sound: Sound) { if (sound != Sound.TICK || pace.allows(SystemClock.uptimeMillis())) player.play(sound.ordinal) }
    fun release() = player.release()

    private companion object { const val TICK_GAP_MS = 50L }
}

/**
 * Plays short files at once. They are system sounds: they follow that volume, and because they never ask for audio
 * focus, music goes on underneath. Use from the main thread.
 */
class SoundPlayer(context: Context, files: List<Int>, private val onLoaded: () -> Unit = {}) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = files.map { pool.load(context, it, 1) }
    private val loaded = HashSet<Int>()
    /** What was to be played before it was loaded, and when. A suggestion that opens by itself is that early. */
    private var early: Triple<Int, Float, Long>? = null

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) loaded += id
            if (loaded.size == files.size) onLoaded()
            early?.takeIf { it.first == id }?.let { (_, rate, at) ->
                early = null
                if (status == 0 && SystemClock.uptimeMillis() - at < LATE_MS) start(id, rate)
            }
        }
    }

    /** The file at [index], higher and faster above a [rate] of 1. Gives what [stop] needs, or 0. */
    fun play(index: Int, rate: Float = 1f): Int {
        val id = ids.getOrNull(index) ?: return 0
        if (id in loaded) return start(id, rate)
        early = Triple(id, rate, SystemClock.uptimeMillis())
        return 0
    }

    fun stop(stream: Int) { if (stream != 0) pool.stop(stream) }

    private fun start(id: Int, rate: Float) = if (welcome()) pool.play(id, 1f, 1f, 1, 0, rate) else 0

    /** Asked each time, because the phone can be silenced while the replies are open. */
    private fun welcome() = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL && notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

    fun release() = pool.release()

    private companion object {
        /** A sound that comes later than this belongs to nothing on screen any more. */
        const val LATE_MS = 400L
    }
}
