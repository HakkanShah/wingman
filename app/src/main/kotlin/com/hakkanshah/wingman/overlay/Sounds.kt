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

/**
 * The small sounds of the glass. They are system sounds: they follow that volume, and because they never ask for
 * audio focus, music goes on underneath. Use from the main thread.
 */
class Sounds(context: Context, val style: SoundStyle) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = files[style].orEmpty().mapIndexed { i, file -> Sound.entries[i] to pool.load(context, file, 1) }.toMap()
    private val loaded = HashSet<Int>()
    /** What was to be played before it was loaded, and when. A suggestion that opens by itself is that early. */
    private var early: Pair<Int, Long>? = null
    private val pace = Pace(TICK_GAP_MS)

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) loaded += id
            early?.takeIf { it.first == id }?.let { (_, at) ->
                early = null
                if (status == 0 && SystemClock.uptimeMillis() - at < LATE_MS) start(id)
            }
        }
    }

    fun play(sound: Sound) {
        val now = SystemClock.uptimeMillis()
        if (sound == Sound.TICK && !pace.allows(now)) return
        val id = ids[sound] ?: return
        if (id in loaded) start(id) else early = id to now
    }

    private fun start(id: Int) { if (welcome()) pool.play(id, 1f, 1f, 1, 0, 1f) }

    /** Asked each time, because the phone can be silenced while the replies are open. */
    private fun welcome() = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL && notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

    fun release() = pool.release()

    private companion object {
        const val TICK_GAP_MS = 50L
        /** A sound that comes later than this belongs to nothing on screen any more. */
        const val LATE_MS = 400L
    }
}
