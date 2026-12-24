/*
 * Copyright (c) 2019 Hemanth Savarala.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by
 * the Free Software Foundation either version 3 of the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 */
package code.name.monkey.retromusic.service

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.extensions.showToast
import code.name.monkey.retromusic.extensions.uri
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.service.playback.Playback.PlaybackCallbacks
import code.name.monkey.retromusic.util.PreferenceUtil.playbackPitch
import code.name.monkey.retromusic.util.PreferenceUtil.playbackSpeed
import code.name.monkey.retromusic.util.logE
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class MultiPlayer(context: Context) : LocalPlayback(context) {

    private lateinit var exoPlayer: ExoPlayer
    private var pendingCompletion: ((Boolean) -> Unit)? = null
    override var callbacks: PlaybackCallbacks? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override var isInitialized = false
        private set

    init {
        val initBlock = {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_UNKNOWN)
                .build()

            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                    enableOffload: Boolean
                ): AudioSink? {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(true)
                        .setEnableAudioTrackPlaybackParams(false)
                        .setAudioProcessorChain(object : androidx.media3.common.audio.AudioProcessorChain {
                            private val processors = arrayOf<androidx.media3.common.audio.AudioProcessor>(
                                SafeFloatAudioProcessor()
                            )
                            override fun getAudioProcessors() = processors
                            override fun applyPlaybackParameters(playbackParameters: PlaybackParameters) = playbackParameters
                            override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean) = false
                            override fun getMediaDuration(playoutDuration: Long) = playoutDuration
                            override fun getSkippedOutputFrameCount() = 0L
                        })
                        .build()
                }
            }.apply {
                setEnableAudioFloatOutput(true)
                setEnableAudioOffload(false)
            }

            exoPlayer = ExoPlayer.Builder(context, renderersFactory)
                .setAudioAttributes(audioAttributes, false)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                OrtemEqualizerManager.getInstance(context).attachToSession(exoPlayer.audioSessionId)
            }

            exoPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            if (!isInitialized) {
                                isInitialized = true
                                pendingCompletion?.invoke(true)
                                pendingCompletion = null
                            }
                        }

                        Player.STATE_ENDED -> {
                            callbacks?.onTrackEnded()
                        }
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        callbacks?.onTrackWentToNext()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    isInitialized = false
                    pendingCompletion?.invoke(false)
                    pendingCompletion = null
                    context.showToast(R.string.unplayable_file)
                    logE("ExoPlayer error: ${error.message}")
                }
            })
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            initBlock()
        } else {
            runBlocking(Dispatchers.Main) { initBlock() }
        }
    }

    private fun <T> runOnMain(block: () -> T): T {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            runBlocking(Dispatchers.Main) { block() }
        }
    }

    override fun setDataSource(
        song: Song,
        force: Boolean,
        completion: (success: Boolean) -> Unit,
    ) {
        isInitialized = false
        pendingCompletion = completion
        mainHandler.post {
            try {
                if (!::exoPlayer.isInitialized) return@post
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed, playbackPitch)
                val uri = if (song.data.isNotEmpty()) Uri.fromFile(File(song.data)) else song.uri
                exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                exoPlayer.prepare()
            } catch (e: Exception) {
                isInitialized = false
                pendingCompletion = null
                completion(false)
                e.printStackTrace()
            }
        }
    }

    override fun setNextDataSource(path: String?) {
        mainHandler.post {
            if (!::exoPlayer.isInitialized) return@post
            while (exoPlayer.mediaItemCount > 1) {
                exoPlayer.removeMediaItem(1)
            }
            if (path != null) {
                val nextUri = when {
                    path.startsWith("content://") -> path.toUri()
                    path.startsWith("/") -> Uri.fromFile(File(path))
                    else -> Uri.parse(path)
                }
                exoPlayer.addMediaItem(MediaItem.fromUri(nextUri))
            }
        }
    }

    override fun start(): Boolean {
        super.start()
        return runOnMain {
            try {
                exoPlayer.play()
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override fun stop() {
        super.stop()
        runOnMain {
            if (::exoPlayer.isInitialized) {
                exoPlayer.stop()
            }
            isInitialized = false
        }
    }

    override fun release() {
        stop()
        runOnMain {
            if (::exoPlayer.isInitialized) {
                exoPlayer.release()
            }
        }
    }

    override fun pause(): Boolean {
        super.pause()
        return runOnMain {
            try {
                exoPlayer.pause()
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override val isPlaying: Boolean
        get() = isInitialized && runOnMain { exoPlayer.isPlaying }

    override fun duration(): Int {
        if (!isInitialized) return -1
        return runOnMain {
            val dur = exoPlayer.duration
            if (dur == C.TIME_UNSET) -1 else dur.toInt()
        }
    }

    override fun position(): Int {
        if (!isInitialized) return -1
        return runOnMain { exoPlayer.currentPosition.toInt() }
    }

    override fun seek(whereto: Int, force: Boolean): Int {
        return runOnMain {
            try {
                exoPlayer.seekTo(whereto.toLong())
                whereto
            } catch (e: Exception) {
                -1
            }
        }
    }

    override fun setVolume(vol: Float): Boolean {
        return runOnMain {
            try {
                exoPlayer.volume = vol
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override fun setAudioSessionId(sessionId: Int): Boolean {
        return runOnMain {
            try {
                exoPlayer.audioSessionId = sessionId
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override val audioSessionId: Int
        get() = runOnMain {
            if (::exoPlayer.isInitialized) exoPlayer.audioSessionId else 0
        }

    override fun onError(mp: MediaPlayer, what: Int, extra: Int): Boolean = false

    override fun onCompletion(mp: MediaPlayer) {}

    override fun setCrossFadeDuration(duration: Int) {}

    override fun setPlaybackSpeedPitch(speed: Float, pitch: Float) {
        runOnMain {
            exoPlayer.playbackParameters = PlaybackParameters(speed, pitch)
        }
    }

    companion object {
        val TAG: String = MultiPlayer::class.java.simpleName
    }
}

@OptIn(UnstableApi::class)
class SafeFloatAudioProcessor : androidx.media3.common.audio.BaseAudioProcessor() {
    override fun onConfigure(
        inputAudioFormat: androidx.media3.common.audio.AudioProcessor.AudioFormat
    ): androidx.media3.common.audio.AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            return androidx.media3.common.audio.AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return androidx.media3.common.audio.AudioProcessor.AudioFormat.NOT_SET
        }
        return androidx.media3.common.audio.AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            C.ENCODING_PCM_FLOAT
        )
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val remaining = inputBuffer.remaining()
        val outputBuffer = replaceOutputBuffer(remaining * 2)
        inputBuffer.order(java.nio.ByteOrder.nativeOrder())
        outputBuffer.order(java.nio.ByteOrder.nativeOrder())
        while (inputBuffer.remaining() >= 2) {
            val sample16 = inputBuffer.short
            outputBuffer.putFloat(sample16 / 32768.0f)
        }
        outputBuffer.flip()
    }
}
