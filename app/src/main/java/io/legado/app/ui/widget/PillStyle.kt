package io.legado.app.ui.widget

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.RadioButton
import android.widget.TextView
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.utils.ColorUtils
import kotlin.math.roundToInt

/**
 * Material 3 风格的圆润胶囊按钮外观工具：无硬方框、文字居中、选中实心柔和胶囊。
 */
object PillStyle {

    private fun dp(view: android.view.View, v: Int): Int =
        (v * view.resources.displayMetrics.density).roundToInt()

    fun softBackgroundColor(view: android.view.View): Int {
        val bg = view.context.bottomBackground
        val isLight = ColorUtils.isColorLight(bg)
        return if (isLight) Color.argb(18, 0, 0, 0) else Color.argb(36, 255, 255, 255)
    }

    fun panelBackground(view: android.view.View): GradientDrawable {
        val bg = view.context.bottomBackground
        val isLight = ColorUtils.isColorLight(bg)
        val fill = if (isLight) Color.argb(13, 0, 0, 0) else Color.argb(24, 255, 255, 255)
        return roundRect(fill, dp(view, 16))
    }

    private fun onAccentColor(accent: Int): Int {
        return if (ColorUtils.isColorLight(accent)) Color.rgb(28, 28, 28) else Color.WHITE
    }

    private fun textPrimary(view: android.view.View): Int {
        val isLight = ColorUtils.isColorLight(view.context.bottomBackground)
        return view.context.getPrimaryTextColor(isLight)
    }

    fun roundRect(color: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radiusPx.toFloat()
        }
    }

    fun circle(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    fun ring(color: Int, strokeWidthPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(strokeWidthPx, color)
        }
    }

    /** 圆角单选胶囊（RadioButton 去默认圆圈按钮） */
    fun applyRadio(
        radio: RadioButton,
        selected: Boolean,
        minWidthDp: Int = 64,
        padHDp: Int = 16,
        padVDp: Int = 9,
        fontSp: Float = 13f
    ) {
        val accent = radio.context.accentColor
        radio.buttonDrawable = null
        radio.minWidth = dp(radio, minWidthDp)
        radio.minimumWidth = dp(radio, minWidthDp)
        radio.setPadding(dp(radio, padHDp), dp(radio, padVDp), dp(radio, padHDp), dp(radio, padVDp))
        radio.gravity = Gravity.CENTER
        radio.textSize = fontSp
        radio.background = if (selected) {
            roundRect(accent, dp(radio, 20))
        } else {
            roundRect(softBackgroundColor(radio), dp(radio, 20))
        }
        radio.setTextColor(if (selected) onAccentColor(accent) else textPrimary(radio))
    }

    /** 刷新整组 RadioGroup 里所有胶囊的选中/未选中外观 */
    fun refreshGroup(group: android.widget.RadioGroup, minWidthDp: Int = 64, padHDp: Int = 16) {
        for (i in 0 until group.childCount) {
            (group.getChildAt(i) as? RadioButton)?.let { applyRadio(it, it.isChecked, minWidthDp, padHDp) }
        }
    }

    /**
     * 通用胶囊网格选择视图（包在 ScrollView 中防选项过多超屏）。
     * 列数按最长文字自适应（≤4 字 3 列，5~8 字 2 列），也可通过 columns 指定。
     */
    fun buildSelectorGrid(
        context: android.content.Context,
        labels: List<String>,
        selectedIndex: Int = -1,
        columns: Int = 0,
        onPick: (index: Int) -> Unit
    ): android.view.View {
        val maxLen = labels.maxOfOrNull { it.length } ?: 1
        val cols = when {
            columns > 0 -> columns
            maxLen <= 4 -> 3
            else -> 2
        }
        val fontSp = if (maxLen <= 4) 13f else 12f
        var current = selectedIndex
        val chips = mutableListOf<TextView>()
        val grid = android.widget.GridLayout(context).apply {
            columnCount = cols
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(this, 12), dp(this, 6), dp(this, 12), dp(this, 10))
        }
        labels.forEachIndexed { i, label ->
            val tv = TextView(context).apply {
                text = label
                maxLines = 1
                isSingleLine = true
            }
            val lp = android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
            ).apply {
                width = 0
                height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                setMargins(dp(grid, 4), dp(grid, 4), dp(grid, 4), dp(grid, 4))
            }
            grid.addView(tv, lp)
            chips.add(tv)
            tv.setOnClickListener {
                current = i
                chips.forEachIndexed { idx, chip ->
                    applyChip(chip, idx == current, minWidthDp = 0, padHDp = 6, padVDp = 10, fontSp = fontSp)
                }
                onPick(i)
            }
        }
        chips.forEachIndexed { idx, chip ->
            applyChip(chip, idx == current, minWidthDp = 0, padHDp = 6, padVDp = 10, fontSp = fontSp)
        }
        return android.widget.ScrollView(context).apply {
            isFillViewport = true
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(grid)
        }
    }

    /** 可点击文字胶囊（Chip 样式） */
    fun applyChip(
        chip: TextView,
        selected: Boolean,
        minWidthDp: Int = 56,
        padHDp: Int = 14,
        padVDp: Int = 7,
        fontSp: Float = 13f
    ) {
        val accent = chip.context.accentColor
        chip.minWidth = dp(chip, minWidthDp)
        chip.minimumWidth = dp(chip, minWidthDp)
        chip.setPadding(dp(chip, padHDp), dp(chip, padVDp), dp(chip, padHDp), dp(chip, padVDp))
        chip.gravity = Gravity.CENTER
        chip.textSize = fontSp
        chip.background = if (selected) {
            roundRect(accent, dp(chip, 18))
        } else {
            roundRect(softBackgroundColor(chip), dp(chip, 18))
        }
        chip.setTextColor(if (selected) onAccentColor(accent) else textPrimary(chip))
    }
}
