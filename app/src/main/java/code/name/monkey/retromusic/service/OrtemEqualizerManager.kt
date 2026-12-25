package code.name.monkey.retromusic.service

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import androidx.annotation.RequiresApi
import code.name.monkey.retromusic.util.logE

@RequiresApi(Build.VERSION_CODES.P)
class OrtemEqualizerManager private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("ortem_eq_prefs", Context.MODE_PRIVATE)
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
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

    var loudnessGainMb: Int
        get() = prefs.getInt("loudness_gain_mb", 300) // Por defecto +3.0 dB (300 mB)
        set(value) {
            val clamped = value.coerceIn(0, 1000) // Rango seguro: 0 dB a +10.0 dB (0 a 1000 mB)
            prefs.edit().putInt("loudness_gain_mb", clamped).apply()
            try {
                loudnessEnhancer?.setTargetGain(clamped)
                loudnessEnhancer?.enabled = isEnabled && clamped > 0
            } catch (e: Exception) {
                logE("Error ajustando LoudnessEnhancer: ${e.message}")
            }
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
                2,     // channelCount (estéreo)
                true,  // preEqInUse
                10,    // preEqBandCount (10 bandas actuales)
                true,  // mbcInUse -> Compresor Multibanda activado
                4,     // mbcBandCount (4 bandas de frecuencia)
                false, // postEqInUse
                0,     // postEqBandCount
                true   // limiterInUse -> Limitador maestro activado
            ).build()

            for (i in bandFrequencies.indices) {
                val band = DynamicsProcessing.EqBand(true, bandFrequencies[i], bandGains[i])
                config.setPreEqBandAllChannelsTo(i, band)
            }

            val mbc = DynamicsProcessing.Mbc(true, true, 4).apply {
                // Banda 0: Sub-graves (hasta 120 Hz) -> pegada profunda sin emborronar
                setBand(0, DynamicsProcessing.MbcBand(true, 120f, 15f, 120f, 2.0f, -18f, 6f, -35f, 1.0f, 0f, 1.5f))
                // Banda 1: Graves y medios bajos (120 Hz - 800 Hz) -> calidez controlada
                setBand(1, DynamicsProcessing.MbcBand(true, 800f, 20f, 100f, 1.5f, -16f, 6f, -35f, 1.0f, 0f, 0.5f))
                // Banda 2: Medios y voces (800 Hz - 4500 Hz) -> presencia y claridad
                setBand(2, DynamicsProcessing.MbcBand(true, 4500f, 10f, 80f, 1.6f, -15f, 4f, -35f, 1.0f, 0f, 1.0f))
                // Banda 3: Agudos y aire (4500 Hz - 20000 Hz) -> detalle fino sin sibilancia
                setBand(3, DynamicsProcessing.MbcBand(true, 20000f, 5f, 60f, 1.8f, -18f, 4f, -35f, 1.0f, 0f, 1.5f))
            }
            config.setMbcAllChannelsTo(mbc)

            val limiter = DynamicsProcessing.Limiter(
                true,
                true,
                0,
                1.5f,
                90.0f,
                10.0f,
                -0.8f,
                0.0f
            )
            config.setLimiterAllChannelsTo(limiter)

            dynamicsProcessing = DynamicsProcessing(0, audioSessionId, config).apply {
                this.enabled = isEnabled
            }
        } catch (e: Exception) {
            logE("Error starting DynamicsProcessing: ${e.message}")
        }

        try {
            val gainMb = loudnessGainMb
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(gainMb)
                this.enabled = isEnabled && gainMb > 0
            }
        } catch (e: Exception) {
            logE("Error starting LoudnessEnhancer: ${e.message}")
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
            logE("Band setting error $bandIndex: ${e.message}")
        }
    }

    fun resetAll() {
        loudnessGainMb = 0
        for (i in 0..9) {
            setBandGain(i, 0f)
        }
    }

    private fun applyEnabledState(enabled: Boolean) {
        try {
            dynamicsProcessing?.enabled = enabled
        } catch (e: Exception) {
            logE("Equalizer state error: ${e.message}")
        }
        try {
            loudnessEnhancer?.enabled = enabled && loudnessGainMb > 0
        } catch (e: Exception) {
            logE("LoudnessEnhancer state error: ${e.message}")
        }
    }

    fun release() {
        try {
            dynamicsProcessing?.release()
        } catch (_: Exception) {
        } finally {
            dynamicsProcessing = null
        }

        try {
            loudnessEnhancer?.release()
        } catch (_: Exception) {
        } finally {
            loudnessEnhancer = null
        }

        currentSessionId = 0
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
