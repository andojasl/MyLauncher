package app.olauncher.widgets.hosted

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.os.UserManagerCompat
import app.olauncher.widgets.WidgetItemStore
import app.olauncher.widgets.model.AppWidgetItem
import app.olauncher.widgets.model.WidgetReconcile

/** The launcher's single AppWidgetHost, one per process. Call from the main thread only. */
class WidgetHost private constructor(private val app: Context) {

    val manager: AppWidgetManager = AppWidgetManager.getInstance(app)
    val host: AppWidgetHost = LauncherAppWidgetHost(app)
    var providersChanged: (() -> Unit)? = null
    var orphansChecked = false

    private var listeningCount = 0

    private inner class LauncherAppWidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?) =
            WidgetHostView(context)

        override fun onProvidersChanged() {
            providersChanged?.invoke()
        }
    }

    fun start() {
        if (listeningCount++ == 0) runCatching { host.startListening() }.onFailure { Log.w(TAG, "startListening failed", it) }
    }

    fun stop() {
        if (listeningCount > 0 && --listeningCount == 0) {
            runCatching { host.stopListening() }.onFailure { Log.w(TAG, "stopListening failed", it) }
        }
    }

    fun deleteId(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    fun createView(ctx: Context, item: AppWidgetItem): Pair<WidgetHostView, AppWidgetProviderInfo>? {
        val info = manager.getAppWidgetInfo(item.appWidgetId) ?: return null
        return runCatching { host.createView(ctx, item.appWidgetId, info) as WidgetHostView to info }
            .onFailure { Log.w(TAG, "createView failed for ${item.provider}", it) }
            .getOrNull()
    }

    fun isUserUnlocked() = UserManagerCompat.isUserUnlocked(app)

    fun hostIds(): List<Int>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { host.appWidgetIds.toList() }.getOrNull()
        else null

    fun reconcile(store: WidgetItemStore) {
        if (!isUserUnlocked()) return
        val widgets = store.items.filterIsInstance<AppWidgetItem>()
        if (widgets.isEmpty()) return
        val allocated = hostIds()?.toHashSet()
        val facts = widgets.associate { item ->
            val info = manager.getAppWidgetInfo(item.appWidgetId)
            item.id to WidgetReconcile.Facts(
                allocated = allocated?.contains(item.appWidgetId),
                infoProvider = info?.provider?.flattenToString(),
                packageInstalled = info != null || isInstalled(item.provider),
            )
        }
        val result = WidgetReconcile.reconcile(store.items, facts)
        if (result.items != store.items) store.update { result.items }
        result.idsToDelete.forEach { deleteId(it) }
    }

    // Disabled packages are still found; only a package missing for this user throws.
    private fun isInstalled(provider: String): Boolean {
        val pkg = ComponentName.unflattenFromString(provider)?.packageName ?: return false
        return try {
            app.packageManager.getApplicationInfo(pkg, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Once per process: frees ids the host holds that no item uses, such as ones left by a killed add flow. */
    fun cleanOrphans(store: WidgetItemStore, pendingId: Int?) {
        // Items that failed to load may still reference these ids; the corrupt copy must stay restorable.
        if (orphansChecked || store.loadFailed || !isUserUnlocked()) return
        val ids = hostIds() ?: return
        orphansChecked = true
        WidgetReconcile.orphanIds(ids, store.items, pendingId).forEach { deleteId(it) }
    }

    companion object {
        private const val TAG = "WidgetHost"

        /** Never change: every bound appWidgetId belongs to this host. */
        const val HOST_ID = 1

        // Holds only the application context.
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: WidgetHost? = null

        fun get(context: Context): WidgetHost =
            instance ?: synchronized(this) {
                instance ?: WidgetHost(context.applicationContext).also { instance = it }
            }
    }
}
