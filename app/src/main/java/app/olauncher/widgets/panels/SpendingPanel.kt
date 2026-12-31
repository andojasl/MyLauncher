package app.olauncher.widgets.panels

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import app.olauncher.R
import app.olauncher.databinding.DialogSpendingSettingsBinding
import app.olauncher.helper.createDialog
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.showToast
import app.olauncher.widgets.model.CachedSpending
import app.olauncher.widgets.model.SpendingMessage
import app.olauncher.widgets.model.SpendingModel
import app.olauncher.widgets.model.SpendingOutcome
import app.olauncher.widgets.model.SpendingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

/**
 * Today's spending against a daily limit, from the user's own MoneyBudy backend. It fetches only
 * while the Widgets page is showing; see HANDOVER.md, Spending panel.
 */
object SpendingPanel : Panel {
    private const val KEY_SITE_URL = "site_url"
    private const val KEY_TOKEN = "token"

    /** Long as a string, minor units. */
    private const val KEY_LIMIT = "daily_limit_minor"

    /** SpendingModel.encodeCache JSON. */
    private const val KEY_CACHE = "cache"

    /** MoneyBudy's Android applicationId (apps/native/app.json); a constant, not a setting. */
    private const val MONEYBUDY_PACKAGE = "com.moneybudy.app"

    override val id = "spending"
    override val title = R.string.panel_spending
    override val defaultHeightDp = 160
    override val minHeightDp = 112
    override val hasSettings = true

    override fun createView(context: Context, settings: PanelSettings): View = SpendingView(context, settings)

    override fun showSettings(anchor: View, current: Map<String, String>, onSave: (Map<String, String>) -> Unit) {
        val context = anchor.context
        var binding: DialogSpendingSettingsBinding? = null
        // MoneyBudy's limit, once an income is set there, replaces the typed one and locks the field.
        // The typed limit is kept, so it comes back if the income is cleared on the server.
        // Only today's response: yesterday's limit belongs to figures the panel no longer shows.
        val serverLimit = SpendingModel.serverLimit(SpendingModel.decodeCache(current[KEY_CACHE]), localToday())
        val dialog = context.createDialog(
            title = R.string.panel_spending,
            action = R.string.panel_spending_save,
            onAction = { binding?.let { save(context, it, current, onSave, serverLimit != null) } },
        ) { container ->
            DialogSpendingSettingsBinding.inflate(LayoutInflater.from(container.context), container, false)
                .also { binding = it }.root
        }
        binding?.apply {
            siteUrlField.setText(current[KEY_SITE_URL] ?: "")
            if (serverLimit != null) {
                limitField.setText(SpendingModel.formatAmountInput(serverLimit))
                limitField.isEnabled = false
                limitLabel.setText(R.string.panel_spending_limit_from_moneybudy)
            } else {
                limitField.setText(SpendingModel.formatAmountInput(SpendingModel.limitOrDefault(current[KEY_LIMIT])))
            }
            // The token is never prefilled or shown; an empty field keeps the stored one.
            tokenField.setHint(
                if (current[KEY_TOKEN].isNullOrEmpty()) R.string.panel_spending_token_hint
                else R.string.panel_spending_token_saved_hint,
            )
        }
        dialog.showRespectingStatusBar()
    }

    /** The device's calendar day, the one the panel asks the server about. */
    private fun localToday(): String {
        val calendar = Calendar.getInstance()
        return SpendingModel.isoDay(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** A field that does not validate keeps its previous value and adds its message. */
    private fun save(
        context: Context,
        binding: DialogSpendingSettingsBinding,
        current: Map<String, String>,
        onSave: (Map<String, String>) -> Unit,
        limitFromServer: Boolean,
    ) {
        val messages = mutableListOf<String>()
        var result = current

        val url = SpendingModel.normaliseSiteUrl(binding.siteUrlField.text?.toString().orEmpty())
        if (url != null) result = result + (KEY_SITE_URL to url)
        else messages += context.getString(R.string.panel_spending_invalid_url)

        val tokenText = binding.tokenField.text?.toString().orEmpty().trim()
        if (tokenText.isNotEmpty()) {
            val token = SpendingModel.normaliseToken(tokenText)
            if (token != null) result = result + (KEY_TOKEN to token)
            else messages += context.getString(R.string.panel_spending_invalid_token)
        }

        // A locked field shows MoneyBudy's limit, which is not the user's to save.
        if (!limitFromServer) {
            val limit = SpendingModel.parseLimit(binding.limitField.text?.toString().orEmpty())
            if (limit != null) result = result + (KEY_LIMIT to limit.toString())
            else messages += context.getString(R.string.panel_spending_invalid_limit)
        }

        // Cached figures may belong to another account or deployment.
        if (result[KEY_SITE_URL] != current[KEY_SITE_URL] || result[KEY_TOKEN] != current[KEY_TOKEN])
            result = result - KEY_CACHE

        onSave(result)
        if (messages.isNotEmpty()) context.showToast(messages.joinToString("\n"))
    }

    private class SpendingView(context: Context, private val settings: PanelSettings) : LinearLayout(context) {
        private val headline = AppCompatTextView(context).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        private val refreshButton = AppCompatTextView(context).apply {
            TextViewCompat.setTextAppearance(this, R.style.TextSmall)
            setText(R.string.panel_spending_refresh)
            minHeight = 48.dpToPx()
            minWidth = 48.dpToPx()
            // Start padding only, so the label lines up with the panel's end padding like the edit bar's.
            setPadding(16.dpToPx(), 0, 0, 0)
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            contentDescription = context.getString(R.string.panel_spending_refresh_description)
        }
        private val bar = SpendingBar(context)
        private val spentLine = smallLine(context, R.style.TextSmall)
        private val savedLine = smallLine(context, R.style.TextSmall)
        private val statusLine = smallLine(context, R.style.TextSmallLight)

        private var cache: CachedSpending? = SpendingModel.decodeCache(settings[KEY_CACHE])
        private var status = SpendingStatus.IDLE
        private var lastAttemptMillis: Long? = null
        private var scope: CoroutineScope? = null
        private var job: Job? = null
        private var lifecycle: Lifecycle? = null
        private var headlineLarge: Boolean? = null
        // When the minute ends, retry if the page is showing: a fetch cancelled by a detach, or a day
        // change inside the minute, would otherwise leave "Loading" with no request coming.
        private val reenable = Runnable {
            if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) refresh(manual = false) else render()
        }

        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                render()
                if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) refresh(manual = false)
            }
        }

        // ON_RESUME of the fragment's view lifecycle means the Widgets page is the visible page.
        private val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh(manual = false)
        }

        init {
            orientation = VERTICAL
            setPadding(24.dpToPx(), 8.dpToPx(), 24.dpToPx(), 8.dpToPx())
            gravity = Gravity.TOP or Gravity.START

            val topRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = 48.dpToPx()
                addView(headline, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(refreshButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            }
            addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(
                bar,
                LayoutParams(LayoutParams.MATCH_PARENT, 2.dpToPx()).apply {
                    topMargin = 8.dpToPx()
                    bottomMargin = 8.dpToPx()
                },
            )
            addView(spentLine, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(savedLine, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(statusLine, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

            setOnClickListener { openMoneyBudy() }
            // TalkBack reads the child lines and offers "double tap to open MoneyBudy";
            // a contentDescription on the root would hide the figures.
            ViewCompat.replaceAccessibilityAction(
                this,
                AccessibilityActionCompat.ACTION_CLICK,
                context.getString(R.string.panel_spending_open_app),
                null,
            )
            // A disabled clickable view still consumes its touches, so a press on the dimmed
            // button never falls through to the panel's tap. Never set isClickable false here.
            refreshButton.setOnClickListener { refresh(manual = true) }
        }

        private fun siteUrl() = settings[KEY_SITE_URL]
        private fun token() = settings[KEY_TOKEN]
        private fun configured() = !siteUrl().isNullOrEmpty() && !token().isNullOrEmpty()
        private fun limit() = SpendingModel.limitOrDefault(settings[KEY_LIMIT])

        private fun deviceToday(): String = localToday()

        private fun render() {
            val configured = configured()
            val screen = SpendingModel.screen(configured, cache, deviceToday(), limit(), status)
            val figures = screen.figures
            val currency = screen.currency
            val message = messageText(screen.message, screen.showUpdatedAt)

            if (figures != null && currency != null) {
                setHeadlineLarge(true)
                val left = figures.leftTodayMinor
                headline.text = if (left >= 0) {
                    context.getString(R.string.panel_spending_left, SpendingModel.formatMoney(left, currency))
                } else {
                    context.getString(R.string.panel_spending_over_today, SpendingModel.formatMoney(-left, currency))
                }
                bar.fraction = figures.spentFraction
                spentLine.text = context.getString(
                    R.string.panel_spending_spent,
                    SpendingModel.formatMoney(figures.spentTodayMinor, currency),
                    SpendingModel.formatMoney(figures.limitMinor, currency),
                )
                val saved = figures.savedMonthMinor
                savedLine.text = if (saved >= 0) {
                    context.getString(R.string.panel_spending_saved, SpendingModel.formatMoney(saved, currency))
                } else {
                    context.getString(R.string.panel_spending_over_month, SpendingModel.formatMoney(-saved, currency))
                }
                bar.isVisible = true
                spentLine.isVisible = true
                savedLine.isVisible = true
                statusLine.text = message
                statusLine.isVisible = message != null
            } else {
                // The message takes the headline's place, so the top row is never an empty band.
                setHeadlineLarge(false)
                headline.text = message
                bar.isVisible = false
                spentLine.isVisible = false
                savedLine.isVisible = false
                statusLine.isVisible = false
            }

            renderRefreshButton(configured)
        }

        private fun renderRefreshButton(configured: Boolean) {
            refreshButton.isVisible = configured
            removeCallbacks(reenable)
            val now = System.currentTimeMillis()
            when {
                job?.isActive == true -> {
                    refreshButton.setText(R.string.panel_spending_refreshing)
                    refreshButton.contentDescription = context.getString(R.string.panel_spending_refreshing_description)
                    refreshButton.isEnabled = false
                    refreshButton.alpha = 0.4f
                }
                !SpendingModel.canAttempt(now, lastAttemptMillis) -> {
                    refreshButton.setText(R.string.panel_spending_refresh)
                    refreshButton.contentDescription = context.getString(R.string.panel_spending_refresh_description)
                    refreshButton.isEnabled = false
                    refreshButton.alpha = 0.4f
                    postDelayed(reenable, SpendingModel.attemptAllowedInMillis(now, lastAttemptMillis))
                }
                else -> {
                    refreshButton.setText(R.string.panel_spending_refresh)
                    refreshButton.contentDescription = context.getString(R.string.panel_spending_refresh_description)
                    refreshButton.isEnabled = true
                    refreshButton.alpha = 1f
                }
            }
        }

        // Both styles share the text colour, so the appearance is only reapplied when it changes.
        private fun setHeadlineLarge(large: Boolean) {
            if (large == headlineLarge) return
            TextViewCompat.setTextAppearance(headline, if (large) R.style.TextLarge else R.style.TextSmall)
            headlineLarge = large
        }

        private fun messageText(message: SpendingMessage, showUpdatedAt: Boolean): String? {
            val res = when (message) {
                SpendingMessage.NONE -> return null
                SpendingMessage.NOT_CONFIGURED -> R.string.panel_spending_not_configured
                SpendingMessage.LOADING -> R.string.panel_spending_loading
                SpendingMessage.UNREACHABLE -> R.string.panel_spending_unreachable
                SpendingMessage.FAILED -> R.string.panel_spending_failed
                SpendingMessage.TOKEN_REJECTED -> R.string.panel_spending_token_rejected
            }
            val text = context.getString(res)
            val fetchedAt = cache?.fetchedAtMillis
            if (!showUpdatedAt || fetchedAt == null) return text
            // Follows the phone's 12 or 24 hour setting.
            val time = DateFormat.getTimeFormat(context).format(Date(fetchedAt))
            return context.getString(R.string.panel_spending_with_time, text, time)
        }

        /**
         * Automatic fetches follow shouldFetch; the button skips the 15 minute interval but keeps
         * the one minute limit after any attempt.
         */
        private fun refresh(manual: Boolean) {
            val url = siteUrl()
            val key = token()
            if (url.isNullOrEmpty() || key.isNullOrEmpty()) return render()
            if (job?.isActive == true) return
            val scope = scope ?: return
            val today = deviceToday()
            val now = System.currentTimeMillis()
            val allowed = if (manual) SpendingModel.canAttempt(now, lastAttemptMillis)
            else SpendingModel.shouldFetch(cache, today, now, lastAttemptMillis)
            if (!allowed) return render()
            lastAttemptMillis = now
            status = SpendingStatus.LOADING
            job = scope.launch {
                status = when (val outcome = SpendingClient.fetch(url, key, today)) {
                    is SpendingOutcome.Success -> {
                        val fresh = CachedSpending(outcome.snapshot, System.currentTimeMillis())
                        cache = fresh
                        // A quiet, debounced save. A settings save removes this view first, which
                        // cancels the scope, so stale settings are never written back.
                        settings.put(KEY_CACHE, SpendingModel.encodeCache(fresh))
                        SpendingStatus.IDLE
                    }
                    SpendingOutcome.TokenRejected -> SpendingStatus.TOKEN_REJECTED
                    SpendingOutcome.Unreachable -> SpendingStatus.UNREACHABLE
                    SpendingOutcome.Failed -> SpendingStatus.FAILED
                }
                // The job is still active while its own body runs; clear it so the button leaves "Refreshing".
                job = null
                render()
            }
            // After launch, so the button already sees the active job.
            render()
        }

        private fun openMoneyBudy() {
            val intent = context.packageManager.getLaunchIntentForPackage(MONEYBUDY_PACKAGE)
            if (intent == null) {
                context.showToast(R.string.panel_spending_app_missing)
                return
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                // Uninstalled or disabled between the lookup and the start.
                context.showToast(R.string.panel_spending_app_missing)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            scope = MainScope()
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            context.registerReceiver(receiver, filter)
            val owner = findViewTreeLifecycleOwner()
            if (owner != null) {
                lifecycle = owner.lifecycle
                // Adding to a resumed lifecycle replays ON_RESUME, which covers a panel added or
                // rebuilt while the page is showing.
                owner.lifecycle.addObserver(observer)
            } else {
                refresh(manual = false)
            }
            render()
        }

        override fun onDetachedFromWindow() {
            lifecycle?.removeObserver(observer)
            lifecycle = null
            context.unregisterReceiver(receiver)
            removeCallbacks(reenable)
            scope?.cancel()
            scope = null
            job = null
            if (status == SpendingStatus.LOADING) status = SpendingStatus.IDLE
            super.onDetachedFromWindow()
        }

        private companion object {
            fun smallLine(context: Context, style: Int) = AppCompatTextView(context).apply {
                TextViewCompat.setTextAppearance(this, style)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
        }
    }

    /** A 2dp line: today's spending against the limit, in the text colour. */
    private class SpendingBar(context: Context) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = context.getColorFromAttr(R.attr.primaryColor)
        }
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = context.getColorFromAttr(R.attr.primaryColor)
            alpha = 77
        }

        var fraction: Float = 0f
            set(value) {
                field = value
                invalidate()
            }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRect(0f, 0f, w, h, track)
            val filled = w * fraction
            if (layoutDirection == LAYOUT_DIRECTION_RTL) canvas.drawRect(w - filled, 0f, w, h, fill)
            else canvas.drawRect(0f, 0f, filled, h, fill)
        }
    }
}
