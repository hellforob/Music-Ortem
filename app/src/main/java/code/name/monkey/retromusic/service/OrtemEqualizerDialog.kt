package code.name.monkey.retromusic.service

import android.app.Dialog
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.fragment.app.DialogFragment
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

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        // Enable / Disable switch
        val switchEnable = MaterialSwitch(ctx).apply {
            text = "Enable Equalizer (32-bit Float)"
            isChecked = eqManager.isEnabled
            setOnCheckedChangeListener { _, isChecked ->
                eqManager.isEnabled = isChecked
            }
        }
        root.addView(switchEnable)

        // Loudness Enhancer slider (0 mB to 1000 mB -> 0.0 dB to +10.0 dB)
        val loudnessRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * density).toInt(), 0, (4 * density).toInt())
        }

        val loudnessLabel = TextView(ctx).apply {
            text = "Loudness"
            width = (68 * density).toInt()
        }

        val initialLoudnessMb = eqManager.loudnessGainMb
        val loudnessValLabel = TextView(ctx).apply {
            text = String.format(Locale.US, "+%.1f dB", initialLoudnessMb / 100f)
            width = (68 * density).toInt()
            gravity = Gravity.END
        }

        val loudnessSeekBar = SeekBar(ctx).apply {
            max = 100 // 0 to 100 -> 0.0 dB to +10.0 dB (step 0.1 dB = 10 mB)
            progress = initialLoudnessMb / 10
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

        val seekBars = mutableListOf<SeekBar>()
        val valueLabels = mutableListOf<TextView>()

        // Quick Presets (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz)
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

        for ((name, gains) in presets) {
            val btn = com.google.android.material.button.MaterialButton(
                ctx,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = name
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(android.graphics.Color.parseColor("#1E1E1E"))
                strokeColor = android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#888888")
                )
                strokeWidth = (1 * density).toInt()
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                layoutParams = lp
                setOnClickListener {
                    if (!switchEnable.isChecked) {
                        switchEnable.isChecked = true
                    }
                    for (i in gains.indices) {
                        eqManager.setBandGain(i, gains[i])
                        if (i < seekBars.size) {
                            seekBars[i].progress = ((gains[i] + 15f) * 10f).toInt()
                            valueLabels[i].text = String.format(Locale.US, "%+.1f dB", gains[i])
                        }
                    }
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
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser) {
                            val db = (progress - 150) / 10f
                            eqManager.setBandGain(i, db)
                            valLabel.text = String.format(Locale.US, "%+.1f dB", db)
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
                    getButton(Dialog.BUTTON_NEUTRAL).setOnClickListener {
                        eqManager.resetAll()
                        loudnessSeekBar.progress = 0
                        loudnessValLabel.text = "+0.0 dB"
                        for (i in seekBars.indices) {
                            seekBars[i].progress = 150
                            valueLabels[i].text = "+0.0 dB"
                        }
                    }
                }
            }
    }
}

