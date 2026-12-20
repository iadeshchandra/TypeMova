// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import helium314.keyboard.latin.utils.keyboardCornerRadiusPx
import helium314.keyboard.latin.utils.withKeyboardCorners
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.ClipboardHistoryManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.BitmapUtils
import helium314.keyboard.latin.utils.isDarkColor
import helium314.keyboard.latin.utils.TextExpanderUtils
import app.typemova.keyboard.clipboard.ClipClassifier
import app.typemova.keyboard.clipboard.ClipFilter
import app.typemova.keyboard.clipboard.FolderPolicy
import app.typemova.keyboard.clipboard.SmartClipPolicy
import app.typemova.keyboard.clipboard.SnippetItem
import app.typemova.keyboard.clipboard.SnippetKind
import app.typemova.keyboard.clipboard.SnippetSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ClipboardDisplayItem {
    data class Header(val count: Int, val isFolded: Boolean) : ClipboardDisplayItem()
    data class Clip(val entry: ClipboardHistoryEntry) : ClipboardDisplayItem()
    // TypeMova Phase 3: a text-expander snippet / canned reply shown in the same panel;
    // imageUri is not part of SnippetItem, so it rides alongside
    data class Snippet(val item: SnippetItem, val imageUri: String?) : ClipboardDisplayItem()
}

class ClipboardAdapter(
       val clipboardLayoutParams: ClipboardLayoutParams,
       val keyEventListener: OnKeyEventListener
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var clipboardHistoryManager: ClipboardHistoryManager? = null

    var pinnedIconResId = 0
    var itemBackgroundId = 0
    var itemTypeFace: Typeface? = null
    var itemTextColor = 0
    var itemTextSize = 0f

    private var filteredList: List<ClipboardHistoryEntry>? = null
    private var searchQuery: String = ""
    
    private val displayList = mutableListOf<ClipboardDisplayItem>()
    private var isPinnedFolded = true

    var isSelectionMode = false
        private set
    val selectedEntryIds = mutableSetOf<Long>()

    var onSelectionChangedListener: ((selectedCount: Int, totalCount: Int) -> Unit)? = null
    var onClipLongClickListener: ((ClipboardHistoryEntry, View) -> Boolean)? = null
    var onSnippetClickListener: ((SnippetItem, String?) -> Unit)? = null

    // TypeMova Phase 3: type filter chips + unified snippets
    var typeFilter: ClipFilter = ClipFilter.ALL
        private set
    private var snippetItems: List<ClipboardDisplayItem.Snippet> = emptyList()

    fun setTypeFilter(filter: ClipFilter) {
        if (typeFilter == filter) return
        typeFilter = filter
        refresh()
    }

    // TypeMova Phase 3.5: folder selection (FolderPolicy.SELECTION_* or a folder id),
    // combined with the type filter and search; snippets live in All only
    var folderSelection: Long = FolderPolicy.SELECTION_ALL
        private set

    fun setFolderSelection(selection: Long) {
        if (folderSelection == selection) return
        folderSelection = selection
        refresh()
    }

    /**
     * Load text-expander entries as panel snippets. A trigger starting with
     * "reply:" (or an entry whose prefix is "reply:") is a canned reply;
     * SnippetSearch.effectiveKind/displayTitle apply that convention.
     * Regex shortcuts are skipped: their templates need a typed match.
     */
    fun loadSnippets(context: Context) {
        snippetItems = TextExpanderUtils.getShortcuts(context)
            .filterKeys { !it.startsWith(TextExpanderUtils.REGEX_PREFIX) }
            .map { (trigger, entry) ->
                val title = if (entry.prefix.equals(SnippetSearch.REPLY_PREFIX, ignoreCase = true)
                    && !trigger.startsWith(SnippetSearch.REPLY_PREFIX, ignoreCase = true)
                ) SnippetSearch.REPLY_PREFIX + trigger else trigger
                ClipboardDisplayItem.Snippet(
                    SnippetItem(id = trigger, title = title, body = entry.template, kind = SnippetKind.EXPANDER),
                    entry.imageUri?.takeIf { it.isNotBlank() }
                )
            }
            .sortedBy { SnippetSearch.displayTitle(it.item).lowercase() }
    }

    private var adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        if (!adapterScope.isActive) {
            adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        adapterScope.cancel()
    }

    val isFiltering: Boolean
        get() = filteredList != null

    fun setSelectionMode(enabled: Boolean) {
        if (isSelectionMode != enabled) {
            isSelectionMode = enabled
            if (!enabled) {
                selectedEntryIds.clear()
            }
            refresh()
            onSelectionChangedListener?.invoke(selectedEntryIds.size, getAllClipEntries().size)
        }
    }

    fun toggleSelection(id: Long) {
        if (selectedEntryIds.contains(id)) {
            selectedEntryIds.remove(id)
        } else {
            selectedEntryIds.add(id)
        }
        refresh()
        onSelectionChangedListener?.invoke(selectedEntryIds.size, getAllClipEntries().size)
    }

    fun selectAll() {
        val all = getAllClipEntries()
        selectedEntryIds.clear()
        selectedEntryIds.addAll(all.map { it.id })
        refresh()
        onSelectionChangedListener?.invoke(selectedEntryIds.size, all.size)
    }

    fun deselectAll() {
        selectedEntryIds.clear()
        refresh()
        onSelectionChangedListener?.invoke(0, getAllClipEntries().size)
    }

    fun getAllClipEntries(): List<ClipboardHistoryEntry> {
        return filteredList ?: clipboardHistoryManager?.getClips() ?: emptyList()
    }

    fun getSelectedEntries(): List<ClipboardHistoryEntry> {
        val all = getAllClipEntries()
        return all.filter { selectedEntryIds.contains(it.id) }
    }

    fun getItemById(id: Long): ClipboardHistoryEntry? {
        return getAllClipEntries().firstOrNull { it.id == id }
    }

    fun findEntryPosition(id: Long): Int {
        return displayList.indexOfFirst { it is ClipboardDisplayItem.Clip && it.entry.id == id }
    }

    fun filter(query: String) {
        searchQuery = query
        if (query.isEmpty()) {
            filteredList = null
        } else {
            val allClips = clipboardHistoryManager?.getClips() ?: emptyList()
            // Bounded head scan per keystroke; a clip can be megabytes.
            // Trade-off: a match buried past the bound in a huge clip is missed.
            filteredList = allClips.filter {
                it.text.take(8192).contains(query, ignoreCase = true)
            }
        }
        refresh()
    }

    fun rebuildDisplayList() {
        displayList.clear()
        // TypeMova Phase 3: type filter applies on top of the search filter;
        // snippets belong to the All view and to search results, not to a type chip
        val searchedClips = filteredList ?: clipboardHistoryManager?.getClips() ?: emptyList()
        val folderClips = if (folderSelection == FolderPolicy.SELECTION_ALL) searchedClips
            else searchedClips.filter {
                FolderPolicy.matchesSelection(folderSelection, it.folderId, it.isPinned)
            }
        val allClips = if (typeFilter == ClipFilter.ALL) folderClips else folderClips.filter {
            SmartClipPolicy.matchesFilter(ClipClassifier.classify(it.text, it.imageUri), typeFilter)
        }
        val snippets = if (typeFilter != ClipFilter.ALL || folderSelection != FolderPolicy.SELECTION_ALL) {
            emptyList()
        } else if (searchQuery.isEmpty()) {
            snippetItems
        } else {
            val byId = snippetItems.associateBy { it.item.id }
            SnippetSearch.search(snippetItems.map { it.item }, searchQuery).mapNotNull { byId[it.id] }
        }

        if (isFiltering || typeFilter != ClipFilter.ALL || folderSelection != FolderPolicy.SELECTION_ALL) {
            allClips.forEach { displayList.add(ClipboardDisplayItem.Clip(it)) }
            displayList.addAll(snippets)
            return
        }

        val isFoldEnabled = Settings.getInstance()?.readClipboardFoldPinned()
            ?: Settings.getValues()?.mClipboardFoldPinned
            ?: false
        if (isFoldEnabled) {
            val pinnedClips = allClips.filter { it.isPinned }
            val unpinnedClips = allClips.filter { !it.isPinned }

            if (pinnedClips.isNotEmpty()) {
                displayList.add(ClipboardDisplayItem.Header(pinnedClips.size, isPinnedFolded))
                if (!isPinnedFolded) {
                    pinnedClips.forEach { displayList.add(ClipboardDisplayItem.Clip(it)) }
                }
            }
            unpinnedClips.forEach { displayList.add(ClipboardDisplayItem.Clip(it)) }
        } else {
            allClips.forEach { displayList.add(ClipboardDisplayItem.Clip(it)) }
        }
        displayList.addAll(snippets)
    }

    fun refresh() {
        rebuildDisplayList()
        notifyDataSetChanged()
    }

    /** TalkBack: clickable cards/chips announce the button role, not plain text. */
    internal fun makeButtonRole(view: View) {
        view.isFocusable = true
        ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View, info: AccessibilityNodeInfoCompat
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        })
    }

    companion object {
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_CLIP = 1
        private const val VIEW_TYPE_SNIPPET = 2
    }

    override fun getItemViewType(position: Int): Int {
        // RecyclerView can ask for a stale position during a refresh race.
        return when (displayList.getOrNull(position)) {
            is ClipboardDisplayItem.Header -> VIEW_TYPE_HEADER
            is ClipboardDisplayItem.Clip -> VIEW_TYPE_CLIP
            is ClipboardDisplayItem.Snippet -> VIEW_TYPE_SNIPPET
            null -> VIEW_TYPE_CLIP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == VIEW_TYPE_HEADER) {
            val textView = TextView(parent.context).apply {
                val lp = StaggeredGridLayoutManager.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.isFullSpan = true
                layoutParams = lp
                gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                setPadding(36, 24, 36, 24)
            }
            clipboardLayoutParams.setItemProperties(textView)
            HeaderViewHolder(textView)
        } else if (viewType == VIEW_TYPE_SNIPPET) {
            val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.clipboard_entry_key, parent, false)
            SnippetViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.clipboard_entry_key, parent, false)
            ClipViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = displayList.getOrNull(position)) {
            is ClipboardDisplayItem.Header -> (holder as HeaderViewHolder).bind(item)
            is ClipboardDisplayItem.Clip -> (holder as ClipViewHolder).setContent(item.entry)
            is ClipboardDisplayItem.Snippet -> (holder as SnippetViewHolder).setContent(item)
            null -> Unit // stale position, next refresh rebinds
        }
    }

    fun getItem(position: Int): ClipboardHistoryEntry? {
        val item = displayList.getOrNull(position)
        return if (item is ClipboardDisplayItem.Clip) item.entry else null
    }

    fun removeDisplayItem(position: Int): ClipboardDisplayItem? {
        if (position in 0 until displayList.size) {
            return displayList.removeAt(position)
        }
        return null
    }

    override fun getItemCount(): Int {
        return displayList.size
    }

    private fun createCardBackground(view: View): Drawable {
        val colors = Settings.getValues().mColors
        val radiusPx = keyboardCornerRadiusPx(view.resources)
        val cardBg = colors.get(ColorType.POPUP_KEYS_BACKGROUND)
        val mainBg = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = isDarkColor(mainBg) || isDarkColor(cardBg)

        val contentDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(cardBg)
        }

        val maskDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }

        val rippleColor = if (isDark) {
            ColorUtils.setAlphaComponent(Color.WHITE, 0x26)
        } else {
            ColorUtils.setAlphaComponent(Color.BLACK, 0x18)
        }

        return RippleDrawable(ColorStateList.valueOf(rippleColor), contentDrawable, maskDrawable)
    }

    inner class HeaderViewHolder(val textView: TextView) : RecyclerView.ViewHolder(textView) {
        init {
            textView.apply {
                typeface = itemTypeFace
                setTextColor(itemTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
                background = createCardBackground(this)
                clipToOutline = true
                
                makeButtonRole(this)
                setOnClickListener {
                    isPinnedFolded = !isPinnedFolded
                    refresh()
                }
            }
        }

        fun bind(header: ClipboardDisplayItem.Header) {
            textView.apply {
                text = buildString {
                    append(if (header.isFolded) "▶  " else "▼  ")
                    append(context.getString(R.string.clipboard_pinned))
                    append(" (")
                    append(header.count)
                    append(")")
                }
                contentDescription = context.getString(
                    R.string.clipboard_pinned_header_a11y, header.count,
                    context.getString(
                        if (header.isFolded) R.string.a11y_collapsed else R.string.a11y_expanded
                    )
                )
                ViewCompat.setStateDescription(
                    this, context.getString(
                        if (header.isFolded) R.string.a11y_collapsed else R.string.a11y_expanded
                    )
                )
            }
        }
    }

    inner class ClipViewHolder(
            view: View
    ) : RecyclerView.ViewHolder(view), View.OnClickListener, View.OnTouchListener, View.OnLongClickListener {

        private val selectIconView: ImageView
        private val selectedOverlay: View?
        private val pinnedIconView: ImageView
        private val contentView: TextView
        private val imageContainer: View
        private val imageView: ImageView

        init {
            view.apply {
                setOnClickListener(this@ClipViewHolder)
                setOnTouchListener(this@ClipViewHolder)
                setOnLongClickListener(this@ClipViewHolder)
                background = createCardBackground(this)
                isHapticFeedbackEnabled = false
                clipToOutline = true
                makeButtonRole(this)
            }
            selectIconView = view.findViewById(R.id.clipboard_entry_select_icon)
            selectedOverlay = view.findViewById(R.id.clipboard_entry_selected_overlay)
            selectedOverlay?.background = GradientDrawable().apply {
                val colors = Settings.getValues().mColors
                val accentColor = colors.get(ColorType.ACTION_KEY_BACKGROUND)
                val radiusPx = keyboardCornerRadiusPx(view.resources)
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(ColorUtils.setAlphaComponent(accentColor, 0x26))
            }
            pinnedIconView = view.findViewById<ImageView>(R.id.clipboard_entry_pinned_icon).apply {
                visibility = View.GONE
                if (pinnedIconResId != 0) {
                    setImageResource(pinnedIconResId)
                }
            }
            imageContainer = view.findViewById<View>(R.id.clipboard_entry_image_container).apply {
                visibility = View.GONE
                background = background.withKeyboardCorners(view.resources)
            }
            imageView = view.findViewById(R.id.clipboard_entry_image)
            contentView = view.findViewById<TextView>(R.id.clipboard_entry_content).apply {
                typeface = itemTypeFace
                setTextColor(itemTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
                maxLines = 4
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            clipboardLayoutParams.setItemProperties(view)
            val colors = Settings.getValues().mColors
            colors.setColor(pinnedIconView, ColorType.CLIPBOARD_PIN)
            // One merged TalkBack stop per card (see setContent label);
            // children must not become separate stops with partial labels
            // (the pin icon even carried a wrong "pinned first" label).
            for (child in listOf(selectIconView, pinnedIconView, imageView, contentView)) {
                child.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        }

        fun setContent(historyEntry: ClipboardHistoryEntry?) {
            val id = historyEntry?.id ?: 0L
            itemView.tag = id
            val isSelected = isSelectionMode && selectedEntryIds.contains(id)
            val colors = Settings.getValues().mColors

            if (pinnedIconResId != 0) {
                pinnedIconView.setImageResource(pinnedIconResId)
            }
            colors.setColor(pinnedIconView, ColorType.CLIPBOARD_PIN)

            if (isSelectionMode) {
                selectIconView.visibility = View.VISIBLE
                if (isSelected) {
                    selectIconView.setImageResource(R.drawable.ic_check_circle_filled)
                    selectIconView.alpha = 1.0f
                    colors.setColor(selectIconView, ColorType.ACTION_KEY_BACKGROUND)
                    selectedOverlay?.visibility = View.VISIBLE
                } else {
                    selectIconView.setImageResource(R.drawable.ic_check_circle_outline)
                    selectIconView.alpha = 0.5f
                    colors.setColor(selectIconView, ColorType.KEY_ICON)
                    selectedOverlay?.visibility = View.GONE
                }
            } else {
                selectIconView.visibility = View.GONE
                selectedOverlay?.visibility = View.GONE
            }

            if (historyEntry?.imageUri != null) {
                contentView.visibility = View.GONE
                imageContainer.visibility = View.VISIBLE
                val file = java.io.File(historyEntry.imageUri)
                if (!file.exists()) {
                    imageView.tag = null
                    imageView.setImageDrawable(null)
                    imageView.contentDescription = null
                } else {
                    imageView.contentDescription = historyEntry.text // "[Image]" or "[Screenshot]"
                    val tag = file.absolutePath
                    imageView.tag = tag
                    imageView.setImageDrawable(null)
                    adapterScope.launch {
                        val bitmap = withContext(Dispatchers.IO) {
                            // a screenshot gives 540 px width, enough for the card; smaller looks pixelated when stretched
                            BitmapUtils.decodeSampledBitmap(file, maxDim = 640)
                        }
                        if (imageView.tag == tag) {
                            imageView.setImageBitmap(bitmap)
                        }
                    }
                }
            } else {
                contentView.visibility = View.VISIBLE
                imageContainer.visibility = View.GONE
                contentView.text = historyEntry?.text?.take(1000) // truncate displayed text for performance reasons
            }
            pinnedIconView.visibility = if (historyEntry?.isPinned == true) View.VISIBLE else View.GONE
            itemView.isSelected = isSelected
            ViewCompat.setStateDescription(
                itemView,
                if (isSelectionMode) itemView.context.getString(
                    if (isSelected) R.string.a11y_selected else R.string.a11y_not_selected
                ) else null
            )
            itemView.contentDescription = clipAccessibilityLabel(historyEntry, isSelected)
        }

        private fun clipAccessibilityLabel(
            entry: ClipboardHistoryEntry?, isSelected: Boolean
        ): String {
            val ctx = itemView.context
            if (entry == null) return ctx.getString(R.string.clipboard_clip_a11y_empty)
            val parts = mutableListOf<String>()
            if (entry.isPinned) parts += ctx.getString(R.string.clipboard_a11y_pinned)
            if (isSelectionMode) parts += ctx.getString(
                if (isSelected) R.string.a11y_selected else R.string.a11y_not_selected
            )
            when {
                entry.imageUri != null ->
                    parts += ctx.getString(R.string.clipboard_a11y_image_clip)
                else -> {
                    val text = entry.text
                    // One-time codes are masked for TalkBack too (last two
                    // digits only, like the paste chip); tap still pastes.
                    val otp = if (text.trim().length <= 64) {
                        ClipClassifier.extractOtp(text)
                    } else null
                    if (otp != null) {
                        parts += ctx.getString(
                            R.string.clipboard_a11y_otp_clip, otp.takeLast(2)
                        )
                    } else if (text.isNotBlank()) {
                        parts += text.take(200)
                    }
                }
            }
            if (!isSelectionMode) parts += ctx.getString(R.string.clipboard_a11y_long_press)
            return parts.joinToString(", ")
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            if (isSelectionMode) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    keyEventListener.onKeyDown(view.tag as Long)
                    view.animate()
                        .scaleX(0.97f)
                        .scaleY(0.97f)
                        .setDuration(90)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (view.scaleX != 1.0f) {
                        view.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(120)
                            .start()
                    }
                }
            }
            return false
        }

        override fun onClick(view: View) {
            val id = view.tag as? Long ?: return
            if (isSelectionMode) {
                toggleSelection(id)
                return
            }
            keyEventListener.onKeyUp(id)
        }

        override fun onLongClick(view: View): Boolean {
            val id = view.tag as? Long ?: return false
            if (isSelectionMode) {
                toggleSelection(id)
                return true
            }
            val entry = getItemById(id) ?: return false
            view.isPressed = false
            return onClipLongClickListener?.invoke(entry, view) ?: false
        }
    }

    // TypeMova Phase 3: snippet card, same layout as a clip card but no pin/select/swipe
    inner class SnippetViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val contentView: TextView = view.findViewById<TextView>(R.id.clipboard_entry_content).apply {
            typeface = itemTypeFace
            setTextColor(itemTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
            maxLines = 4
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        private var current: ClipboardDisplayItem.Snippet? = null

        init {
            view.findViewById<View>(R.id.clipboard_entry_select_icon).visibility = View.GONE
            view.findViewById<View>(R.id.clipboard_entry_selected_overlay)?.visibility = View.GONE
            view.findViewById<View>(R.id.clipboard_entry_pinned_icon).visibility = View.GONE
            view.findViewById<View>(R.id.clipboard_entry_image_container).visibility = View.GONE
            contentView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            view.apply {
                background = createCardBackground(this)
                isHapticFeedbackEnabled = false
                clipToOutline = true
                makeButtonRole(this)
                setOnClickListener {
                    if (isSelectionMode) return@setOnClickListener
                    val snippet = current ?: return@setOnClickListener
                    onSnippetClickListener?.invoke(snippet.item, snippet.imageUri)
                }
            }
            clipboardLayoutParams.setItemProperties(view)
        }

        fun setContent(snippet: ClipboardDisplayItem.Snippet) {
            current = snippet
            val isReply = SnippetSearch.effectiveKind(snippet.item) == SnippetKind.REPLY
            val title = SnippetSearch.displayTitle(snippet.item)
            contentView.text = buildString {
                append(if (isReply) "↩ " else "✂ ")
                append(title)
                if (snippet.imageUri != null) append("  [image]")
                if (snippet.item.body.isNotBlank()) {
                    append("\n")
                    append(snippet.item.body.take(200))
                }
            }
            itemView.contentDescription = itemView.context.getString(
                R.string.clipboard_snippet_a11y,
                itemView.context.getString(
                    if (isReply) R.string.clipboard_a11y_reply else R.string.clipboard_a11y_snippet
                ),
                title,
                snippet.item.body.take(200)
            )
        }
    }
}
