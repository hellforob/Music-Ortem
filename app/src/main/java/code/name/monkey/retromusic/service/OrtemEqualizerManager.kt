package code.name.monkey.retromusic.service

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.annotation.RequiresApi
import code.name.monkey.retromusic.util.logE

@RequiresApi(Build.VERSION_CODES.P)
class OrtemEqualizerManager private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("ortem_eq_prefs", Context.MODE_PRIVATE)
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var currentSessionId: Int = 0

    val bandFrequencies = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    val bandLabels = arrayOf(
        "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
    )

    private val bandGains = FloatArray(10) { index ->
        prefs.getFloat("band_$index", 0f)
    }

    var isEnabled: Boolean
        get() = prefs.getBoolean("eq_enabled", false)
        set(value) {
            prefs.edit().putBoolean("eq_enabled", value).apply()
            applyEnabledState(value)
        }

    fun getBandGain(index: Int): Float = if (index in 0..9) bandGains[index] else 0f

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (currentSessionId == audioSessionId && dynamicsProcessing != null) {
            applyEnabledState(isEnabled)
            return
        }

        release()
        currentSessionId = audioSessionId

        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true,
                10,
                false,
                0,
                false,
                0,
                true
            ).build()

            for (i in bandFrequencies.indices) {
                val band = DynamicsProcessing.EqBand(true, bandFrequencies[i], bandGains[i])
                config.setPreEqBandAllChannelsTo(i, band)
            }

            val limiter = DynamicsProcessing.Limiter(
                true,
                true,
                0,
                1.0f,
                60.0f,
                4.0f,
                -0.5f,
                0.0f
            )
            config.setLimiterAllChannelsTo(limiter)

            dynamicsProcessing = DynamicsProcessing(0, audioSessionId, config).apply {
                this.enabled = isEnabled
            }
        } catch (e: Exception) {
            logE("Error iniciando DynamicsProcessing: ${e.message}")
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0..9) return
        val clampedGain = gainDb.coerceIn(-15f, 15f)
        bandGains[bandIndex] = clampedGain
        prefs.edit().putFloat("band_$bandIndex", clampedGain).apply()

        try {
            val band = DynamicsProcessing.EqBand(true, bandFrequencies[bandIndex], clampedGain)
            dynamicsProcessing?.setPreEqBandAllChannelsTo(bandIndex, band)
        } catch (e: Exception) {
            logE("Error ajustando banda $bandIndex: ${e.message}")
        }
    }

    fun resetAll() {
        for (i in 0..9) {
            setBandGain(i, 0f)
        }
    }

    private fun applyEnabledState(enabled: Boolean) {
        try {
            dynamicsProcessing?.enabled = enabled
        } catch (e: Exception) {
            logE("Error cambiando estado del ecualizador: ${e.message}")
        }
    }

    fun release() {
        try {
            dynamicsProcessing?.release()
        } catch (_: Exception) {
        } finally {
            dynamicsProcessing = null
            currentSessionId = 0
        }
    }

    companion object {
        @Volatile
        private var instance: OrtemEqualizerManager? = null

        fun getInstance(context: Context): OrtemEqualizerManager {
            return instance ?: synchronized(this) {
                instance ?: OrtemEqualizerManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
