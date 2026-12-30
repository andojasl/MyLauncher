package app.olauncher.widgets.model

/** Matches stored app widget items against what the widget service still knows about them. */
object WidgetReconcile {

    enum class Decision { KEEP, ADOPT_PROVIDER, REMOVE, UNAVAILABLE }

    /**
     * [allocated] is null below API 26, where the host cannot list its ids. [packageInstalled] stays
     * true while the app is disabled or its provider is not loaded yet, so only an uninstall removes.
     */
    data class Facts(
        val allocated: Boolean?,
        val infoProvider: String?,
        val packageInstalled: Boolean,
    )

    data class Result(val items: List<WidgetItem>, val idsToDelete: List<Int>)

    fun decide(
        itemProvider: String,
        allocated: Boolean?,
        infoProvider: String?,
        packageInstalled: Boolean,
    ): Decision = when {
        allocated == false -> Decision.REMOVE
        infoProvider != null -> when {
            infoProvider == itemProvider -> Decision.KEEP
            itemProvider.isBlank() -> Decision.ADOPT_PROVIDER
            else -> Decision.REMOVE
        }
        !packageInstalled -> Decision.REMOVE
        else -> Decision.UNAVAILABLE
    }

    /** [facts] is keyed by item id; app widget items without facts and all panels are kept as they are. */
    fun reconcile(items: List<WidgetItem>, facts: Map<String, Facts>): Result {
        val delete = mutableListOf<Int>()
        val kept = items.mapNotNull { item ->
            val f = (item as? AppWidgetItem)?.let { facts[it.id] } ?: return@mapNotNull item
            when (decide(item.provider, f.allocated, f.infoProvider, f.packageInstalled)) {
                Decision.KEEP, Decision.UNAVAILABLE -> item
                Decision.ADOPT_PROVIDER -> item.copy(provider = f.infoProvider.orEmpty())
                Decision.REMOVE -> {
                    delete += item.appWidgetId
                    null
                }
            }
        }
        return Result(kept, delete)
    }

    fun orphanIds(hostIds: List<Int>, items: List<WidgetItem>, pendingId: Int?): List<Int> {
        val referenced = items.mapNotNullTo(HashSet()) { (it as? AppWidgetItem)?.appWidgetId }
        return hostIds.filter { it !in referenced && it != pendingId }
    }
}
