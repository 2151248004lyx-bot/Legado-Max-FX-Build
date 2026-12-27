package io.legado.app.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import kotlin.math.roundToInt

/**
 * 夜幕极光 MD3 全局皮肤工具：
 * 深紫蓝夜空底 + 紫青极光渐变胶囊 + 大圆角玻璃卡片。
 */
object NightAurora {

    val BG_NIGHT: Int = 0xFF121726.toInt()
    val SURFACE: Int = 0xFF1C233A.toInt()
    val SURFACE_DEEP: Int = 0xFF171D30.toInt()
    val PURPLE: Int = 0xFF8B5CF6.toInt()
    val CYAN: Int = 0xFF22D3EE.toInt()
    val TEXT_MAIN: Int = 0xFFE2E8F0.toInt()
    val TEXT_SUB: Int = 0xFF94A3B8.toInt()
    val TEXT_PILL: Int = 0xFFDDD6FE.toInt()
    val FAB_BG: Int = 0xFF262F4D.toInt()

    fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).roundToInt()

    fun auroraGradient(radiusPx: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(PURPLE, CYAN)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
        }

    fun darkPill(radiusPx: Int, pressed: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(if (pressed) Color.argb(72, 139, 92, 246) else Color.argb(34, 139, 92, 246))
            setStroke(2, Color.argb(115, 167, 139, 250))
        }

    fun strokePill(radiusPx: Int): StateListDrawable {
        val normal = darkPill(radiusPx, false)
        val press = darkPill(radiusPx, true)
        val disabled = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(Color.argb(24, 148, 163, 184))
            setStroke(2, Color.argb(60, 148, 163, 184))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), disabled)
            addState(intArrayOf(android.R.attr.state_pressed), press)
            addState(intArrayOf(), normal)
        }
    }

    fun solidPill(radiusPx: Int): StateListDrawable {
        val normal = auroraGradient(radiusPx)
        val press = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF7C3AED.toInt(), 0xFF06B6D4.toInt())
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), press)
            addState(intArrayOf(), normal)
        }
    }

    fun cardBackground(radiusPx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(Color.argb(235, 28, 35, 58))
            setStroke(2, Color.argb(48, 139, 92, 246))
        }

    /** 阅读菜单底部面板：深紫半透明 + 顶部大圆角 */
    fun bottomPanelBackground(radiusPx: Float): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFA1C233A.toInt(), 0xFA121726.toInt())
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, 0f, 0f, 0f, 0f)
            setStroke(2, Color.argb(70, 139, 92, 246))
        }

    fun dockBackground(radiusPx: Float): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xF01A2138.toInt(), 0xE8161B30.toInt())
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setStroke(2, Color.argb(85, 139, 92, 246))
        }

    /** 底栏选中胶囊：紫青极光渐变托底（内嵌留出左右边距，居中圆润胶囊） */
    fun bottomNavSelectedIndicator(radiusPx: Int, insetHPx: Int, insetVPx: Int): StateListDrawable {
        val selected = InsetDrawable(auroraGradient(radiusPx), insetHPx, insetVPx, insetHPx, insetVPx)
        val unselected = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), selected)
            addState(intArrayOf(android.R.attr.state_selected), selected)
            addState(intArrayOf(), unselected)
        }
    }

    fun bottomNavIconTint(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(android.R.attr.state_selected),
            intArrayOf()
        ),
        intArrayOf(Color.WHITE, Color.WHITE, TEXT_SUB)
    )

    /** 书源管理 / 替换净化顶部横向快捷胶囊栏 */
    fun bindQuickActions(
        container: LinearLayout,
        items: List<Pair<Int, String>>,
        onAction: (menuId: Int, label: String) -> Unit
    ) {
        container.removeAllViews()
        for ((index, pair) in items.withIndex()) {
            val (menuId, label) = pair
            val tv = TextView(container.context).apply {
                text = label
                textSize = 13f
                gravity = Gravity.CENTER
                isSingleLine = true
                setTypeface(null, android.graphics.Typeface.BOLD)
                val padH = dp(this, 16)
                val padV = dp(this, 8)
                setPadding(padH, padV, padH, padV)
                minWidth = dp(this, 64)
                background = if (index == 0) solidPill(dp(this, 20)) else strokePill(dp(this, 20))
                setTextColor(if (index == 0) Color.WHITE else TEXT_PILL)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (10 * container.resources.displayMetrics.density).roundToInt() }
                layoutParams = lp
                setOnClickListener { onAction(menuId, label) }
            }
            container.addView(tv)
        }
    }

    /**
     * 首次启动全局 MD3 夜幕极光版本时，默认应用夜幕极光主题配色（只执行一次，之后用户可自由切换主题）。
     */
    fun ensureDefaultAuroraTheme(context: Context) {
        val flagPrefs = context.getSharedPreferences("night_aurora_md3", Context.MODE_PRIVATE)
        if (flagPrefs.getBoolean("applied_v1", false)) return
        flagPrefs.edit().putBoolean("applied_v1", true).apply()

        context.putPrefInt(PreferKey.cNPrimary, SURFACE_DEEP)
        context.putPrefInt(PreferKey.cNAccent, PURPLE)
        context.putPrefInt(PreferKey.cNBackground, BG_NIGHT)
        context.putPrefInt(PreferKey.cNBBackground, SURFACE_DEEP)
        context.putPrefString(PreferKey.dNThemeName, "夜幕极光")

        // 日间色板同步写入夜幕极光，避免日/夜切换时跳回浅色旧风格
        context.putPrefInt(PreferKey.cPrimary, SURFACE_DEEP)
        context.putPrefInt(PreferKey.cAccent, PURPLE)
        context.putPrefInt(PreferKey.cBackground, BG_NIGHT)
        context.putPrefInt(PreferKey.cBBackground, SURFACE_DEEP)
        context.putPrefString(PreferKey.dThemeName, "夜幕极光")

        AppConfig.isNightTheme = true
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
    }
}
