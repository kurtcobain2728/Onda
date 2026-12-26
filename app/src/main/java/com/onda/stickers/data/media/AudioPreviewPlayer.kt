package com.onda.stickers.data.media

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.content.Context
import android.net.Uri

/** Plays the real audio selection (video track or picked audio file) for the editor preview. */
class AudioPreviewPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null

    fun play(uri: String, startMs: Long): Boolean {
        stop()
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            mp.setDataSource(appContext, Uri.parse(uri))
            mp.setOnPreparedListener { ready ->
                if (player !== ready) return@setOnPreparedListener
                runCatching {
                    ready.seekTo(startMs.coerceAtLeast(0L).toInt())
                    ready.start()
                }.onFailure { stop() }
            }
            mp.setOnCompletionListener { done ->
                if (player === done) stop()
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed) stop()
                true
            }
            player = mp
            mp.prepareAsync()
            true
        } catch (_: Exception) {
            runCatching { mp.release() }
            player = null
            false
        }
    }

    fun stop() {
        val mp = player ?: return
        player = null
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.release() }
    }
}
