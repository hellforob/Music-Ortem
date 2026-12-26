package code.name.monkey.retromusic.service

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import code.name.monkey.appthemehelper.ThemeStore
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale

class OrtemEqualizerDialog : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val ctx = requireContext()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return MaterialAlertDialogBuilder(ctx)
                .setTitle("Music-Ortem Equalizer")
                .setMessage("Requires Android 9 or higher.")
                .setPositiveButton("Close", null)
                .create()
        }

        val eqManager = OrtemEqualizerManager.getInstance(ctx)
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val accentColor = ThemeStore.accentColor(ctx)

        val switchThumbTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.BLACK, Color.LTGRAY)
        )
        val switchTrackTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(accentColor, Color.DKGRAY)
        )

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        // Dynamic Punch (MBC + Limiter) switch
        val switchDynamicPunch = MaterialSwitch(ctx).apply {
            text = "Dynamic Punch (MBC + Limiter)"
            isChecked = eqManager.isDynamicPunchEnabled
            isEnabled = eqManager.isEnabled
            thumbTintList = switchThumbTint
            trackTintList = switchTrackTint
            setPadding(0, (4 * density).toInt(), 0, 0)
            setOnCheckedChangeListener { _, isChecked ->
                eqManager.isDynamicPunchEnabled = isChecked
            }
        }

        // Enable / Disable switch
        val switchEnable = MaterialSwitch(ctx).apply {
            text = "Enable Equalizer (32-bit Float)"
            isChecked = eqManager.isEnabled
            thumbTintList = switchThumbTint
            trackTintList = switchTrackTint
            setOnCheckedChangeListener { _, isChecked ->
                eqManager.isEnabled = isChecked
                switchDynamicPunch.isEnabled = isChecked
            }
        }

        root.addView(switchEnable)
        root.addView(switchDynamicPunch)

        // Loudness slider (0.0 dB to +10.0 dB -> protegido por el Limiter interno)
        val loudnessRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * density).toInt(), 0, (4 * density).toInt())
        }

        val loudnessLabel = TextView(ctx).apply {
            text = "Loudness"
            width = (92 * density).toInt()
        }

        val initialLoudnessMb = eqManager.loudnessGainMb
        val loudnessValLabel = TextView(ctx).apply {
            text = String.format(Locale.US, "+%.1f dB", initialLoudnessMb / 100f)
            width = (68 * density).toInt()
            gravity = Gravity.END
        }

        val loudnessSeekBar = SeekBar(ctx).apply {
            max = 100
            progress = initialLoudnessMb / 10
            progressTintList = ColorStateList.valueOf(accentColor)
            thumbTintList = ColorStateList.valueOf(accentColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val gainMb = progress * 10
                        eqManager.loudnessGainMb = gainMb
                        loudnessValLabel.text = String.format(Locale.US, "+%.1f dB", gainMb / 100f)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        loudnessRow.addView(loudnessLabel)
        loudnessRow.addView(loudnessSeekBar)
        loudnessRow.addView(loudnessValLabel)
        root.addView(loudnessRow)

        // Pre-Amp slider (-12.0 dB to 0.0 dB) con indicador visual (Auto)
        val preAmpRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * density).toInt(), 0, (8 * density).toInt())
        }

        val preAmpLabel = TextView(ctx).apply {
            text = if (eqManager.isAutoPreAmpEnabled) "Pre-Amp (Auto)" else "Pre-Amp"
            width = (92 * density).toInt()
            textSize = 13f
        }

        val initialPreAmp = eqManager.preAmpDb
        val preAmpValLabel = TextView(ctx).apply {
            text = String.format(Locale.US, "%.1f dB", initialPreAmp)
            width = (68 * density).toInt()
            gravity = Gravity.END
        }

        val preAmpSeekBar = SeekBar(ctx).apply {
            max = 120
            progress = ((initialPreAmp + 12f) * 10f).toInt()
            progressTintList = ColorStateList.valueOf(accentColor)
            thumbTintList = ColorStateList.valueOf(accentColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        eqManager.isAutoPreAmpEnabled = false
                        preAmpLabel.text = "Pre-Amp"
                        val db = (progress - 120) / 10f
                        eqManager.preAmpDb = db
                        preAmpValLabel.text = String.format(Locale.US, "%.1f dB", db)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        preAmpRow.addView(preAmpLabel)
        preAmpRow.addView(preAmpSeekBar)
        preAmpRow.addView(preAmpValLabel)
        root.addView(preAmpRow)

        val seekBars = mutableListOf<SeekBar>()
        val valueLabels = mutableListOf<TextView>()

        // Quick Presets + Custom User Slots
        val presets = linkedMapOf(
            "Flat" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Bass Boost" to floatArrayOf(5.5f, 4.5f, 3.0f, 1.0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Rock" to floatArrayOf(4.5f, 3.5f, 1.5f, -1.0f, -1.5f, 0.5f, 2.5f, 3.5f, 4.0f, 4.0f),
            "Pop" to floatArrayOf(2.0f, 3.0f, 1.5f, 0f, -1.0f, 1.5f, 2.5f, 2.0f, 1.5f, 2.0f),
            "Vocal" to floatArrayOf(-2.0f, -1.5f, -0.5f, 1.5f, 3.5f, 4.0f, 3.0f, 1.5f, 0f, -1.0f),
            "Treble" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.0f, 2.5f, 4.0f, 5.0f, 5.5f)
        )

        val presetScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, (8 * density).toInt(), 0, (12 * density).toInt())
        }
        val presetRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun applyGainsToUi(gains: FloatArray) {
            if (!switchEnable.isChecked) {
                switchEnable.isChecked = true
            }
            eqManager.isAutoPreAmpEnabled = true
            preAmpLabel.text = "Pre-Amp (Auto)"
            for (i in gains.indices) {
                eqManager.setBandGain(i, gains[i])
                if (i < seekBars.size) {
                    seekBars[i].progress = ((gains[i] + 15f) * 10f).toInt()
                    valueLabels[i].text = String.format(Locale.US, "%+.1f dB", gains[i])
                }
            }
            val autoDb = eqManager.recalculateAutoPreAmp()
            preAmpSeekBar.progress = ((autoDb + 12f) * 10f).toInt()
            preAmpValLabel.text = String.format(Locale.US, "%.1f dB", autoDb)
        }

        // Botones Custom 1 y Custom 2 (Tap = cargar, Long-press = guardar)
        for (slot in 1..2) {
            val customBtn = MaterialButton(
                ctx,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = if (eqManager.hasCustomPreset(slot)) "Custom $slot ★" else "Custom $slot"
                setTextColor(accentColor)
                setBackgroundColor(Color.parseColor("#18241E"))
                strokeColor = ColorStateList.valueOf(accentColor)
                strokeWidth = (1 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                setOnClickListener {
                    if (!eqManager.hasCustomPreset(slot)) {
                        Toast.makeText(ctx, "Hold button to save current EQ to Custom $slot", Toast.LENGTH_SHORT).show()
                    } else {
                        val savedGains = eqManager.loadCustomPreset(slot)
                        loudnessSeekBar.progress = eqManager.loudnessGainMb / 10
                        loudnessValLabel.text = String.format(Locale.US, "+%.1f dB", eqManager.loudnessGainMb / 100f)
                        applyGainsToUi(savedGains)
                    }
                }
                setOnLongClickListener {
                    eqManager.saveCustomPreset(slot)
                    text = "Custom $slot ★"
                    Toast.makeText(ctx, "Saved to Custom $slot", Toast.LENGTH_SHORT).show()
                    true
                }
            }
            presetRow.addView(customBtn)
        }

        // Botones de presets estándar
        for ((name, gains) in presets) {
            val btn = MaterialButton(
                ctx,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = name
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#1E1E1E"))
                strokeColor = ColorStateList.valueOf(Color.parseColor("#888888"))
                strokeWidth = (1 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                setOnClickListener {
                    applyGainsToUi(gains)
                }
            }
            presetRow.addView(btn)
        }
        presetScroll.addView(presetRow)
        root.addView(presetScroll)

        // 10 bands (-15.0 dB to +15.0 dB -> progress 0 to 300, center at 150)
        for (i in eqManager.bandFrequencies.indices) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
            }

            val freqLabel = TextView(ctx).apply {
                text = "${eqManager.bandLabels[i]} Hz"
                width = (56 * density).toInt()
            }

            val currentGain = eqManager.getBandGain(i)
            val valLabel = TextView(ctx).apply {
                text = String.format(Locale.US, "%+.1f dB", currentGain)
                width = (68 * density).toInt()
                gravity = Gravity.END
            }

            val seekBar = SeekBar(ctx).apply {
                max = 300
                progress = ((currentGain + 15f) * 10f).toInt()
                progressTintList = ColorStateList.valueOf(accentColor)
                thumbTintList = ColorStateList.valueOf(accentColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser) {
                            val db = (progress - 150) / 10f
                            eqManager.setBandGain(i, db)
                            valLabel.text = String.format(Locale.US, "%+.1f dB", db)
                            if (eqManager.isAutoPreAmpEnabled) {
                                preAmpLabel.text = "Pre-Amp (Auto)"
                                val autoDb = eqManager.preAmpDb
                                preAmpSeekBar.progress = ((autoDb + 12f) * 10f).toInt()
                                preAmpValLabel.text = String.format(Locale.US, "%.1f dB", autoDb)
                            }
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }

            seekBars.add(seekBar)
            valueLabels.add(valLabel)

            row.addView(freqLabel)
            row.addView(seekBar)
            row.addView(valLabel)
            root.addView(row)
        }

        val scrollView = ScrollView(ctx).apply {
            addView(root)
        }

        return MaterialAlertDialogBuilder(ctx)
            .setTitle("10-Band Equalizer")
            .setView(scrollView)
            .setNeutralButton("Reset (0 dB)", null)
            .setPositiveButton("Done", null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(Dialog.BUTTON_POSITIVE).setTextColor(accentColor)
                    getButton(Dialog.BUTTON_NEUTRAL).apply {
                        setTextColor(accentColor)
                        setOnClickListener {
                            eqManager.resetAll()
                            switchDynamicPunch.isChecked = true
                            preAmpLabel.text = "Pre-Amp (Auto)"
                            loudnessSeekBar.progress = 0
                            loudnessValLabel.text = "+0.0 dB"
                            preAmpSeekBar.progress = 120
                            preAmpValLabel.text = "0.0 dB"
                            for (i in seekBars.indices) {
                                seekBars[i].progress = 150
                                valueLabels[i].text = "+0.0 dB"
                            }
                        }
                    }
                }
            }
    }
}
