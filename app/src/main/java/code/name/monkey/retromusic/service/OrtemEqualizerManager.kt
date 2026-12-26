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

    var onEqStateChangedListener: ((Boolean) -> Unit)? = null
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
            onEqStateChangedListener?.invoke(value)
        }

    var isDynamicPunchEnabled: Boolean
        get() = prefs.getBoolean("dynamic_punch_enabled", true)
        set(value) {
            prefs.edit().putBoolean("dynamic_punch_enabled", value).apply()
            applyDynamicsChain()
        }

    // Loudness integrado dentro de DynamicsProcessing (0 mB a 1000 mB -> 0.0 dB a +10.0 dB)
    var loudnessGainMb: Int
        get() = prefs.getInt("loudness_gain_mb", 300) // Por defecto +3.0 dB (300 mB)
        set(value) {
            val clamped = value.coerceIn(0, 1000)
            prefs.edit().putInt("loudness_gain_mb", clamped).apply()
            applyDynamicsChain()
        }

    var preAmpDb: Float
        get() = prefs.getFloat("preamp_db", 0f)
        set(value) {
            val clamped = value.coerceIn(-12f, 0f)
            prefs.edit().putFloat("preamp_db", clamped).apply()
            applyPreAmp(clamped)
        }

    var isAutoPreAmpEnabled: Boolean
        get() = prefs.getBoolean("auto_preamp_enabled", true)
        set(value) {
            prefs.edit().putBoolean("auto_preamp_enabled", value).apply()
            if (value) recalculateAutoPreAmp()
        }

    fun getBandGain(index: Int): Float = if (index in 0..9) bandGains[index] else 0f

    // --- Gestión de Presets Personalizados (Custom 1 y Custom 2) ---
    fun saveCustomPreset(slot: Int) {
        val editor = prefs.edit()
        for (i in 0..9) {
            editor.putFloat("custom_${slot}_band_$i", bandGains[i])
        }
        editor.putInt("custom_${slot}_loudness", loudnessGainMb)
        editor.putBoolean("custom_${slot}_saved", true)
        editor.apply()
    }

    fun hasCustomPreset(slot: Int): Boolean = prefs.getBoolean("custom_${slot}_saved", false)

    fun loadCustomPreset(slot: Int): FloatArray {
        val gains = FloatArray(10) { i ->
            prefs.getFloat("custom_${slot}_band_$i", 0f)
        }
        loudnessGainMb = prefs.getInt("custom_${slot}_loudness", 0)
        for (i in 0..9) {
            setBandGain(i, gains[i])
        }
        return gains
    }

    // --- Construcción de etapas DSP ---
    private fun buildMbc(enabled: Boolean): DynamicsProcessing.Mbc {
        return DynamicsProcessing.Mbc(true, enabled, 4).apply {
            // Banda 0: Sub-graves (hasta 120 Hz) -> pegada profunda sin emborronar
            setBand(0, DynamicsProcessing.MbcBand(enabled, 120f, 15f, 120f, 2.0f, -18f, 6f, -35f, 1.0f, 0f, 1.5f))
            // Banda 1: Graves y medios bajos (120 Hz - 800 Hz) -> calidez controlada
            setBand(1, DynamicsProcessing.MbcBand(enabled, 800f, 20f, 100f, 1.5f, -16f, 6f, -35f, 1.0f, 0f, 0.5f))
            // Banda 2: Medios y voces (800 Hz - 4500 Hz) -> presencia y claridad
            setBand(2, DynamicsProcessing.MbcBand(enabled, 4500f, 10f, 80f, 1.6f, -15f, 4f, -35f, 1.0f, 0f, 1.0f))
            // Banda 3: Agudos y aire (4500 Hz - 20000 Hz) -> detalle fino sin sibilancia
            setBand(3, DynamicsProcessing.MbcBand(enabled, 20000f, 5f, 60f, 1.8f, -18f, 4f, -35f, 1.0f, 0f, 1.5f))
        }
    }

    /**
     * El Limitador aplica el Loudness (inputGain interno del limitador) ANTES del techo (-0.8 dB),
     * garantizando que subir el Loudness nunca sature la salida del DAC.
     */
    private fun buildLimiter(): DynamicsProcessing.Limiter {
        val loudnessDb = loudnessGainMb / 100f
        // El limitador actúa si Dynamic Punch está activo O si hay ganancia extra de Loudness que proteger
        val limiterActive = isDynamicPunchEnabled || loudnessDb > 0f
        return DynamicsProcessing.Limiter(
            true,
            limiterActive,
            0,
            1.5f,       // attackTime (ms)
            90.0f,      // releaseTime (ms)
            10.0f,      // ratio (10:1 brickwall suave)
            -0.8f,      // threshold (-0.8 dB True Peak ceiling)
            loudnessDb  // postGain (aplica el boost de Loudness protegido por el threshold)
        )
    }

    private fun applyDynamicsChain() {
        try {
            dynamicsProcessing?.let { dp ->
                dp.setMbcAllChannelsTo(buildMbc(isDynamicPunchEnabled))
                dp.setLimiterAllChannelsTo(buildLimiter())
            }
        } catch (e: Exception) {
            logE("Error actualizando cadena DSP (MBC + Limiter/Loudness): ${e.message}")
        }
    }

    private fun applyPreAmp(db: Float) {
        try {
            dynamicsProcessing?.setInputGainAllChannelsTo(db)
        } catch (e: Exception) {
            logE("Error ajustando Pre-Amp (inputGain): ${e.message}")
        }
    }

    /**
     * Calcula la atenuación previa teniendo en cuenta tanto el pico máximo como
     * el solapamiento acústico entre bandas adyacentes en positivo.
     */
    fun recalculateAutoPreAmp(): Float {
        if (!isAutoPreAmpEnabled) return preAmpDb
        val maxBoost = bandGains.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        if (maxBoost <= 0f) {
            preAmpDb = 0f
            return 0f
        }

        // Calcula compensación por suma de bandas adyacentes (hasta -1.5 dB extra)
        var adjacentPenalty = 0f
        for (i in 0 until bandGains.size - 1) {
            if (bandGains[i] > 1.5f && bandGains[i + 1] > 1.5f) {
                adjacentPenalty += 0.5f
            }
        }
        adjacentPenalty = adjacentPenalty.coerceAtMost(1.5f)

        val targetPreAmp = (-(maxBoost + adjacentPenalty)).coerceIn(-12f, 0f)
        preAmpDb = targetPreAmp
        return targetPreAmp
    }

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
                10,    // preEqBandCount
                true,  // mbcInUse
                4,     // mbcBandCount
                false, // postEqInUse
                0,     // postEqBandCount
                true   // limiterInUse
            ).build()

            config.setInputGainAllChannelsTo(preAmpDb)

            for (i in bandFrequencies.indices) {
                val band = DynamicsProcessing.EqBand(true, bandFrequencies[i], bandGains[i])
                config.setPreEqBandAllChannelsTo(i, band)
            }

            config.setMbcAllChannelsTo(buildMbc(isDynamicPunchEnabled))
            config.setLimiterAllChannelsTo(buildLimiter())

            dynamicsProcessing = DynamicsProcessing(0, audioSessionId, config).apply {
                this.enabled = isEnabled
            }
        } catch (e: Exception) {
            logE("Error starting DynamicsProcessing: ${e.message}")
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
            if (isAutoPreAmpEnabled) {
                recalculateAutoPreAmp()
            }
        } catch (e: Exception) {
            logE("Band setting error $bandIndex: ${e.message}")
        }
    }

    fun resetAll() {
        loudnessGainMb = 0
        isDynamicPunchEnabled = true
        isAutoPreAmpEnabled = true
        for (i in 0..9) {
            setBandGain(i, 0f)
        }
        preAmpDb = 0f
    }

    private fun applyEnabledState(enabled: Boolean) {
        try {
            dynamicsProcessing?.enabled = enabled
        } catch (e: Exception) {
            logE("Equalizer state error: ${e.message}")
        }
    }

    fun release() {
        try {
            dynamicsProcessing?.release()
        } catch (_: Exception) {
        } finally {
            dynamicsProcessing = null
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
