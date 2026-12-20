// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import helium314.keyboard.latin.R

/**
 * Preview-before-apply strip for the Phase 5 writing layer.
 *
 * Shown in place of the suggestion strip (see KeyboardSwitcher.showWritingPreview)
 * after an AI or rule-based writing action returns. Nothing is inserted into the
 * editor until the user taps Apply; Discard leaves the field untouched. The style
 * chips re-run a [WritingAction] on the original text and show a fresh preview.
 *
 * Fully programmatic (no layout XML). Background stays transparent: the
 * `suggestionStripViewStyle` applied in strip_container.xml provides the strip
 * background, exactly like the style preview strip. Text colours resolve the
 * theme's textColorPrimary/textColorSecondary on every [showPreview] so a theme
 * change between previews is picked up.
 */
class WritingPreviewStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val titleView: TextView
    private val disclosureView: TextView
    private val resultView: TextView
    private val diffView: TextView
    private val chipsScrollView: HorizontalScrollView
    private val applyButton: Button
    private val discardButton: Button
    private val chipButtons: List<Button>

    private var onApplyListener: (() -> Unit)? = null
    private var onDiscardListener: (() -> Unit)? = null
    private var onActionListener: ((WritingAction) -> Unit)? = null

    /**
     * Whether Apply can be tapped. Disabled for previews that carry no
     * insertable text (e.g. a tone check whose softer rewording is empty);
     * Discard remains available. Set by KeyboardSwitcher after [showPreview].
     */
    var isApplyEnabled: Boolean = true
        set(value) {
            field = value
            applyButton.isEnabled = value
            applyButton.alpha = if (value) 1f else 0.4f
        }

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.TRANSPARENT)
        // TalkBack: announce the preview when it replaces the suggestion strip.
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val padH = dp(12)
        setPadding(padH, dp(8), padH, dp(4))

        titleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            ViewCompat.setAccessibilityHeading(this, true)
        }
        addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Provider / privacy disclosure: where the text went (or that it stayed
        // on-device). Two lines so the full sentence survives on narrow screens.
        disclosureView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(disclosureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        resultView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        }
        addView(resultView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        diffView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
            visibility = View.GONE
        }
        addView(diffView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Style chips: re-run a writing action on the original text.
        val chipsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipButtons = CHIP_ACTIONS.map { (action, labelRes) ->
            val label = context.getString(labelRes)
            Button(context).apply {
                text = label
                contentDescription = label
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setMinWidth(dp(48))
                minimumWidth = dp(48)
                setMinHeight(dp(48))
                minimumHeight = dp(48)
                setPadding(dp(12), 0, dp(12), 0)
                setOnClickListener { onActionListener?.invoke(action) }
            }.also { chip ->
                val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
                lp.marginEnd = dp(4)
                chipsContainer.addView(chip, lp)
            }
        }
        chipsScrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(
                chipsContainer,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            )
        }
        addView(chipsScrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Apply / Discard row. Real Buttons so accessibility announces the role.
        val buttonRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        discardButton = Button(context).apply {
            val label = context.getString(R.string.writing_preview_discard)
            text = label
            contentDescription = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setMinHeight(dp(48))
            minimumHeight = dp(48)
            setOnClickListener { onDiscardListener?.invoke() }
        }
        applyButton = Button(context).apply {
            val label = context.getString(R.string.writing_preview_apply)
            text = label
            contentDescription = label
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setMinHeight(dp(48))
            minimumHeight = dp(48)
            setOnClickListener { onApplyListener?.invoke() }
        }
        buttonRow.addView(discardButton, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        buttonRow.addView(applyButton, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(buttonRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        applyThemeColors()
    }

    /**
     * Shows one writing result for review. [original] is only used for the diff
     * line; [result] is what Apply would insert (for a tone check the caller
     * passes the composed tone text and disables Apply via [isApplyEnabled]
     * when there is no softer rewording to insert).
     */
    fun showPreview(
        title: String,
        original: String,
        result: String,
        disclosure: String,
        showActions: Boolean,
        onApply: () -> Unit,
        onDiscard: () -> Unit,
        onAction: (WritingAction) -> Unit,
        // Batch B: the same strip carries the pre-send disclosure
        // (Send/Cancel) and the no-key rules offer (Use rules/Cancel);
        // null keeps the preview's Apply/Discard labels.
        applyLabel: String? = null,
        discardLabel: String? = null
    ) {
        onApplyListener = onApply
        onDiscardListener = onDiscard
        onActionListener = onAction
        isApplyEnabled = true
        val applyText = applyLabel ?: context.getString(R.string.writing_preview_apply)
        applyButton.text = applyText
        applyButton.contentDescription = applyText
        val discardText = discardLabel ?: context.getString(R.string.writing_preview_discard)
        discardButton.text = discardText
        discardButton.contentDescription = discardText

        titleView.text = title
        disclosureView.text = disclosure
        disclosureView.visibility = if (disclosure.isBlank()) View.GONE else View.VISIBLE
        val shownResult = if (result.length <= MAX_PREVIEW_CHARS) result
            else result.take(MAX_PREVIEW_CHARS).trimEnd() + "…"
        resultView.text = shownResult
        resultView.contentDescription = shownResult

        val summary = WritingDiff.summarize(original, result)
        val diffText = diffLine(summary.removed, summary.added)
        if (summary.unchanged || diffText.isEmpty()) {
            diffView.visibility = View.GONE
            diffView.text = ""
            diffView.contentDescription = null
        } else {
            diffView.text = diffText
            diffView.contentDescription = diffText
            diffView.visibility = View.VISIBLE
        }

        chipsScrollView.visibility = if (showActions) View.VISIBLE else View.GONE
        applyThemeColors()
    }

    /** Drops the previewed text and callbacks so nothing lingers after hiding. */
    fun clearPreview() {
        onApplyListener = null
        onDiscardListener = null
        onActionListener = null
        titleView.text = ""
        disclosureView.text = ""
        resultView.text = ""
        resultView.contentDescription = null
        diffView.text = ""
        diffView.contentDescription = null
        diffView.visibility = View.GONE
        isApplyEnabled = true
    }

    private fun diffLine(removed: String, added: String): String {
        val removedPart = removed.trim()
        val addedPart = added.trim()
        return when {
            removedPart.isEmpty() && addedPart.isEmpty() -> ""
            removedPart.isEmpty() -> "+ \u2068${truncate(addedPart)}\u2069"
            addedPart.isEmpty() -> "− \u2068${truncate(removedPart)}\u2069"
            else -> "− \u2068${truncate(removedPart)}\u2069  →  + \u2068${truncate(addedPart)}\u2069"
        }
    }

    private fun truncate(text: String): String =
        if (text.length <= DIFF_PART_MAX_CHARS) text
        else text.take(DIFF_PART_MAX_CHARS).trimEnd() + "…"

    private fun applyThemeColors() {
        val typedArray = context.obtainStyledAttributes(
            intArrayOf(
                android.R.attr.textColorPrimary,
                android.R.attr.textColorSecondary,
                android.R.attr.selectableItemBackgroundBorderless
            )
        )
        val primary = typedArray.getColor(0, Color.BLACK)
        val secondary = typedArray.getColor(
            1, ColorUtils.setAlphaComponent(primary, SECONDARY_ALPHA)
        )
        val selectableBackground = typedArray.getResourceId(2, 0)
        typedArray.recycle()

        titleView.setTextColor(primary)
        resultView.setTextColor(primary)
        disclosureView.setTextColor(secondary)
        diffView.setTextColor(secondary)
        for (button in chipButtons + discardButton + applyButton) {
            button.setTextColor(primary)
            if (selectableBackground != 0) {
                button.setBackgroundResource(selectableBackground)
            } else {
                button.setBackgroundColor(Color.TRANSPARENT)
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val DIFF_PART_MAX_CHARS = 60
        const val MAX_PREVIEW_CHARS = 4000
        const val SECONDARY_ALPHA = 179 // ~70% of 255

        val CHIP_ACTIONS: List<Pair<WritingAction, Int>> = listOf(
            WritingAction.FORMAL to R.string.writing_action_formal,
            WritingAction.FRIENDLY to R.string.writing_action_friendly,
            WritingAction.SHORT to R.string.writing_action_short,
            WritingAction.CONFIDENT to R.string.writing_action_confident,
            WritingAction.SYNONYMS to R.string.writing_action_synonyms,
            WritingAction.TONE_CHECK to R.string.writing_action_tone
        )
    }
}
