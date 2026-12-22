package code.name.monkey.retromusic.service

import android.animation.Animator
import android.animation.ValueAnimator
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.view.animation.LinearInterpolator
import androidx.annotation.OptIn
import androidx.core.animation.doOnEnd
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
import code.name.monkey.retromusic.helper.MusicPlayerRemote
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.service.playback.Playback.PlaybackCallbacks
import code.name.monkey.retromusic.util.PreferenceUtil
import code.name.monkey.retromusic.util.PreferenceUtil.playbackPitch
import code.name.monkey.retromusic.util.PreferenceUtil.playbackSpeed
import code.name.monkey.retromusic.util.logE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel

@OptIn(UnstableApi::class)
class CrossFadePlayer(context: Context) : LocalPlayback(context) {

    private var currentPlayer: CurrentPlayer = CurrentPlayer.NOT_SET
    private var player1: ExoPlayer
    private var player2: ExoPlayer
    private var durationListener = DurationListener()
    private var mIsInitialized = false
    private var hasDataSource: Boolean = false
    private var nextDataSource: String? = null
    private var crossFadeAnimator: Animator? = null
    override var callbacks: PlaybackCallbacks? = null
    private var crossFadeDuration = PreferenceUtil.crossFadeDuration
    var isCrossFading = false

    private var pendingCompletion1: ((Boolean) -> Unit)? = null
    private var pendingCompletion2: ((Boolean) -> Unit)? = null

    init {
        player1 = buildFloatExoPlayer(isFirst = true)
        player2 = buildFloatExoPlayer(isFirst = false)
        currentPlayer = CurrentPlayer.PLAYER_ONE
    }

    private fun buildFloatExoPlayer(isFirst: Boolean): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
                enableOffload: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exo = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        if (isFirst) {
                            pendingCompletion1?.invoke(true)
                            pendingCompletion1 = null
                        } else {
                            pendingCompletion2?.invoke(true)
                            pendingCompletion2 = null
                        }
                    }
                    Player.STATE_ENDED -> {
                        if (exo == getCurrentPlayer()) {
                            callbacks?.onTrackEnded()
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                mIsInitialized = false
                if (isFirst) {
                    pendingCompletion1?.invoke(false)
                    pendingCompletion1 = null
                } else {
                    pendingCompletion2?.invoke(false)
                    pendingCompletion2 = null
                }
                context.showToast(R.string.unplayable_file)
                logE("CrossFade ExoPlayer error: ${error.message}")
            }
        })
        return exo
    }

    private fun setExoDataSourceImpl(
        player: ExoPlayer,
        path: String,
        completion: (success: Boolean) -> Unit
    ) {
        try {
            if (player == player1) {
                pendingCompletion1 = completion
            } else {
                pendingCompletion2 = completion
            }
            val uri = if (path.startsWith("content://")) path.toUri() else Uri.parse(path)
            player.stop()
            player.clearMediaItems()
            player.volume = 1.0f
            player.playbackParameters = PlaybackParameters(playbackSpeed, playbackPitch)
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        } catch (e: Exception) {
            e.printStackTrace()
            completion(false)
        }
    }

    override fun start(): Boolean {
        super.start()
        durationListener.start()
        resumeFade()
        return try {
            getCurrentPlayer()?.play()
            if (isCrossFading) {
                getNextPlayer()?.play()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override fun release() {
        stop()
        cancelFade()
        player1.release()
        player2.release()
        durationListener.cancel()
    }

    override fun stop() {
        super.stop()
        getCurrentPlayer()?.stop()
        mIsInitialized = false
    }

    override fun pause(): Boolean {
        super.pause()
        durationListener.stop()
        pauseFade()
        getCurrentPlayer()?.let {
            if (it.isPlaying) it.pause()
        }
        getNextPlayer()?.let {
            if (it.isPlaying) it.pause()
        }
        return true
    }

    override fun seek(whereto: Int, force: Boolean): Int {
        if (force) {
            endFade()
        }
        getNextPlayer()?.stop()
        return try {
            getCurrentPlayer()?.seekTo(whereto.toLong())
            whereto
        } catch (e: Exception) {
            e.printStackTrace()
            -1
        }
    }

    override fun setVolume(vol: Float): Boolean {
        cancelFade()
        return try {
            getCurrentPlayer()?.volume = vol
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override val isInitialized: Boolean
        get() = mIsInitialized

    override val isPlaying: Boolean
        get() = mIsInitialized && getCurrentPlayer()?.isPlaying == true

    override fun setDataSource(
        song: Song,
        force: Boolean,
        completion: (success: Boolean) -> Unit,
    ) {
        if (force) hasDataSource = false
        mIsInitialized = false
        if (!hasDataSource) {
            getCurrentPlayer()?.let {
                setExoDataSourceImpl(it, song.uri.toString()) { success ->
                    mIsInitialized = success
                    completion(success)
                }
            }
            hasDataSource = true
        } else {
            completion(true)
            mIsInitialized = true
        }
    }

    override fun setNextDataSource(path: String?) {
        nextDataSource = path
    }

    override fun setAudioSessionId(sessionId: Int): Boolean {
        return try {
            getCurrentPlayer()?.audioSessionId = sessionId
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override val audioSessionId: Int
        get() = getCurrentPlayer()?.audioSessionId ?: 0

    override fun duration(): Int {
        if (!mIsInitialized) return -1
        val dur = getCurrentPlayer()?.duration ?: C.TIME_UNSET
        return if (dur == C.TIME_UNSET) -1 else dur.toInt()
    }

    override fun position(): Int {
        if (!mIsInitialized) return -1
        return getCurrentPlayer()?.currentPosition?.toInt() ?: -1
    }

    override fun onCompletion(mp: MediaPlayer?) {}

    override fun onError(mp: MediaPlayer?, what: Int, extra: Int): Boolean = false

    private fun getCurrentPlayer(): ExoPlayer? {
        return when (currentPlayer) {
            CurrentPlayer.PLAYER_ONE -> player1
            CurrentPlayer.PLAYER_TWO -> player2
            CurrentPlayer.NOT_SET -> null
        }
    }

    private fun getNextPlayer(): ExoPlayer? {
        return when (currentPlayer) {
            CurrentPlayer.PLAYER_ONE -> player2
            CurrentPlayer.PLAYER_TWO -> player1
            CurrentPlayer.NOT_SET -> null
        }
    }

    private fun crossFade(fadeInPlayer: ExoPlayer, fadeOutPlayer: ExoPlayer) {
        isCrossFading = true
        fadeInPlayer.volume = 0f
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (crossFadeDuration * 1000L).coerceAtLeast(500L)
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val fraction = anim.animatedValue as Float
                fadeInPlayer.volume = fraction
                fadeOutPlayer.volume = 1f - fraction
            }
            doOnEnd {
                fadeOutPlayer.pause()
                fadeOutPlayer.volume = 1f
                crossFadeAnimator = null
                durationListener.start()
                isCrossFading = false
            }
        }
        crossFadeAnimator = animator
        animator.start()
    }

    private fun endFade() {
        crossFadeAnimator?.end()
        crossFadeAnimator = null
    }

    private fun cancelFade() {
        crossFadeAnimator?.cancel()
        crossFadeAnimator = null
    }

    private fun pauseFade() {
        crossFadeAnimator?.pause()
    }

    private fun resumeFade() {
        if (crossFadeAnimator?.isPaused == true) {
            crossFadeAnimator?.resume()
        }
    }

    enum class CurrentPlayer {
        PLAYER_ONE,
        PLAYER_TWO,
        NOT_SET
    }

    inner class DurationListener : CoroutineScope by crossFadeScope() {
        private var job: Job? = null

        fun start() {
            job?.cancel()
            job = launch(Dispatchers.Main) {
                while (isActive) {
                    delay(250)
                    onDurationUpdated(position(), duration())
                }
            }
        }

        fun stop() {
            job?.cancel()
        }
    }

    fun onDurationUpdated(progress: Int, total: Int) {
        if (total > 0 && !isCrossFading && (total - progress) / 1000 == crossFadeDuration) {
            getNextPlayer()?.let { player ->
                val nextSong = MusicPlayerRemote.nextSong
                if (nextSong != null && nextSong != Song.emptySong) {
                    nextDataSource = null
                    setExoDataSourceImpl(player, nextSong.uri.toString()) { success ->
                        if (success) switchPlayer()
                    }
                } else if (!nextDataSource.isNullOrEmpty()) {
                    setExoDataSourceImpl(player, nextDataSource!!) { success ->
                        if (success) switchPlayer()
                        nextDataSource = null
                    }
                }
            }
        }
    }

    private fun switchPlayer() {
        val next = getNextPlayer() ?: return
        val current = getCurrentPlayer() ?: return
        next.play()
        crossFade(next, current)
        currentPlayer =
            if (currentPlayer == CurrentPlayer.PLAYER_ONE || currentPlayer == CurrentPlayer.NOT_SET) {
                CurrentPlayer.PLAYER_TWO
            } else {
                CurrentPlayer.PLAYER_ONE
            }
        callbacks?.onTrackEndedWithCrossfade()
    }

    override fun setCrossFadeDuration(duration: Int) {
        crossFadeDuration = duration
    }

    override fun setPlaybackSpeedPitch(speed: Float, pitch: Float) {
        getCurrentPlayer()?.playbackParameters = PlaybackParameters(speed, pitch)
        if (getNextPlayer()?.isPlaying == true) {
            getNextPlayer()?.playbackParameters = PlaybackParameters(speed, pitch)
        }
    }

    companion object {
        val TAG: String = CrossFadePlayer::class.java.simpleName
    }
}

internal fun crossFadeScope(): CoroutineScope = CoroutineScope(Job() + Dispatchers.Main)