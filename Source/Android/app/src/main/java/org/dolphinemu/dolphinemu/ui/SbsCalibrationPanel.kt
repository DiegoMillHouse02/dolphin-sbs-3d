// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import org.dolphinemu.dolphinemu.R
import org.dolphinemu.dolphinemu.features.settings.model.BooleanSetting
import org.dolphinemu.dolphinemu.features.settings.model.FloatSetting
import org.dolphinemu.dolphinemu.features.settings.model.IntSetting
import org.dolphinemu.dolphinemu.features.settings.model.Settings
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact, translucent live 3D / Google Cardboard calibration HUD shown at the bottom of
 * EmulationActivity while the game stays running above it.
 */
class SbsCalibrationPanel(
    private val context: Context,
    private val settings: Settings,
    private val overlayView: SbsCalibrationOverlayView,
    private val onStereoModeOrOverlayChanged: () -> Unit,
    private val onCloseRequested: () -> Unit
) {
    val rootView: View

    private val syncCallbacks = mutableListOf<() -> Unit>()
    private var suppressListeners = false

    init {
        val outer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val bg = GradientDrawable().apply {
                setColor(Color.argb(210, 14, 18, 26))
                cornerRadii = floatArrayOf(
                    dp(16f), dp(16f), dp(16f), dp(16f),
                    0f, 0f, 0f, 0f
                )
                setStroke(dp(1f).toInt(), Color.argb(110, 0, 229, 255))
            }
            background = bg
            val padH = dp(14f).toInt()
            val padV = dp(10f).toInt()
            setPadding(padH, padV, padH, padV)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Top header bar: title + SBS toggle + optical grid toggle + close button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleView = TextView(context).apply {
            text = context.getString(R.string.sbs_cal_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(titleView)

        val sbsSwitch = createCompactSwitch(context.getString(R.string.sbs_cal_toggle_sbs)) { checked ->
            IntSetting.GFX_STEREO_MODE.setInt(settings, if (checked) 1 else 0)
            onStereoModeOrOverlayChanged()
        }
        syncCallbacks.add {
            sbsSwitch.isChecked = IntSetting.GFX_STEREO_MODE.int == 1
        }
        headerRow.addView(sbsSwitch)

        val gridSwitch = createCompactSwitch(context.getString(R.string.sbs_cal_toggle_grid)) { checked ->
            overlayView.visibility = if (checked) View.VISIBLE else View.GONE
            overlayView.invalidate()
        }
        syncCallbacks.add {
            gridSwitch.isChecked = overlayView.visibility == View.VISIBLE
        }
        headerRow.addView(gridSwitch)

        val closeBtn = createChipButton(context.getString(R.string.sbs_cal_close), accent = true) {
            hide()
            onCloseRequested()
        }
        headerRow.addView(closeBtn)
        card.addView(headerRow)

        // Presets row
        val presetsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6f).toInt()
                bottomMargin = dp(4f).toInt()
            }
        }
        val presetsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        presetsRow.addView(
            createChipButton(context.getString(R.string.sbs_cal_preset_cardboard)) {
                applyPreset(
                    sbs = true,
                    sep = 80f,
                    scaleX = 80f,
                    scaleY = 75f,
                    offsetX = 0f,
                    offsetY = 0f,
                    distortion = 18f,
                    fullSbs = false
                )
            }
        )
        presetsRow.addView(
            createChipButton(context.getString(R.string.sbs_cal_preset_flat)) {
                applyPreset(
                    sbs = true,
                    sep = 80f,
                    scaleX = 80f,
                    scaleY = 80f,
                    offsetX = 0f,
                    offsetY = 0f,
                    distortion = 0f,
                    fullSbs = false
                )
            }
        )
        presetsRow.addView(
            createChipButton(context.getString(R.string.sbs_cal_preset_fullsbs)) {
                applyPreset(
                    sbs = true,
                    sep = 100f,
                    scaleX = 100f,
                    scaleY = 100f,
                    offsetX = 0f,
                    offsetY = 0f,
                    distortion = 0f,
                    fullSbs = true
                )
            }
        )
        presetsRow.addView(
            createChipButton(context.getString(R.string.sbs_cal_preset_reset)) {
                applyPreset(
                    sbs = IntSetting.GFX_STEREO_MODE.int == 1,
                    sep = 100f,
                    scaleX = 100f,
                    scaleY = 100f,
                    offsetX = 0f,
                    offsetY = 0f,
                    distortion = 0f,
                    fullSbs = false
                )
            }
        )
        presetsScroll.addView(presetsRow)
        card.addView(presetsScroll)

        // Scrollable sliders area (capped height so upper half of game stays clearly visible)
        val maxSlidersHeight = (context.resources.displayMetrics.heightPixels * 0.34f).toInt()
            .coerceAtLeast(dp(150f).toInt())
        val slidersScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxSlidersHeight
            )
        }
        val slidersContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_sbs_separation),
                setting = FloatSetting.GFX_STEREO_SBS_SEPARATION,
                min = 40f,
                max = 110f,
                step = 1f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_sbs_scale_x),
                setting = FloatSetting.GFX_STEREO_SBS_SCALE_X,
                min = 40f,
                max = 130f,
                step = 1f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_sbs_scale_y),
                setting = FloatSetting.GFX_STEREO_SBS_SCALE_Y,
                min = 40f,
                max = 130f,
                step = 1f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_sbs_offset_x),
                setting = FloatSetting.GFX_STEREO_SBS_OFFSET_X,
                min = -15f,
                max = 15f,
                step = 0.5f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_sbs_offset_y),
                setting = FloatSetting.GFX_STEREO_SBS_OFFSET_Y,
                min = -15f,
                max = 15f,
                step = 0.5f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_lens_distortion),
                setting = FloatSetting.GFX_STEREO_LENS_DISTORTION,
                min = 0f,
                max = 50f,
                step = 1f,
                unit = "%"
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_depth),
                setting = FloatSetting.GFX_STEREO_DEPTH,
                min = 0f,
                max = 100f,
                step = 1f,
                unit = ""
            )
        )
        slidersContainer.addView(
            createFloatSliderRow(
                label = context.getString(R.string.stereoscopy_convergence),
                setting = FloatSetting.GFX_STEREO_CONVERGENCE,
                min = 0f,
                max = 200f,
                step = 1f,
                unit = ""
            )
        )

        // Bottom switches row inside scroll area
        val switchesRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6f).toInt(), 0, dp(4f).toInt())
        }

        val monoSwitch = createCompactSwitch(context.getString(R.string.sbs_cal_toggle_mono_shadows)) { checked ->
            BooleanSetting.GFX_STEREO_EFB_MONO_DEPTH.setBoolean(settings, checked)
        }
        syncCallbacks.add {
            monoSwitch.isChecked = BooleanSetting.GFX_STEREO_EFB_MONO_DEPTH.boolean
        }
        switchesRow.addView(monoSwitch)

        val swapSwitch = createCompactSwitch(context.getString(R.string.sbs_cal_toggle_swap)) { checked ->
            BooleanSetting.GFX_STEREO_SWAP_EYES.setBoolean(settings, checked)
        }
        syncCallbacks.add {
            swapSwitch.isChecked = BooleanSetting.GFX_STEREO_SWAP_EYES.boolean
        }
        switchesRow.addView(swapSwitch)

        val fullSbsSwitch = createCompactSwitch(context.getString(R.string.sbs_cal_preset_fullsbs)) { checked ->
            BooleanSetting.GFX_STEREO_PER_EYE_RESOLUTION_FULL.setBoolean(settings, checked)
        }
        syncCallbacks.add {
            fullSbsSwitch.isChecked = BooleanSetting.GFX_STEREO_PER_EYE_RESOLUTION_FULL.boolean
        }
        switchesRow.addView(fullSbsSwitch)

        slidersContainer.addView(switchesRow)
        slidersScroll.addView(slidersContainer)
        card.addView(slidersScroll)

        outer.addView(card)
        rootView = outer
    }

    val isVisible: Boolean
        get() = rootView.visibility == View.VISIBLE

    fun show() {
        syncFromSettings()
        rootView.visibility = View.VISIBLE
        overlayView.invalidate()
    }

    fun hide() {
        rootView.visibility = View.GONE
        overlayView.visibility = View.GONE
        settings.saveSettings()
    }

    private fun syncFromSettings() {
        suppressListeners = true
        for (callback in syncCallbacks) {
            callback()
        }
        suppressListeners = false
        overlayView.invalidate()
    }

    private fun applyPreset(
        sbs: Boolean,
        sep: Float,
        scaleX: Float,
        scaleY: Float,
        offsetX: Float,
        offsetY: Float,
        distortion: Float,
        fullSbs: Boolean
    ) {
        IntSetting.GFX_STEREO_MODE.setInt(settings, if (sbs) 1 else 0)
        FloatSetting.GFX_STEREO_SBS_SEPARATION.setFloat(settings, sep)
        FloatSetting.GFX_STEREO_SBS_SCALE_X.setFloat(settings, scaleX)
        FloatSetting.GFX_STEREO_SBS_SCALE_Y.setFloat(settings, scaleY)
        FloatSetting.GFX_STEREO_SBS_OFFSET_X.setFloat(settings, offsetX)
        FloatSetting.GFX_STEREO_SBS_OFFSET_Y.setFloat(settings, offsetY)
        FloatSetting.GFX_STEREO_LENS_DISTORTION.setFloat(settings, distortion)
        BooleanSetting.GFX_STEREO_PER_EYE_RESOLUTION_FULL.setBoolean(settings, fullSbs)
        onStereoModeOrOverlayChanged()
        syncFromSettings()
    }

    private fun createFloatSliderRow(
        label: String,
        setting: FloatSetting,
        min: Float,
        max: Float,
        step: Float,
        unit: String
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3f).toInt(), 0, dp(3f).toInt())
        }

        val labelView = TextView(context).apply {
            text = label
            setTextColor(Color.argb(230, 235, 240, 250))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(dp(145f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val valueView = TextView(context).apply {
            setTextColor(Color.rgb(0, 229, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(dp(56f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val steps = ((max - min) / step).roundToInt()
        val formatValue: (Float) -> String = { v ->
            if (step < 1f) {
                String.format(Locale.US, "%.1f%s", v, unit)
            } else {
                String.format(Locale.US, "%.0f%s", v, unit)
            }
        }

        val seekBar = SeekBar(context).apply {
            this.max = steps
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = min + progress * step
                    valueView.text = formatValue(value)
                    if (!suppressListeners && fromUser) {
                        setting.setFloat(settings, value)
                        overlayView.invalidate()
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        syncCallbacks.add {
            val current = setting.float.coerceIn(min, max)
            seekBar.progress = ((current - min) / step).roundToInt().coerceIn(0, steps)
            valueView.text = formatValue(current)
        }

        row.addView(labelView)
        row.addView(seekBar)
        row.addView(valueView)
        return row
    }

    private fun createCompactSwitch(label: String, onChanged: (Boolean) -> Unit): Switch {
        return Switch(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(6f).toInt(), 0, dp(8f).toInt(), 0)
            setOnCheckedChangeListener { _, isChecked ->
                if (!suppressListeners) {
                    onChanged(isChecked)
                }
            }
        }
    }

    private fun createChipButton(
        label: String,
        accent: Boolean = false,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(if (accent) Color.BLACK else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minHeight = dp(32f).toInt()
            minimumHeight = dp(32f).toInt()
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10f).toInt(), dp(4f).toInt(), dp(10f).toInt(), dp(4f).toInt())
            background = GradientDrawable().apply {
                setColor(if (accent) Color.rgb(0, 229, 255) else Color.argb(180, 42, 52, 70))
                cornerRadius = dp(10f)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(8f).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)
}
