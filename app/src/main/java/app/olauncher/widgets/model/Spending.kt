package app.olauncher.widgets.model

/** One day's figures as the server returned them. Amounts are minor units (cents). */
data class SpendingSnapshot(
    val today: String,
    val currency: String,
    val spentTodayMinor: Long,
    val spentMonthMinor: Long,
    /**
     * MoneyBudy's daily limit, the income allowance's daily figure, sent once an income is set
     * there. Null when the server did not send one, and then the typed limit is used.
     */
    val dailyLimitMinor: Long? = null,
)

/** The last successful response, kept in the panel's settings so it shows offline. */
data class CachedSpending(val snapshot: SpendingSnapshot, val fetchedAtMillis: Long)

data class SpendingFigures(
    val spentTodayMinor: Long,
    val limitMinor: Long,
    /** limit less today's spending; negative means over. */
    val leftTodayMinor: Long,
    /** dayOfMonth times the limit, less the month's spending; negative means over. */
    val savedMonthMinor: Long,
    /** Today's spending over the limit, clamped to 0..1, for the bar. */
    val spentFraction: Float,
)

sealed interface SpendingOutcome {
    data class Success(val snapshot: SpendingSnapshot) : SpendingOutcome

    /** 401 */
    data object TokenRejected : SpendingOutcome

    /** IOException: no network, DNS, timeout, TLS. */
    data object Unreachable : SpendingOutcome

    /** Any other status, a bad body, or a today mismatch. */
    data object Failed : SpendingOutcome
}

/** In memory state of the view's last attempt; not persisted. */
enum class SpendingStatus { IDLE, LOADING, UNREACHABLE, FAILED, TOKEN_REJECTED }

/** What the status line says. NONE hides it. A refresh in progress over today's figures shows on the refresh button, not here. */
enum class SpendingMessage { NONE, NOT_CONFIGURED, LOADING, UNREACHABLE, FAILED, TOKEN_REJECTED }

data class SpendingScreen(
    /** Null hides the headline figure, bar, spent and saved lines. */
    val figures: SpendingFigures?,
    /** Non null exactly when figures is non null. */
    val currency: String?,
    val message: SpendingMessage,
    /** Append "Updated HH:mm" (the cache's fetchedAt) to the message. */
    val showUpdatedAt: Boolean,
)

object SpendingModel {
    const val DEFAULT_DAILY_LIMIT_MINOR = 3000L

    /** 9,999,999.99, matching parseLimit's 7 integer digits. */
    const val MAX_DAILY_LIMIT_MINOR = 999_999_999L

    /** Response amounts beyond this are rejected, which keeps the arithmetic far from overflow. */
    const val MAX_ABS_AMOUNT_MINOR = 1_000_000_000_000L
    const val REFRESH_INTERVAL_MS = 15 * 60 * 1000L
    const val RETRY_INTERVAL_MS = 60 * 1000L

    private const val KEY_TODAY = "today"
    private const val KEY_CURRENCY = "currency"
    private const val KEY_SPENT_TODAY = "spentTodayMinor"
    private const val KEY_SPENT_MONTH = "spentMonthMinor"
    private const val KEY_DAILY_LIMIT = "dailyLimitMinor"
    private const val KEY_FETCHED_AT = "fetchedAt"

    private val ISO_DAY = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val CURRENCY = Regex("^[A-Z]{3}$")
    private val LIMIT = Regex("^[0-9]{1,7}(\\.[0-9]{1,2})?$")

    fun isoDay(year: Int, month: Int, day: Int): String =
        year.toString().padStart(4, '0') + "-" + month.toString().padStart(2, '0') + "-" +
            day.toString().padStart(2, '0')

    fun isIsoDay(text: String): Boolean {
        if (!ISO_DAY.matches(text)) return false
        val month = text.substring(5, 7).toInt()
        val day = text.substring(8, 10).toInt()
        return month in 1..12 && day in 1..31
    }

    /** Only called on values that passed isIsoDay. */
    fun dayOfMonth(isoDay: String): Int = isoDay.substring(8, 10).toInt()

    fun parseResponse(body: String): SpendingSnapshot? = (parseJson(body) as? Map<*, *>)?.let(::snapshotFrom)

    fun outcome(httpCode: Int, body: String?, requestedToday: String): SpendingOutcome = when (httpCode) {
        200 -> {
            val snapshot = body?.let(::parseResponse)
            // Figures for another day than the one asked for would be shown as today's.
            if (snapshot != null && snapshot.today == requestedToday) SpendingOutcome.Success(snapshot)
            else SpendingOutcome.Failed
        }
        401 -> SpendingOutcome.TokenRejected
        else -> SpendingOutcome.Failed
    }

    fun encodeCache(cache: CachedSpending): String {
        val fields = linkedMapOf<String, Any?>(
            KEY_TODAY to cache.snapshot.today,
            KEY_CURRENCY to cache.snapshot.currency,
            KEY_SPENT_TODAY to cache.snapshot.spentTodayMinor,
            KEY_SPENT_MONTH to cache.snapshot.spentMonthMinor,
            KEY_FETCHED_AT to cache.fetchedAtMillis,
        )
        // Written only when present, so a cache without one reads back as before.
        cache.snapshot.dailyLimitMinor?.let { fields[KEY_DAILY_LIMIT] = it }
        return MiniJson.write(fields)
    }

    fun decodeCache(text: String?): CachedSpending? {
        val map = (text?.let(::parseJson) as? Map<*, *>) ?: return null
        val snapshot = snapshotFrom(map) ?: return null
        val fetchedAt = map[KEY_FETCHED_AT] as? Long ?: return null
        return CachedSpending(snapshot, fetchedAt)
    }

    /**
     * Requires limitMinor >= 0: limitOrDefault guarantees a typed limit above 0, and a server limit
     * of 0 is MoneyBudy saying the fixed costs and goals take the whole income.
     */
    fun figures(snapshot: SpendingSnapshot, limitMinor: Long): SpendingFigures {
        val spentToday = snapshot.spentTodayMinor
        // With no limit at all, any spending fills the bar; no division by zero.
        val fraction = if (limitMinor == 0L) {
            if (spentToday > 0) 1.0 else 0.0
        } else {
            (spentToday.toDouble() / limitMinor).coerceIn(0.0, 1.0)
        }
        return SpendingFigures(
            spentTodayMinor = spentToday,
            limitMinor = limitMinor,
            leftTodayMinor = limitMinor - spentToday,
            savedMonthMinor = dayOfMonth(snapshot.today).toLong() * limitMinor - snapshot.spentMonthMinor,
            spentFraction = fraction.toFloat(),
        )
    }

    /** MoneyBudy's daily limit when the server sent one, else the typed limit. */
    fun effectiveLimit(snapshot: SpendingSnapshot, typedLimitMinor: Long): Long =
        snapshot.dailyLimitMinor ?: typedLimitMinor

    /**
     * The daily limit the last response carried, for the settings field: null when it had none, or
     * when the response is from another day than today, which the panel no longer shows either.
     */
    fun serverLimit(cache: CachedSpending?, today: String): Long? =
        cache?.snapshot?.takeIf { it.today == today }?.dailyLimitMinor

    /**
     * Locale independent on purpose: two decimals, a dot, no grouping, so the panel reads the
     * same on every phone and the tests are deterministic.
     */
    fun formatMoney(minor: Long, currency: String): String {
        val sign = if (minor < 0) "-" else ""
        val amount = formatAmountInput(Math.abs(minor))
        return if (currency == "EUR") "$sign€$amount" else "$sign$amount $currency"
    }

    fun formatAmountInput(minor: Long): String {
        val abs = Math.abs(minor)
        val sign = if (minor < 0) "-" else ""
        return sign + (abs / 100).toString() + "." + (abs % 100).toString().padStart(2, '0')
    }

    fun parseLimit(input: String): Long? {
        val text = input.trim().replace(',', '.')
        if (!LIMIT.matches(text)) return null
        val whole = text.substringBefore('.').toLong()
        val fraction = if (text.contains('.')) text.substringAfter('.').padEnd(2, '0').toLong() else 0L
        val minor = whole * 100 + fraction
        return if (minor > 0) minor else null
    }

    fun limitOrDefault(stored: String?): Long {
        val value = stored?.toLongOrNull() ?: return DEFAULT_DAILY_LIMIT_MINOR
        return if (value in 1..MAX_DAILY_LIMIT_MINOR) value else DEFAULT_DAILY_LIMIT_MINOR
    }

    /**
     * https only: the token travels in a header, and the platform blocks cleartext anyway, so an
     * http address would only fail later with a less clear error.
     */
    fun normaliseSiteUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (text.any { it.isWhitespace() || it == '?' || it == '#' }) return null
        val separator = text.indexOf("://")
        val rest = if (separator < 0) {
            text
        } else {
            if (!text.substring(0, separator).equals("https", ignoreCase = true)) return null
            text.substring(separator + 3)
        }.trimEnd('/')
        if (rest.substringBefore('/').isEmpty()) return null
        return "https://$rest"
    }

    fun normaliseToken(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        return if (text.all { it in '!'..'~' }) text else null
    }

    fun requestUrl(siteUrl: String, today: String): String = "$siteUrl/widget/spending?today=$today"

    /** The one minute limit shared by automatic fetches and the refresh button. */
    fun canAttempt(nowMillis: Long, lastAttemptMillis: Long?): Boolean {
        if (lastAttemptMillis == null) return true
        val elapsed = nowMillis - lastAttemptMillis
        // An attempt in the future, after the clock moved back, does not throttle.
        return elapsed < 0 || elapsed >= RETRY_INTERVAL_MS
    }

    fun attemptAllowedInMillis(nowMillis: Long, lastAttemptMillis: Long?): Long =
        if (lastAttemptMillis == null || canAttempt(nowMillis, lastAttemptMillis)) 0L
        else RETRY_INTERVAL_MS - (nowMillis - lastAttemptMillis)

    /** Automatic fetches only; the refresh button checks canAttempt alone. */
    fun shouldFetch(cache: CachedSpending?, today: String, nowMillis: Long, lastAttemptMillis: Long?): Boolean {
        if (!canAttempt(nowMillis, lastAttemptMillis)) return false
        if (cache == null || cache.snapshot.today != today) return true
        return nowMillis - cache.fetchedAtMillis >= REFRESH_INTERVAL_MS || nowMillis < cache.fetchedAtMillis
    }

    fun screen(
        configured: Boolean,
        cache: CachedSpending?,
        today: String,
        limitMinor: Long,
        status: SpendingStatus,
    ): SpendingScreen {
        if (!configured) return SpendingScreen(null, null, SpendingMessage.NOT_CONFIGURED, false)
        // Yesterday's cache is never shown as today, and neither is its month figure.
        val shown = cache?.snapshot?.takeIf { it.today == today }
        val error = when (status) {
            SpendingStatus.IDLE, SpendingStatus.LOADING -> null
            SpendingStatus.UNREACHABLE -> SpendingMessage.UNREACHABLE
            SpendingStatus.FAILED -> SpendingMessage.FAILED
            SpendingStatus.TOKEN_REJECTED -> SpendingMessage.TOKEN_REJECTED
        }
        return if (shown != null) {
            SpendingScreen(
                figures(shown, effectiveLimit(shown, limitMinor)),
                shown.currency,
                error ?: SpendingMessage.NONE,
                error != null,
            )
        } else {
            SpendingScreen(null, null, error ?: SpendingMessage.LOADING, false)
        }
    }

    private fun parseJson(text: String): Any? = try {
        MiniJson.parse(text)
    } catch (e: IllegalArgumentException) {
        null
    }

    /** The one validator behind both parseResponse and decodeCache, so the two cannot drift. */
    private fun snapshotFrom(map: Map<*, *>): SpendingSnapshot? {
        val today = (map[KEY_TODAY] as? String)?.takeIf(::isIsoDay) ?: return null
        val currency = (map[KEY_CURRENCY] as? String)?.takeIf { CURRENCY.matches(it) } ?: return null
        val spentToday = amount(map[KEY_SPENT_TODAY]) ?: return null
        val spentMonth = amount(map[KEY_SPENT_MONTH]) ?: return null
        // Absent or JSON null: no server limit. Present but not a whole 0..MAX: a bad body.
        val dailyLimit = map[KEY_DAILY_LIMIT]
        val limit = if (dailyLimit == null) {
            null
        } else {
            (dailyLimit as? Long)?.takeIf { it in 0..MAX_DAILY_LIMIT_MINOR } ?: return null
        }
        return SpendingSnapshot(today, currency, spentToday, spentMonth, limit)
    }

    // MiniJson yields Long for integer literals and Double for anything with a dot or an exponent.
    private fun amount(value: Any?): Long? =
        (value as? Long)?.takeIf { it in -MAX_ABS_AMOUNT_MINOR..MAX_ABS_AMOUNT_MINOR }
}
