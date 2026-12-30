package app.olauncher.widgets.hosted

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import androidx.core.content.edit
import app.olauncher.R
import app.olauncher.helper.showToast
import app.olauncher.widgets.WidgetItemStore
import app.olauncher.widgets.model.AddFlow
import app.olauncher.widgets.model.AddFlowEffect
import app.olauncher.widgets.model.AddFlowEvent
import app.olauncher.widgets.model.AddFlowState
import app.olauncher.widgets.model.AppWidgetItem
import app.olauncher.widgets.model.ProviderSize
import app.olauncher.widgets.model.WidgetItems
import app.olauncher.widgets.model.WidgetSizing
import java.util.UUID
import kotlin.math.ceil

/**
 * Runs [AddFlow] against the widget service. The state survives process death in its own
 * preferences file, so a bind or configure result delivered to a new process still completes.
 */
object WidgetAddFlow {
    const val REQUEST_BIND = 1201
    const val REQUEST_CONFIGURE = 1202
    const val REQUEST_RECONFIGURE = 1203

    private const val TAG = "WidgetAddFlow"
    private const val PREFS = "widget_add_flow"
    private const val KEY_STATE = "state"
    private const val KEY_ID = "id"
    private const val KEY_PROVIDER = "provider"
    private const val KEY_HEIGHT = "height"
    private const val KEY_CONFIGURE = "configure"
    private const val KEY_TOKEN = "token"
    private const val STATE_BINDING = "binding"
    private const val STATE_CONFIGURING = "configuring"

    private val processToken = UUID.randomUUID().toString()
    private var state: AddFlowState? = null
    private var stateToken: String? = null

    // Only needed to launch the bind screen right after allocation, never after process death.
    private var bindRequest: Pair<AppWidgetProviderInfo, Bundle>? = null

    var onAdded: ((String) -> Unit)? = null

    fun pendingId(context: Context): Int? = AddFlow.pendingId(state(context))

    fun start(activity: Activity, info: AppWidgetProviderInfo, widthDp: Int, viewportDp: Int) {
        val widgetHost = WidgetHost.get(activity)
        val heightDp = WidgetSizing.defaultDp(providerSize(info, activity.resources.displayMetrics.density), viewportDp)
        val id = runCatching { widgetHost.host.allocateAppWidgetId() }.getOrElse {
            Log.w(TAG, "allocateAppWidgetId failed", it)
            activity.showToast(R.string.widgets_add_failed)
            return
        }
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putParcelableArrayList(
                    AppWidgetManager.OPTION_APPWIDGET_SIZES,
                    arrayListOf(SizeF(widthDp.toFloat(), heightDp.toFloat())),
                )
            }
        }
        val bound = runCatching {
            widgetHost.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, options)
        }.getOrDefault(false)
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        val needsConfigure = info.configure != null && !optional
        bindRequest = info to options
        dispatch(activity, AddFlowEvent.Allocated(id, info.provider.flattenToString(), heightDp, needsConfigure, bound))
        bindRequest = null
    }

    fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int) {
        val ok = { resultCode == Activity.RESULT_OK && isBound(activity) }
        when (requestCode) {
            REQUEST_BIND -> dispatch(activity, AddFlowEvent.BindResult(ok()))
            REQUEST_CONFIGURE -> dispatch(activity, AddFlowEvent.ConfigureResult(ok()))
        }
    }

    /** A flow saved by an earlier process whose result never arrived is cleaned up here. */
    fun abandonIfStale(activity: Activity) {
        if (state(activity) != AddFlowState.Idle && stateToken != processToken) {
            dispatch(activity, AddFlowEvent.Abandoned)
        }
    }

    fun reconfigure(activity: Activity, appWidgetId: Int) {
        launchConfigure(activity, appWidgetId, REQUEST_RECONFIGURE)
    }

    private fun isBound(context: Context): Boolean {
        val id = pendingId(context) ?: return false
        return WidgetHost.get(context).manager.getAppWidgetInfo(id) != null
    }

    private fun dispatch(activity: Activity, event: AddFlowEvent) {
        val (next, effects) = AddFlow.next(state(activity), event)
        save(activity, next)
        effects.forEach { run(activity, it) }
    }

    private fun run(activity: Activity, effect: AddFlowEffect) {
        when (effect) {
            AddFlowEffect.LaunchBind -> {
                val (info, options) = bindRequest ?: return dispatch(activity, AddFlowEvent.LaunchFailed)
                val id = pendingId(activity) ?: return
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
                if (!launch(activity) {
                        @Suppress("DEPRECATION")
                        activity.startActivityForResult(intent, REQUEST_BIND)
                    }) dispatch(activity, AddFlowEvent.LaunchFailed)
            }
            is AddFlowEffect.LaunchConfigure ->
                if (!launchConfigure(activity, effect.id, REQUEST_CONFIGURE)) dispatch(activity, AddFlowEvent.LaunchFailed)
            is AddFlowEffect.Commit -> {
                val itemId = UUID.randomUUID().toString()
                val item = AppWidgetItem(itemId, effect.heightDp, effect.id, effect.provider)
                WidgetItemStore.get(activity).update { WidgetItems.add(it, item) }
                onAdded?.invoke(itemId)
            }
            is AddFlowEffect.Delete -> WidgetHost.get(activity).deleteId(effect.id)
        }
    }

    private fun launchConfigure(activity: Activity, id: Int, requestCode: Int): Boolean = launch(activity) {
        WidgetHost.get(activity).host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null)
    }

    private inline fun launch(activity: Activity, block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Widget screen not found", e)
        activity.showToast(R.string.widgets_add_failed)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Widget screen not allowed", e)
        activity.showToast(R.string.widgets_add_failed)
        false
    }

    private fun state(context: Context): AddFlowState = state ?: load(context).also { state = it }

    private fun load(context: Context): AddFlowState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        stateToken = prefs.getString(KEY_TOKEN, null)
        val id = prefs.getInt(KEY_ID, 0)
        val provider = prefs.getString(KEY_PROVIDER, null).orEmpty()
        val height = prefs.getInt(KEY_HEIGHT, WidgetItems.DEFAULT_HEIGHT_DP)
        return when (prefs.getString(KEY_STATE, null)) {
            STATE_BINDING -> AddFlowState.Binding(id, provider, height, prefs.getBoolean(KEY_CONFIGURE, false))
            STATE_CONFIGURING -> AddFlowState.Configuring(id, provider, height)
            else -> AddFlowState.Idle
        }
    }

    private fun save(context: Context, next: AddFlowState) {
        state = next
        stateToken = processToken
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) {
            clear()
            when (next) {
                AddFlowState.Idle -> Unit
                is AddFlowState.Binding -> {
                    putString(KEY_STATE, STATE_BINDING)
                    putInt(KEY_ID, next.id)
                    putString(KEY_PROVIDER, next.provider)
                    putInt(KEY_HEIGHT, next.heightDp)
                    putBoolean(KEY_CONFIGURE, next.needsConfigure)
                    putString(KEY_TOKEN, processToken)
                }
                is AddFlowState.Configuring -> {
                    putString(KEY_STATE, STATE_CONFIGURING)
                    putInt(KEY_ID, next.id)
                    putString(KEY_PROVIDER, next.provider)
                    putInt(KEY_HEIGHT, next.heightDp)
                    putString(KEY_TOKEN, processToken)
                }
            }
        }
    }

    fun providerSize(info: AppWidgetProviderInfo, density: Float): ProviderSize {
        fun dp(px: Int) = if (px <= 0) 0 else ceil(px / density).toInt()
        val s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return ProviderSize(
            minHeightDp = dp(info.minHeight),
            minResizeHeightDp = dp(info.minResizeHeight),
            maxResizeHeightDp = if (s) dp(info.maxResizeHeight) else 0,
            targetCellHeight = if (s) info.targetCellHeight else 0,
            resizesVertically = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
        )
    }
}
