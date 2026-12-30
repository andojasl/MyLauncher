package app.olauncher.widgets.model

/** Provider heights in dp; 0 means not declared. */
data class ProviderSize(
    val minHeightDp: Int,
    val minResizeHeightDp: Int,
    val maxResizeHeightDp: Int,
    val targetCellHeight: Int,
    val resizesVertically: Boolean,
)

object WidgetSizing {

    fun minDp(s: ProviderSize): Int {
        val m = if (s.resizesVertically && s.minResizeHeightDp > 0) {
            if (s.minHeightDp == 0) s.minResizeHeightDp else minOf(s.minResizeHeightDp, s.minHeightDp)
        } else s.minHeightDp
        return maxOf(WidgetItems.MIN_HEIGHT_DP, m)
    }

    fun maxDp(s: ProviderSize, viewportDp: Int): Int =
        if (s.resizesVertically && s.maxResizeHeightDp > 0) minOf(viewportDp, maxOf(minDp(s), s.maxResizeHeightDp))
        else viewportDp

    fun defaultDp(s: ProviderSize, viewportDp: Int): Int {
        // Launcher3's cell height convention: n cells span 70n - 30 dp.
        val cells = if (s.targetCellHeight > 0) 70 * s.targetCellHeight - 30 else 0
        val base = maxOf(s.minHeightDp, cells)
        return WidgetItems.clampHeight(base, minDp(s), maxDp(s, viewportDp))
    }
}
