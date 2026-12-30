package app.olauncher.widgets.model

/** Reads and writes widget_items.json. Decoding is tolerant: bad entries are skipped, not fatal. */
object WidgetItemsCodec {
    const val VERSION = 1

    private const val KIND_PANEL = "panel"
    private const val KIND_APP_WIDGET = "app_widget"

    fun encode(items: List<WidgetItem>): String {
        val entries = items.map { item ->
            when (item) {
                is PanelItem -> linkedMapOf(
                    "id" to item.id,
                    "kind" to KIND_PANEL,
                    "heightDp" to item.heightDp,
                    "panelType" to item.panelType,
                    "settings" to item.settings,
                )
                is AppWidgetItem -> linkedMapOf(
                    "id" to item.id,
                    "kind" to KIND_APP_WIDGET,
                    "heightDp" to item.heightDp,
                    "appWidgetId" to item.appWidgetId,
                    "provider" to item.provider,
                )
            }
        }
        return MiniJson.write(linkedMapOf("version" to VERSION, "items" to entries))
    }

    /** Null only when the whole file is unreadable. Any version is decoded best effort. */
    fun decode(text: String): List<WidgetItem>? {
        val root = try {
            MiniJson.parse(text)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (root !is Map<*, *>) return null
        val entries = root["items"] as? List<*> ?: return null
        val seen = HashSet<String>()
        val items = ArrayList<WidgetItem>()
        for (entry in entries) {
            val item = decodeItem(entry as? Map<*, *> ?: continue) ?: continue
            if (seen.add(item.id)) items.add(item)
        }
        return items
    }

    private fun decodeItem(entry: Map<*, *>): WidgetItem? {
        val id = (entry["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val heightDp = decodeHeight(entry["heightDp"])
        return when (entry["kind"]) {
            KIND_PANEL -> {
                val panelType = entry["panelType"] as? String ?: return null
                val settings = (entry["settings"] as? Map<*, *>).orEmpty().entries
                    .mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
                    .toMap()
                PanelItem(id, heightDp, panelType, settings)
            }
            KIND_APP_WIDGET -> {
                val appWidgetId = (entry["appWidgetId"] as? Long)
                    ?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() ?: return null
                AppWidgetItem(id, heightDp, appWidgetId, entry["provider"] as? String ?: "")
            }
            else -> null
        }
    }

    private fun decodeHeight(value: Any?): Int {
        val raw = when (value) {
            is Long -> value.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
            is Double -> if (value.isNaN()) return WidgetItems.DEFAULT_HEIGHT_DP else value.toInt()
            else -> return WidgetItems.DEFAULT_HEIGHT_DP
        }
        return WidgetItems.clampHeight(raw, WidgetItems.MIN_HEIGHT_DP, WidgetItems.MAX_HEIGHT_DP)
    }
}
