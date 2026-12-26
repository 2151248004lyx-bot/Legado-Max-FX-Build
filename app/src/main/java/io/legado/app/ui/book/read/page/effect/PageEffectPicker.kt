package io.legado.app.ui.book.read.page.effect

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import io.legado.app.R
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.theme.accentColor
import io.legado.app.ui.widget.PillStyle
import io.legado.app.utils.dpToPx

/** 统一的特效选择弹窗：14 个特效 4 列胶囊网格一次摆全，下方彩虹球与纯色球挑颜色 */
object PageEffectPicker {

    private val EFFECT_COLORS = listOf(
        0xFF1B1B1F.toInt(),
        0xFFB4402C.toInt(),
        0xFFA33B4E.toInt(),
        0xFFC98B91.toInt(),
        0xFFD9843B.toInt(),
        0xFFB08A3E.toInt(),
        0xFF3F6B52.toInt(),
        0xFF7A9364.toInt(),
        0xFF2F7E8C.toInt(),
        0xFF2C5F8A.toInt(),
        0xFF26344F.toInt(),
        0xFF6B4E71.toInt(),
        0xFF7A5C43.toInt(),
        0xFF6E6A65.toInt(),
        0xFFCFD8DC.toInt(),
        0xFFE8E4DA.toInt(),
    )

    fun show(context: Context, onChanged: (() -> Unit)? = null) {
        val root = LinearLayout(context)
        val view = android.view.LayoutInflater.from(context)
            .inflate(R.layout.dialog_page_effect_picker, root, false)
        val gridSlot = view.findViewById<LinearLayout>(R.id.ll_effect_grid_slot)
        val gridDots = view.findViewById<GridLayout>(R.id.grid_effect_dots)
        var dialogRef: AlertDialog? = null

        val labels = PageEffects.names.mapIndexed { i, n -> if (i == 0) "平切" else n }
        val curIndex = ReadBookConfig.pageEffect.coerceIn(0, labels.lastIndex)
        val gridView = PillStyle.buildSelectorGrid(
            context = context,
            labels = labels,
            selectedIndex = curIndex,
            columns = 4
        ) { index ->
            ReadBookConfig.pageEffect = index
            ReadBookConfig.save()
            onChanged?.invoke()
            dialogRef?.dismiss()
        }
        gridSlot.addView(
            gridView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        gridDots.columnCount = 6
        val dotValues = listOf(PageEffects.RAINBOW_COLOR) + EFFECT_COLORS
        val dotContainers = mutableListOf<View>()
        val ringPx = (2.5f * context.resources.displayMetrics.density).toInt().coerceAtLeast(2)
        fun refreshRings() {
            val curColor = ReadBookConfig.pageEffectColor
            val accent = context.accentColor
            dotContainers.forEachIndexed { i, v ->
                v.background = if (dotValues[i] == curColor) {
                    PillStyle.ring(accent, ringPx)
                } else null
            }
        }

        Thread {
            try {
                GpuPageEffect.prewarmAll(PageEffects.all)
            } catch (_: Throwable) {
            }
        }.start()

        gridDots.removeAllViews()
        for ((idx, color) in dotValues.withIndex()) {
            val container = FrameLayout(context)
            val glp = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply {
                width = 0
                height = 40.dpToPx()
                setMargins(3.dpToPx(), 4.dpToPx(), 3.dpToPx(), 4.dpToPx())
            }
            val dot = View(context).apply {
                background = if (color == PageEffects.RAINBOW_COLOR) {
                    // 五颜六色渐变圆球
                    android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        intArrayOf(
                            0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(),
                            0xFF43A047.toInt(), 0xFF1E88E5.toInt(), 0xFF8E24AA.toInt()
                        )
                    ).apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setSize(26.dpToPx(), 26.dpToPx())
                    }
                } else {
                    PillStyle.circle(color)
                }
                layoutParams = FrameLayout.LayoutParams(26.dpToPx(), 26.dpToPx(), Gravity.CENTER)
            }
            container.addView(dot)
            container.setOnClickListener {
                ReadBookConfig.pageEffectColor = color
                ReadBookConfig.save()
                refreshRings()
                onChanged?.invoke()
            }
            gridDots.addView(container, glp)
            dotContainers.add(container)
        }
        refreshRings()

        val dlg = AlertDialog.Builder(context)
            .setTitle(R.string.page_anim_effect)
            .setView(view)
            .create()
        dialogRef = dlg
        dlg.setCanceledOnTouchOutside(true)
        dlg.setCanceledOnTouchOutside(true)
        dlg.show()
    }


}
