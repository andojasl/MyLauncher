package app.olauncher.widgets.model

/** List operations on the Widgets page items. Each returns a new list; an unknown id is a no-op. */
object WidgetItems {
    const val MIN_HEIGHT_DP = 48
    const val MAX_HEIGHT_DP = 2000
    const val DEFAULT_HEIGHT_DP = 160
    const val RESIZE_STEP_DP = 48

    fun add(items: List<WidgetItem>, item: WidgetItem, index: Int = items.size): List<WidgetItem> {
        if (items.any { it.id == item.id }) return items
        return items.toMutableList().apply { add(index.coerceIn(0, items.size), item) }
    }

    fun remove(items: List<WidgetItem>, id: String): List<WidgetItem> = items.filterNot { it.id == id }

    fun moveUp(items: List<WidgetItem>, id: String): List<WidgetItem> {
        val index = items.indexOfFirst { it.id == id }
        return if (index > 0) swap(items, index, index - 1) else items
    }

    fun moveDown(items: List<WidgetItem>, id: String): List<WidgetItem> {
        val index = items.indexOfFirst { it.id == id }
        return if (index >= 0 && index < items.lastIndex) swap(items, index, index + 1) else items
    }

    fun resize(
        items: List<WidgetItem>,
        id: String,
        deltaDp: Int,
        minDp: Int = MIN_HEIGHT_DP,
        maxDp: Int = MAX_HEIGHT_DP,
    ): List<WidgetItem> = items.map {
        if (it.id == id) it.withHeight(clampHeight(it.heightDp + deltaDp, minDp, maxDp)) else it
    }

    /** The upper bound never drops below [min], so min > max yields min. */
    fun clampHeight(heightDp: Int, min: Int, max: Int): Int = heightDp.coerceIn(min, maxOf(min, max))

    fun updateSettings(items: List<WidgetItem>, id: String, settings: Map<String, String>): List<WidgetItem> =
        items.map { if (it.id == id && it is PanelItem) it.copy(settings = settings) else it }

    fun canMoveUp(items: List<WidgetItem>, id: String): Boolean = items.indexOfFirst { it.id == id } > 0

    fun canMoveDown(items: List<WidgetItem>, id: String): Boolean {
        val index = items.indexOfFirst { it.id == id }
        return index >= 0 && index < items.lastIndex
    }

    fun canGrow(heightDp: Int, maxDp: Int): Boolean = heightDp < maxDp

    fun canShrink(heightDp: Int, minDp: Int): Boolean = heightDp > minDp

    private fun swap(items: List<WidgetItem>, i: Int, j: Int): List<WidgetItem> =
        items.toMutableList().apply {
            val tmp = this[i]
            this[i] = this[j]
            this[j] = tmp
        }
}
