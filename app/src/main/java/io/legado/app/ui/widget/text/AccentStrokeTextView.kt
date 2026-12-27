package io.legado.app.ui.widget.text

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import io.legado.app.R
import io.legado.app.lib.theme.Selector
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatColor

class AccentStrokeTextView(context: Context, attrs: AttributeSet) :
    AppCompatTextView(context, attrs) {

    private var radius = 3.dpToPx()
    private val isBottomBackground: Boolean

    init {
        val typedArray = context.obtainStyledAttributes(attrs, R.styleable.AccentStrokeTextView)
        radius = typedArray.getDimensionPixelOffset(R.styleable.StrokeTextView_radius, radius)
        isBottomBackground =
            typedArray.getBoolean(R.styleable.StrokeTextView_isBottomBackground, false)
        typedArray.recycle()
        upStyle()
    }

    private fun upStyle() {
        val isLight = ColorUtils.isColorLight(context.bottomBackground)
        val r = if (radius < 18.dpToPx()) 20.dpToPx() else radius
        gravity = android.view.Gravity.CENTER
        minimumHeight = 34.dpToPx()
        if (paddingLeft < 10.dpToPx()) {
            setPadding(14.dpToPx(), 6.dpToPx(), 14.dpToPx(), 6.dpToPx())
        }
        background = io.legado.app.ui.widget.NightAurora.strokePill(r)
        val textColor = if (isLight) 0xFF7C3AED.toInt() else io.legado.app.ui.widget.NightAurora.TEXT_PILL
        setTextColor(
            Selector.colorBuild()
                .setDefaultColor(textColor)
                .setDisabledColor(context.getCompatColor(R.color.disabled))
                .create()
        )
    }
}
