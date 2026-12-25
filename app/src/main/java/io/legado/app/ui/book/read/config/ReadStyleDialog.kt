package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.get
import com.github.liuyueyi.quick.transfer.constants.TransType
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.constant.EventBus
import io.legado.app.constant.PageAnim
import io.legado.app.constant.PreferKey
import io.legado.app.databinding.DialogReadBookStyleBinding
import io.legado.app.databinding.ItemReadStyleBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.page.effect.PageEffectPicker
import io.legado.app.ui.book.read.page.effect.PageEffects
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.ui.widget.PillStyle
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getIndexById
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding
import splitties.views.onLongClick

class ReadStyleDialog : BaseDialogFragment(R.layout.dialog_read_book_style),
    FontSelectDialog.CallBack {

    private val binding by viewBinding(DialogReadBookStyleBinding::bind)
    private val callBack get() = activity as? ReadBookActivity
    private lateinit var styleAdapter: StyleAdapter

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(R.color.background)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        (activity as ReadBookActivity).bottomDialog++
        initView()
        initData()
        initViewEvent()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        ReadBookConfig.save()
        (activity as ReadBookActivity).bottomDialog--
    }

    private fun initView() = binding.run {
        val bg = requireContext().bottomBackground
        val isLight = ColorUtils.isColorLight(bg)
        val textColor = requireContext().getPrimaryTextColor(isLight)
        rootView.setBackgroundColor(bg)
        tvPageAnim.setTextColor(textColor)
        tvBgTs.setTextColor(textColor)
        tvCurrentEffectLabel.setTextColor(textColor)

        dsbTextSize.valueFormat = {
            (it + 5).toString()
        }
        dsbTextLetterSpacing.valueFormat = {
            ((it - 50) / 100f).toString()
        }
        dsbLineSize.valueFormat = { ((it - 10) / 10f).toString() }
        dsbParagraphSpacing.valueFormat = { (it / 10f).toString() }
        dsbTextWeight.valueFormat = { (it * 100 + 100).toString() }
        dsbTextIndent.valueFormat = { listOf("无", "1字", "2字", "3字", "4字")[it.coerceIn(0, 4)] }
        dsbTitleSize.valueFormat = { if (it > 0) "+$it" else "$it" }
        dsbTitleWeight.valueFormat = { (it * 100 + 100).toString() }
        buildBodyToggleChips()
        updateTypographyTab()

        dsbPageSpeed.valueFormat = { progress ->
            when {
                progress < 12 -> "慢"
                progress < 28 -> "适中"
                else -> "快"
            }
        }

        // 翻页胶囊初始外观
        for (i in 0 until rgPageAnim.childCount) {
            (rgPageAnim[i] as? RadioButton)?.let { PillStyle.applyRadio(it, false) }
        }

        PillStyle.applyChip(tvCurrentEffect, false, minWidthDp = 88)
        tvCurrentEffect.setOnClickListener { showEffectPicker() }

        // 编辑当前背景/文字样式胶囊 + 共用胶囊
        PillStyle.applyChip(tvEditStyle, false, minWidthDp = 56)
        tvEditStyle.setOnClickListener {
            showBgTextConfig(ReadBookConfig.styleSelect)
        }
        PillStyle.applyChip(tvShareLayout, ReadBookConfig.shareLayout, minWidthDp = 56)
        tvShareLayout.setOnClickListener {
            ReadBookConfig.shareLayout = !ReadBookConfig.shareLayout
            PillStyle.applyChip(tvShareLayout, ReadBookConfig.shareLayout, minWidthDp = 56)
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
        }

        styleAdapter = StyleAdapter()
        rvStyle.adapter = styleAdapter
        styleAdapter.addFooterView {
            ItemReadStyleBinding.inflate(layoutInflater, it, false).apply {
                ivStyle.setPadding(6.dpToPx(), 6.dpToPx(), 6.dpToPx(), 6.dpToPx())
                ivStyle.setText(null)
                ivStyle.setColorFilter(textColor)
                ivStyle.borderColor = textColor
                ivStyle.setImageResource(R.drawable.ic_add)
                root.setOnClickListener {
                    val newConfig = ReadBookConfig.durConfig.copy(name = "")
                    ReadBookConfig.configList.add(newConfig)
                    showBgTextConfig(ReadBookConfig.configList.lastIndex)
                }
            }
        }
    }

    /** 点一下「特效」胶囊弹出的全特效选择窗 */
    private fun showEffectPicker() {
        val ctx = context ?: return
        PageEffectPicker.show(ctx) {
            upCurrentEffectChip()
            callBack?.refreshPageEffect()
        }
    }

    private fun upCurrentEffectChip() = binding.run {
        val names = PageEffects.names
        val idx = ReadBookConfig.pageEffect.coerceIn(0, names.lastIndex)
        tvCurrentEffect.text = if (idx == 0) "平切" else names[idx]
        PillStyle.applyChip(tvCurrentEffect, false, minWidthDp = 88)
    }

    private fun initData() {
        upView()
        styleAdapter.setItems(ReadBookConfig.configList)
    }

    private fun initViewEvent() = binding.run {
        chineseConverter.onChanged {
            ChineseUtils.unLoad(*TransType.entries.toTypedArray())
            postEvent(EventBus.UP_CONFIG, arrayListOf(5))
        }
        textFontWeightConverter.onChanged {
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
        }
        tvTextFont.setOnClickListener {
            showDialogFragment<FontSelectDialog>()
        }
        tvTextIndent.setOnClickListener {
            context?.selector(
                title = getString(R.string.text_indent),
                items = resources.getStringArray(R.array.indent).toList(),
                selectedIndex = ReadBookConfig.paragraphIndent.length.coerceIn(0, 4)
            ) { _, index ->
                ReadBookConfig.paragraphIndent = "　".repeat(index)
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }
        }
        tvPadding.setOnClickListener {
            dismissAllowingStateLoss()
            callBack?.showPaddingConfig()
        }
        tvTip.setOnClickListener {
            TipConfigDialog().show(childFragmentManager, "tipConfigDialog")
        }
        rgPageAnim.setOnCheckedChangeListener { _, checkedId ->
            val index = rgPageAnim.getIndexById(checkedId)
            ReadBook.book?.setPageAnim(-1)
            ReadBookConfig.pageAnim = index
            refreshAnimPills()
            callBack?.upPageAnim()
            ReadBook.loadContent(false)
            upPageSubPanels()
            if (index == PageAnim.effectPageAnim) {
                showEffectPicker()
            }
        }
        // 已选中「特效」状态下再次点击，也能直接弹出特效选择窗
        rbAnimEffect.setOnClickListener {
            if (!rbAnimEffect.isChecked) {
                rbAnimEffect.isChecked = true
            } else {
                showEffectPicker()
            }
        }
        dsbPageSpeed.onChanged = {
            AppConfig.touchPageAnimSpeed = (500 - it * 10).coerceIn(80, 500)
        }
        dsbTextSize.onChanged = {
            ReadBookConfig.textSize = it + 5
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbTextLetterSpacing.onChanged = {
            ReadBookConfig.letterSpacing = (it - 50) / 100f
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbLineSize.onChanged = {
            ReadBookConfig.lineSpacingExtra = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbParagraphSpacing.onChanged = {
            ReadBookConfig.paragraphSpacing = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        tvTabBody.setOnClickListener { layoutTab = 0; updateTypographyTab() }
        tvTabTitle.setOnClickListener { layoutTab = 1; updateTypographyTab() }
        tvTabMargin.setOnClickListener { layoutTab = 2; updateTypographyTab() }

        dsbTextWeight.onChanged = { prog ->
            AppConfig.textBoldMode = 1
            ReadBookConfig.textBold = prog * 100 + 100
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
        }
        dsbTextIndent.onChanged = { prog ->
            ReadBookConfig.paragraphIndent = "　".repeat(prog.coerceIn(0, 4))
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        rgTTitleMode.setOnCheckedChangeListener { _, checkedId ->
            val idx = rgTTitleMode.getIndexById(checkedId)
            if (idx in 0..3) {
                ReadBookConfig.titleMode = idx
                PillStyle.refreshGroup(rgTTitleMode, minWidthDp = 56, padHDp = 14)
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
            }
        }
        dsbTitleSize.onChanged = {
            ReadBookConfig.titleSize = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbTitleWeight.onChanged = { prog ->
            AppConfig.textBoldMode = 1
            ReadBookConfig.titleBold = prog * 100 + 100
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbTitleTop.onChanged = {
            ReadBookConfig.titleTopSpacing = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbTitleBottom.onChanged = {
            ReadBookConfig.titleBottomSpacing = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        dsbMPaddingTop.onChanged = {
            ReadBookConfig.paddingTop = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(10, 5))
        }
        dsbMPaddingBottom.onChanged = {
            ReadBookConfig.paddingBottom = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(10, 5))
        }
        dsbMPaddingLeft.onChanged = {
            ReadBookConfig.paddingLeft = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(10, 5))
        }
        dsbMPaddingRight.onChanged = {
            ReadBookConfig.paddingRight = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(10, 5))
        }
    }

    private fun changeBgTextConfig(index: Int) {
        val oldIndex = ReadBookConfig.styleSelect
        if (index != oldIndex) {
            ReadBookConfig.styleSelect = index
            upView()
            styleAdapter.notifyItemChanged(oldIndex)
            styleAdapter.notifyItemChanged(index)
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
            if (AppConfig.readBarStyleFollowPage) {
                postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
            }
        }
    }

    private fun showBgTextConfig(index: Int): Boolean {
        dismissAllowingStateLoss()
        changeBgTextConfig(index)
        callBack?.showBgTextConfig()
        return true
    }

    private var layoutTab = 0

    /** 正文 5 个常用排版开关：点胶囊立即生效，高亮代表开启 */
    private val bodyToggleDefs by lazy {
        listOf(
            PreferKey.textFullJustify to Pair(R.string.toggle_full_justify, true),
            PreferKey.textBottomJustify to Pair(R.string.toggle_bottom_justify, true),
            PreferKey.useZhLayout to Pair(R.string.toggle_zh_layout, false),
            PreferKey.allowPunctAtLineStart to Pair(R.string.toggle_line_start_punct, false),
            PreferKey.keepBlankLine to Pair(R.string.toggle_keep_blank, false),
        )
    }
    private val bodyToggleChips = mutableListOf<Pair<TextView, Triple<String, Int, Boolean>>>()

    private fun buildBodyToggleChips() = binding.run {
        llBodyToggles.removeAllViews()
        bodyToggleChips.clear()
        for ((prefKey, cfg) in bodyToggleDefs) {
            val (labelRes, defVal) = cfg
            val tv = TextView(requireContext()).apply {
                text = getString(labelRes)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = 10.dpToPx()
                layoutParams = lp
            }
            val triple = Triple(prefKey, labelRes, defVal)
            tv.setOnClickListener {
                val nv = !getPrefBoolean(prefKey, defVal)
                putPrefBoolean(prefKey, nv)
                // 同步内存缓存字段
                when (prefKey) {
                    PreferKey.useZhLayout -> ReadBookConfig.useZhLayout = nv
                    PreferKey.allowPunctAtLineStart -> ReadBookConfig.allowPunctAtLineStart = nv
                    PreferKey.keepBlankLine -> AppConfig.keepBlankLine = nv
                }
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                refreshBodyToggleChips()
            }
            llBodyToggles.addView(tv)
            bodyToggleChips.add(Pair(tv, triple))
        }
        refreshBodyToggleChips()
    }

    private fun refreshBodyToggleChips() {
        bodyToggleChips.forEach { (tv, triple) ->
            PillStyle.applyChip(tv, getPrefBoolean(triple.first, triple.third), minWidthDp = 72)
        }
    }

    private fun updateTypographyTab() = binding.run {
        llTabBody.visibility = if (layoutTab == 0) View.VISIBLE else View.GONE
        llTabTitle.visibility = if (layoutTab == 1) View.VISIBLE else View.GONE
        llTabMargin.visibility = if (layoutTab == 2) View.VISIBLE else View.GONE
        PillStyle.applyChip(tvTabBody, layoutTab == 0, minWidthDp = 76)
        PillStyle.applyChip(tvTabTitle, layoutTab == 1, minWidthDp = 76)
        PillStyle.applyChip(tvTabMargin, layoutTab == 2, minWidthDp = 76)
    }

    private fun upTypographyPanels() = binding.run {
        val curWeight = if (AppConfig.textBoldMode == 1) {
            ReadBookConfig.textBold.coerceIn(100, 900)
        } else {
            when (ReadBookConfig.textBold) {
                1 -> 900
                2 -> 300
                else -> 400
            }
        }
        dsbTextWeight.progress = ((curWeight - 100) / 100).coerceIn(0, 8)
        dsbTextIndent.progress = ReadBookConfig.paragraphIndent.length.coerceIn(0, 4)
        val tMode = if (ReadBookConfig.titleMode in 0..3) ReadBookConfig.titleMode else 0
        rgTTitleMode.check(rgTTitleMode[tMode].id)
        PillStyle.refreshGroup(rgTTitleMode, minWidthDp = 56, padHDp = 14)
        dsbTitleSize.progress = ReadBookConfig.titleSize.coerceIn(0, 20)
        val tWeight = ReadBookConfig.titleBold.takeIf { it in 100..900 } ?: curWeight
        dsbTitleWeight.progress = ((tWeight - 100) / 100).coerceIn(0, 8)
        dsbTitleTop.progress = ReadBookConfig.titleTopSpacing.coerceIn(0, 100)
        dsbTitleBottom.progress = ReadBookConfig.titleBottomSpacing.coerceIn(0, 100)
        dsbMPaddingTop.progress = ReadBookConfig.paddingTop.coerceIn(0, 200)
        dsbMPaddingBottom.progress = ReadBookConfig.paddingBottom.coerceIn(0, 200)
        dsbMPaddingLeft.progress = ReadBookConfig.paddingLeft.coerceIn(0, 100)
        dsbMPaddingRight.progress = ReadBookConfig.paddingRight.coerceIn(0, 100)
        refreshBodyToggleChips()
        updateTypographyTab()
    }

    private fun refreshAnimPills() = binding.run {
        for (i in 0 until rgPageAnim.childCount) {
            (rgPageAnim[i] as? RadioButton)?.let { PillStyle.applyRadio(it, it.isChecked) }
        }
    }

    private fun upPageSubPanels() = binding.run {
        val anim = ReadBook.pageAnim()
        val canAdjustSpeed = anim == PageAnim.coverPageAnim ||
            anim == PageAnim.slidePageAnim ||
            anim == PageAnim.simulationPageAnim ||
            anim == PageAnim.effectPageAnim
        dsbPageSpeed.visibility = if (canAdjustSpeed) View.VISIBLE else View.GONE
        val showEffect = anim == PageAnim.effectPageAnim
        llPageEffect.visibility = if (showEffect) View.VISIBLE else View.GONE
        if (showEffect) upCurrentEffectChip()
    }

    private fun upView() = binding.run {
        textFontWeightConverter.upUi(ReadBookConfig.textBold)
        ReadBook.pageAnim().let {
            if (it >= 0 && it < rgPageAnim.childCount) {
                rgPageAnim.check(rgPageAnim[it].id)
            }
        }
        refreshAnimPills()
        ReadBookConfig.let {
            dsbTextSize.progress = it.textSize - 5
            dsbTextLetterSpacing.progress = (it.letterSpacing * 100).toInt() + 50
            dsbLineSize.progress = it.lineSpacingExtra
            dsbParagraphSpacing.progress = it.paragraphSpacing
        }
        dsbPageSpeed.progress = ((500 - AppConfig.touchPageAnimSpeed) / 10).coerceIn(0, 40)
        PillStyle.applyChip(tvShareLayout, ReadBookConfig.shareLayout, minWidthDp = 56)
        upTypographyPanels()
        upPageSubPanels()
    }

    override val curFontPath: String
        get() = ReadBookConfig.textFont

    override fun selectFont(path: String) {
        if (path != ReadBookConfig.textFont || path.isEmpty()) {
            ReadBookConfig.textFont = path
            postEvent(EventBus.UP_CONFIG, arrayListOf(2, 5))
        }
    }

    inner class StyleAdapter :
        RecyclerAdapter<ReadBookConfig.Config, ItemReadStyleBinding>(requireContext()) {

        override fun getViewBinding(parent: ViewGroup): ItemReadStyleBinding {
            return ItemReadStyleBinding.inflate(inflater, parent, false)
        }

        override fun convert(
            holder: ItemViewHolder,
            binding: ItemReadStyleBinding,
            item: ReadBookConfig.Config,
            payloads: MutableList<Any>
        ) {
            binding.apply {
                ivStyle.setText(item.name.ifBlank { "文字" })
                ivStyle.setTextColor(item.curTextColor())
                ivStyle.setImageDrawable(item.curBgDrawable(100, 150))
                if (ReadBookConfig.styleSelect == holder.layoutPosition) {
                    ivStyle.borderColor = accentColor
                    ivStyle.setTextBold(true)
                } else {
                    ivStyle.borderColor = item.curTextColor()
                    ivStyle.setTextBold(false)
                }
            }
        }

        override fun registerListener(holder: ItemViewHolder, binding: ItemReadStyleBinding) {
            binding.apply {
                ivStyle.setOnClickListener {
                    if (ivStyle.isInView) {
                        changeBgTextConfig(holder.layoutPosition)
                    }
                }
                ivStyle.onLongClick(ivStyle.isInView) {
                    if (ivStyle.isInView) {
                        showBgTextConfig(holder.layoutPosition)
                    }
                }
            }
        }

    }

}
