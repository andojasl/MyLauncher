package app.olauncher.widgets

import android.graphics.Rect
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.TextViewCompat
import app.olauncher.R
import app.olauncher.databinding.FragmentWidgetsBinding
import app.olauncher.databinding.ItemWidgetRowBinding
import app.olauncher.helper.createDialog
import app.olauncher.helper.dpToPx
import app.olauncher.helper.hideKeyboard
import app.olauncher.helper.showPopupMenu
import app.olauncher.ui.BaseFragment
import app.olauncher.widgets.model.PanelItem
import app.olauncher.widgets.model.WidgetItem
import app.olauncher.widgets.model.WidgetItems
import app.olauncher.widgets.panels.Panel
import app.olauncher.widgets.panels.PanelSettings
import app.olauncher.widgets.panels.Panels
import java.util.UUID

class WidgetsFragment : BaseFragment() {

    private var _binding: FragmentWidgetsBinding? = null
    private val binding get() = _binding!!

    private lateinit var store: WidgetItemStore
    private lateinit var backCallback: OnBackPressedCallback
    private val rows = mutableMapOf<String, Row>()
    private var editMode = false
    private var watchedEditor: EditText? = null

    // New lines typed while the IME is up would otherwise go behind it; one instance so it attaches once.
    private val cursorWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            val scroll = _binding?.scroll ?: return
            val editor = scroll.findFocus() as? EditText ?: return
            val imeVisible = ViewCompat.getRootWindowInsets(scroll)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (imeVisible) scroll.post { keepCursorVisible(editor) }
        }
    }

    private class Row(val binding: ItemWidgetRowBinding, val panel: Panel?) {
        var content: View? = null
        val unavailable get() = panel == null
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentWidgetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        store = WidgetItemStore.get(requireContext())
        store.listener = ::render

        ViewCompat.setOnApplyWindowInsetsListener(binding.scroll) { scroll, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            scroll.updatePadding(top = bars.top + 24.dpToPx(), bottom = maxOf(bars.bottom, ime))
            val editor = scroll.findFocus() as? EditText
            // Waits for the relayout with the new bottom padding; before it the scroll range still ends behind the IME.
            if (editor != null && ime > 0) {
                binding.scroll.doOnLayout { keepCursorVisible(editor) }
                watchEditor(editor)
            }
            insets
        }

        val enterOnLongClick = View.OnLongClickListener {
            enterEditMode()
            true
        }
        binding.emptySpace.setOnLongClickListener(enterOnLongClick)
        binding.footer.setOnLongClickListener(enterOnLongClick)
        binding.emptyHint.setOnLongClickListener(enterOnLongClick)
        binding.emptyHint.setOnClickListener { enterEditMode() }
        binding.editLabel.setOnClickListener { enterEditMode() }
        binding.doneLabel.setOnClickListener { exitEditMode() }
        binding.addLabel.setOnClickListener { showAddMenu() }

        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = exitEditMode()
        }
        render()
    }

    private fun watchEditor(editor: EditText) {
        watchedEditor?.removeTextChangedListener(cursorWatcher)
        editor.addTextChangedListener(cursorWatcher)
        watchedEditor = editor
    }

    // NestedScrollView ignores its bottom padding when bringing a rectangle on screen, so the
    // cursor line is scrolled above the IME by hand.
    private fun keepCursorVisible(editor: EditText) {
        editor.bringPointIntoView(editor.selectionEnd)
        val scroll = _binding?.scroll ?: return
        val layout = editor.layout ?: return
        val line = layout.getLineForOffset(editor.selectionEnd)
        val cursor = Rect(0, layout.getLineTop(line), 0, layout.getLineBottom(line))
        cursor.offset(0, editor.totalPaddingTop)
        scroll.offsetDescendantRectToMyCoords(editor, cursor)
        val dy = cursor.bottom - (scroll.scrollY + scroll.height - scroll.paddingBottom)
        if (dy > 0) scroll.scrollBy(0, dy)
    }

    // Added on resume, like PagerFragment, so it sits above MainActivity's and PagerFragment's callbacks.
    override fun onResume() {
        super.onResume()
        requireActivity().onBackPressedDispatcher.addCallback(backCallback)
    }

    override fun onPause() {
        exitEditMode()
        store.flush()
        backCallback.remove()
        super.onPause()
    }

    private fun render() {
        val items = store.items
        val ids = items.mapTo(HashSet()) { it.id }
        rows.keys.filter { it !in ids }.forEach { id ->
            rows.remove(id)?.let { binding.itemList.removeView(it.binding.root) }
        }
        items.forEachIndexed { index, item ->
            val row = rows.getOrPut(item.id) { createRow(item) }
            val params = row.binding.itemContent.layoutParams
            val height = item.heightDp.dpToPx()
            if (params.height != height) {
                params.height = height
                row.binding.itemContent.layoutParams = params
            }
            val root = row.binding.root
            if (binding.itemList.getChildAt(index) !== root) {
                binding.itemList.removeView(root)
                binding.itemList.addView(root, index)
            }
        }
        applyEditUi()
    }

    private fun createRow(item: WidgetItem): Row {
        val panel = (item as? PanelItem)?.let { Panels.find(it.panelType) }
        val row = Row(ItemWidgetRowBinding.inflate(layoutInflater, binding.itemList, false), panel)
        val id = item.id
        row.binding.title.setText(panel?.title ?: R.string.widgets_unavailable)
        row.binding.settingsLabel.isVisible = panel?.hasSettings == true
        row.binding.upLabel.setOnClickListener { store.update { WidgetItems.moveUp(it, id) } }
        row.binding.downLabel.setOnClickListener { store.update { WidgetItems.moveDown(it, id) } }
        row.binding.shorterLabel.setOnClickListener { resize(row, id, -WidgetItems.RESIZE_STEP_DP) }
        row.binding.tallerLabel.setOnClickListener { resize(row, id, WidgetItems.RESIZE_STEP_DP) }
        row.binding.removeLabel.setOnClickListener { confirmAndRemove(row, id) }
        row.binding.settingsLabel.setOnClickListener { showSettings(row, id) }
        setContent(row, item)
        return row
    }

    private fun setContent(row: Row, item: WidgetItem) {
        row.content?.let { row.binding.itemContent.removeView(it) }
        val content = createContent(item)
        // Index 0 keeps the edit shield above the content.
        row.binding.itemContent.addView(
            content, 0,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        row.content = content
    }

    private fun createContent(item: WidgetItem): View {
        val ctx = requireContext()
        val panel = (item as? PanelItem)?.let { Panels.find(it.panelType) }
        if (item is PanelItem && panel != null) {
            return panel.createView(ctx, PanelSettings(item.settings) { store.updateSettingsQuietly(item.id, it) })
        }
        return TextView(ctx).apply {
            TextViewCompat.setTextAppearance(this, R.style.TextSmall)
            setPadding(24.dpToPx(), 8.dpToPx(), 24.dpToPx(), 8.dpToPx())
            setText(R.string.widgets_unavailable)
        }
    }

    private fun resize(row: Row, id: String, deltaDp: Int) {
        val min = row.panel?.minHeightDp ?: WidgetItems.MIN_HEIGHT_DP
        val max = viewportMaxDp()
        store.update { WidgetItems.resize(it, id, deltaDp, min, max) }
    }

    private fun viewportMaxDp(): Int {
        val scroll = binding.scroll
        if (scroll.height == 0) return WidgetItems.MAX_HEIGHT_DP
        val density = resources.displayMetrics.density
        return ((scroll.height - scroll.paddingTop - scroll.paddingBottom) / density).toInt()
    }

    private fun confirmAndRemove(row: Row, id: String) {
        val item = store.items.firstOrNull { it.id == id } ?: return
        if (item is PanelItem && row.panel?.confirmRemoval(item.settings) == true) {
            requireContext().createDialog(
                title = R.string.widgets_remove_note,
                action = R.string.remove,
                onAction = { remove(id) },
            ).showRespectingStatusBar()
        } else remove(id)
    }

    private fun remove(id: String) {
        val item = store.items.firstOrNull { it.id == id } ?: return
        store.update { WidgetItems.remove(it, id) }
        onItemRemoved(item)
    }

    @Suppress("UNUSED_PARAMETER")
    private fun onItemRemoved(item: WidgetItem) {
        // Milestone 4 deletes the item's appWidgetId here.
    }

    private fun showSettings(row: Row, id: String) {
        val panel = row.panel ?: return
        val item = store.items.firstOrNull { it.id == id } as? PanelItem ?: return
        panel.showSettings(row.binding.settingsLabel, item.settings) { settings ->
            store.update { WidgetItems.updateSettings(it, id, settings) }
            val updated = store.items.firstOrNull { it.id == id } ?: return@showSettings
            if (rows[id] === row) setContent(row, updated)
        }
    }

    private fun showAddMenu() {
        binding.addLabel.showPopupMenu(
            configure = { menu -> Panels.all.forEachIndexed { i, panel -> menu.add(0, i, i, panel.title) } },
        ) { menuItem ->
            val panel = Panels.all.getOrNull(menuItem.itemId) ?: return@showPopupMenu
            val item = PanelItem(UUID.randomUUID().toString(), panel.defaultHeightDp, panel.id)
            store.update { WidgetItems.add(it, item) }
            val row = rows[item.id] ?: return@showPopupMenu
            val scroll = binding.scroll
            scroll.post { scroll.smoothScrollTo(0, row.binding.root.top) }
        }
    }

    private fun applyEditUi() {
        val items = store.items
        val maxDp = viewportMaxDp()
        for (item in items) {
            val row = rows[item.id] ?: continue
            val b = row.binding
            b.root.isVisible = editMode || !row.unavailable
            b.editBar.isVisible = editMode
            b.editShield.isVisible = editMode
            b.upLabel.setActive(WidgetItems.canMoveUp(items, item.id))
            b.downLabel.setActive(WidgetItems.canMoveDown(items, item.id))
            b.shorterLabel.setActive(WidgetItems.canShrink(item.heightDp, row.panel?.minHeightDp ?: WidgetItems.MIN_HEIGHT_DP))
            b.tallerLabel.setActive(WidgetItems.canGrow(item.heightDp, maxDp))
        }
        binding.emptyHint.isVisible = items.isEmpty() && !editMode
        binding.editLabel.isVisible = items.isNotEmpty() && !editMode
        binding.addLabel.isVisible = editMode
        binding.doneLabel.isVisible = editMode
        backCallback.isEnabled = editMode
    }

    // text_colors_default has no disabled state, so disabled labels are dimmed instead.
    private fun View.setActive(active: Boolean) {
        isEnabled = active
        alpha = if (active) 1f else 0.4f
    }

    private fun enterEditMode() {
        if (editMode) return
        editMode = true
        view?.findFocus()?.hideKeyboard()
        // In touch mode clearFocus leaves nothing focused, so the IME keeps its connection to the
        // note and key events still reach it under the shield. Focusing the container ends that.
        binding.content.requestFocus()
        applyEditUi()
    }

    private fun exitEditMode() {
        if (!editMode) return
        editMode = false
        applyEditUi()
    }

    override fun onDestroyView() {
        watchedEditor?.removeTextChangedListener(cursorWatcher)
        watchedEditor = null
        store.listener = null
        rows.clear()
        super.onDestroyView()
        _binding = null
    }
}
