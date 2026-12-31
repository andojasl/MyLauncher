package app.olauncher.widgets.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingTest {

    private val body = """{"today":"2026-12-30","currency":"EUR","spentTodayMinor":1240,"spentMonthMinor":50000}"""
    private val snapshot = SpendingSnapshot("2026-12-30", "EUR", 1240, 50000)
    private val now = 10_000_000L

    private fun bodyWith(field: String, value: String?): String {
        val fields = linkedMapOf(
            "today" to "\"2026-12-30\"",
            "currency" to "\"EUR\"",
            "spentTodayMinor" to "1240",
            "spentMonthMinor" to "50000",
        )
        if (value == null) fields.remove(field) else fields[field] = value
        return fields.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }
    }

    private fun cache(today: String = "2026-12-30", fetchedAt: Long = now) =
        CachedSpending(snapshot.copy(today = today), fetchedAt)

    @Test
    fun `isoDay pads month and day`() {
        assertEquals("2026-01-05", SpendingModel.isoDay(2026, 1, 5))
        assertEquals("2026-12-30", SpendingModel.isoDay(2026, 12, 30))
    }

    @Test
    fun `isIsoDay checks shape and ranges`() {
        assertTrue(SpendingModel.isIsoDay("2026-12-30"))
        listOf("2026-1-05", "2026-13-01", "2026-00-10", "2026-12-32", "2026-12-00", "20261230", "", "2026-12-30 ")
            .forEach { assertFalse(it, SpendingModel.isIsoDay(it)) }
    }

    @Test
    fun `dayOfMonth reads the day`() {
        assertEquals(30, SpendingModel.dayOfMonth("2026-12-30"))
        assertEquals(1, SpendingModel.dayOfMonth("2026-02-01"))
    }

    @Test
    fun `parseResponse reads a valid body`() {
        assertEquals(snapshot, SpendingModel.parseResponse(body))
    }

    @Test
    fun `parseResponse ignores extra fields and accepts negative amounts`() {
        assertEquals(snapshot, SpendingModel.parseResponse(bodyWith("extra", "[1,{\"a\":2}]")))
        assertEquals(snapshot.copy(spentTodayMinor = -500), SpendingModel.parseResponse(bodyWith("spentTodayMinor", "-500")))
    }

    @Test
    fun `parseResponse rejects bad bodies`() {
        val bad = listOf(
            bodyWith("today", null),
            bodyWith("currency", null),
            bodyWith("spentTodayMinor", null),
            bodyWith("spentMonthMinor", null),
            bodyWith("spentTodayMinor", "\"100\""),
            bodyWith("spentTodayMinor", "1.5"),
            bodyWith("spentTodayMinor", "1e3"),
            bodyWith("currency", "\"eur\""),
            bodyWith("currency", "\"EURO\""),
            bodyWith("today", "\"2026-1-5\""),
            "[$body]",
            "{",
            "",
            bodyWith("spentMonthMinor", "1000000000001"),
        )
        bad.forEach { assertNull(it, SpendingModel.parseResponse(it)) }
    }

    @Test
    fun `parseResponse accepts the largest amount`() {
        assertEquals(
            snapshot.copy(spentMonthMinor = 1_000_000_000_000L),
            SpendingModel.parseResponse(bodyWith("spentMonthMinor", "1000000000000")),
        )
    }

    @Test
    fun `outcome maps status and body`() {
        assertEquals(SpendingOutcome.Success(snapshot), SpendingModel.outcome(200, body, "2026-12-30"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(200, body, "2026-12-31"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(200, "garbage", "2026-12-30"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(200, null, "2026-12-30"))
        assertEquals(SpendingOutcome.TokenRejected, SpendingModel.outcome(401, null, "2026-12-30"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(400, null, "2026-12-30"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(500, null, "2026-12-30"))
        assertEquals(SpendingOutcome.Failed, SpendingModel.outcome(302, null, "2026-12-30"))
    }

    @Test
    fun `cache round trips and rejects bad input`() {
        val cached = CachedSpending(snapshot, 1_767_000_000_000L)
        assertEquals(cached, SpendingModel.decodeCache(SpendingModel.encodeCache(cached)))
        assertNull(SpendingModel.decodeCache(null))
        assertNull(SpendingModel.decodeCache(""))
        assertNull(SpendingModel.decodeCache("{"))
        assertNull(SpendingModel.decodeCache(body))
        assertNull(SpendingModel.decodeCache(bodyWith("fetchedAt", "\"1767000000000\"")))
    }

    @Test
    fun `figures within the limit`() {
        val figures = SpendingModel.figures(snapshot, 3000)
        assertEquals(1240, figures.spentTodayMinor)
        assertEquals(3000, figures.limitMinor)
        assertEquals(1760, figures.leftTodayMinor)
        assertEquals(40000, figures.savedMonthMinor)
        assertEquals(0.41333f, figures.spentFraction, 0.0001f)
    }

    @Test
    fun `figures at and over the limit and with refunds`() {
        val over = SpendingModel.figures(snapshot.copy(spentTodayMinor = 3450), 3000)
        assertEquals(-450, over.leftTodayMinor)
        assertEquals(1.0f, over.spentFraction, 0f)

        val exact = SpendingModel.figures(snapshot.copy(spentTodayMinor = 3000), 3000)
        assertEquals(0, exact.leftTodayMinor)
        assertEquals(1.0f, exact.spentFraction, 0f)

        val refund = SpendingModel.figures(snapshot.copy(spentTodayMinor = -500), 3000)
        assertEquals(3500, refund.leftTodayMinor)
        assertEquals(0.0f, refund.spentFraction, 0f)
    }

    @Test
    fun `figures saved this month`() {
        assertEquals(-2000, SpendingModel.figures(snapshot.copy(today = "2026-12-01", spentMonthMinor = 5000), 3000).savedMonthMinor)
        assertEquals(93000, SpendingModel.figures(snapshot.copy(today = "2026-12-31", spentMonthMinor = 0), 3000).savedMonthMinor)
    }

    @Test
    fun `formatMoney is locale independent`() {
        assertEquals("€12.40", SpendingModel.formatMoney(1240, "EUR"))
        assertEquals("€0.05", SpendingModel.formatMoney(5, "EUR"))
        assertEquals("€0.00", SpendingModel.formatMoney(0, "EUR"))
        assertEquals("-€2.00", SpendingModel.formatMoney(-200, "EUR"))
        assertEquals("€1234.00", SpendingModel.formatMoney(123400, "EUR"))
        assertEquals("12.40 USD", SpendingModel.formatMoney(1240, "USD"))
        assertEquals("-0.01 USD", SpendingModel.formatMoney(-1, "USD"))
    }

    @Test
    fun `formatAmountInput has no symbol`() {
        assertEquals("30.00", SpendingModel.formatAmountInput(3000))
        assertEquals("0.05", SpendingModel.formatAmountInput(5))
    }

    @Test
    fun `parseLimit converts to minor units`() {
        assertEquals(3000L, SpendingModel.parseLimit("30"))
        assertEquals(3050L, SpendingModel.parseLimit("30.5"))
        assertEquals(3050L, SpendingModel.parseLimit("30,50"))
        assertEquals(1200L, SpendingModel.parseLimit(" 12 "))
        assertEquals(1L, SpendingModel.parseLimit("0.01"))
        assertEquals(999_999_999L, SpendingModel.parseLimit("9999999.99"))
        listOf("", "0", "0.00", "-5", "30.555", "abc", "12345678", "1.2.3", ".5")
            .forEach { assertNull(it, SpendingModel.parseLimit(it)) }
    }

    @Test
    fun `limitOrDefault falls back to the default`() {
        assertEquals(3000L, SpendingModel.limitOrDefault(null))
        assertEquals(3000L, SpendingModel.limitOrDefault("abc"))
        assertEquals(3000L, SpendingModel.limitOrDefault("0"))
        assertEquals(3000L, SpendingModel.limitOrDefault("-1"))
        assertEquals(3000L, SpendingModel.limitOrDefault("1000000000"))
        assertEquals(4500L, SpendingModel.limitOrDefault("4500"))
    }

    @Test
    fun `normaliseSiteUrl accepts https addresses`() {
        assertEquals("https://moneybudy-1.convex.site", SpendingModel.normaliseSiteUrl("moneybudy-1.convex.site"))
        assertEquals("https://x.convex.site", SpendingModel.normaliseSiteUrl("https://x.convex.site/"))
        assertEquals("https://x.convex.site", SpendingModel.normaliseSiteUrl("HTTPS://x.convex.site"))
        assertEquals("https://x.convex.site", SpendingModel.normaliseSiteUrl("  https://x.convex.site  "))
        assertEquals("https://x.example/api", SpendingModel.normaliseSiteUrl("https://x.example/api"))
    }

    @Test
    fun `normaliseSiteUrl rejects other input`() {
        listOf(
            "", "http://x.convex.site", "ftp://x", "https://", "https:///path", "https://a b",
            "https://x.site?a=1", "https://x.site#f",
        ).forEach { assertNull(it, SpendingModel.normaliseSiteUrl(it)) }
    }

    @Test
    fun `normaliseToken keeps visible ascii only`() {
        assertEquals("abc.DEF-123_~", SpendingModel.normaliseToken(" abc.DEF-123_~ \n"))
        listOf("", "   ", "ab cd", "ab\ncd", "tökén").forEach { assertNull(it, SpendingModel.normaliseToken(it)) }
    }

    @Test
    fun `requestUrl appends the route and day`() {
        assertEquals(
            "https://x.convex.site/widget/spending?today=2026-12-30",
            SpendingModel.requestUrl("https://x.convex.site", "2026-12-30"),
        )
    }

    @Test
    fun `shouldFetch follows the interval and the retry limit`() {
        val today = "2026-12-30"
        assertTrue(SpendingModel.shouldFetch(null, today, now, null))
        assertFalse(SpendingModel.shouldFetch(null, today, now, now - 30_000))
        assertTrue(SpendingModel.shouldFetch(null, today, now, now - 61_000))
        assertFalse(SpendingModel.shouldFetch(cache(fetchedAt = now - 5 * 60_000), today, now, null))
        assertTrue(SpendingModel.shouldFetch(cache(fetchedAt = now - 15 * 60_000), today, now, null))
        assertTrue(SpendingModel.shouldFetch(cache(today = "2026-12-29", fetchedAt = now - 60_000), today, now, null))
        assertTrue(SpendingModel.shouldFetch(cache(fetchedAt = now + 60_000), today, now, null))
        assertTrue(SpendingModel.shouldFetch(null, today, now, now + 60_000))
    }

    @Test
    fun `canAttempt and attemptAllowedInMillis`() {
        assertTrue(SpendingModel.canAttempt(now, null))
        assertEquals(0L, SpendingModel.attemptAllowedInMillis(now, null))
        assertFalse(SpendingModel.canAttempt(now, now - 30_000))
        assertEquals(30_000L, SpendingModel.attemptAllowedInMillis(now, now - 30_000))
        assertTrue(SpendingModel.canAttempt(now, now - 60_000))
        assertEquals(0L, SpendingModel.attemptAllowedInMillis(now, now - 60_000))
        assertTrue(SpendingModel.canAttempt(now, now + 10_000))
        assertEquals(0L, SpendingModel.attemptAllowedInMillis(now, now + 10_000))

        // The refresh button skips the 15 minute interval, not the one minute limit.
        val recent = cache(fetchedAt = now - 60_000)
        assertFalse(SpendingModel.shouldFetch(recent, "2026-12-30", now, now - 61_000))
        assertTrue(SpendingModel.canAttempt(now, now - 61_000))
    }

    @Test
    fun `screen when not configured`() {
        val screen = SpendingModel.screen(false, cache(), "2026-12-30", 3000, SpendingStatus.IDLE)
        assertNull(screen.figures)
        assertNull(screen.currency)
        assertEquals(SpendingMessage.NOT_CONFIGURED, screen.message)
        assertFalse(screen.showUpdatedAt)
    }

    @Test
    fun `screen without a cache`() {
        val today = "2026-12-30"
        assertEquals(SpendingMessage.LOADING, SpendingModel.screen(true, null, today, 3000, SpendingStatus.IDLE).message)
        assertEquals(SpendingMessage.LOADING, SpendingModel.screen(true, null, today, 3000, SpendingStatus.LOADING).message)
        val unreachable = SpendingModel.screen(true, null, today, 3000, SpendingStatus.UNREACHABLE)
        assertNull(unreachable.figures)
        assertEquals(SpendingMessage.UNREACHABLE, unreachable.message)
        assertFalse(unreachable.showUpdatedAt)
    }

    @Test
    fun `screen with today's cache`() {
        val today = "2026-12-30"
        val idle = SpendingModel.screen(true, cache(), today, 3000, SpendingStatus.IDLE)
        assertNotNull(idle.figures)
        assertEquals("EUR", idle.currency)
        assertEquals(SpendingMessage.NONE, idle.message)
        assertFalse(idle.showUpdatedAt)

        val loading = SpendingModel.screen(true, cache(), today, 3000, SpendingStatus.LOADING)
        assertNotNull(loading.figures)
        assertEquals(SpendingMessage.NONE, loading.message)

        val unreachable = SpendingModel.screen(true, cache(), today, 3000, SpendingStatus.UNREACHABLE)
        assertNotNull(unreachable.figures)
        assertEquals(SpendingMessage.UNREACHABLE, unreachable.message)
        assertTrue(unreachable.showUpdatedAt)

        val rejected = SpendingModel.screen(true, cache(), today, 3000, SpendingStatus.TOKEN_REJECTED)
        assertNotNull(rejected.figures)
        assertEquals(SpendingMessage.TOKEN_REJECTED, rejected.message)
        assertTrue(rejected.showUpdatedAt)
    }

    @Test
    fun `screen with another day's cache shows no figures`() {
        val yesterday = SpendingModel.screen(true, cache(today = "2026-12-29"), "2026-12-30", 3000, SpendingStatus.FAILED)
        assertNull(yesterday.figures)
        assertNull(yesterday.currency)
        assertEquals(SpendingMessage.FAILED, yesterday.message)
        assertFalse(yesterday.showUpdatedAt)

        val later = SpendingModel.screen(true, cache(today = "2026-12-31"), "2026-12-30", 3000, SpendingStatus.IDLE)
        assertNull(later.figures)
    }

    @Test
    fun `parseResponse reads an optional daily limit`() {
        assertEquals(snapshot, SpendingModel.parseResponse(body))
        assertEquals(snapshot.copy(dailyLimitMinor = 2500), SpendingModel.parseResponse(bodyWith("dailyLimitMinor", "2500")))
        assertEquals(snapshot.copy(dailyLimitMinor = 0), SpendingModel.parseResponse(bodyWith("dailyLimitMinor", "0")))
        assertEquals(snapshot, SpendingModel.parseResponse(bodyWith("dailyLimitMinor", "null")))
    }

    @Test
    fun `parseResponse rejects a bad daily limit`() {
        listOf("-1", "25.5", "\"2500\"", (SpendingModel.MAX_DAILY_LIMIT_MINOR + 1).toString())
            .forEach { assertNull(it, SpendingModel.parseResponse(bodyWith("dailyLimitMinor", it))) }
    }

    @Test
    fun `cache round trips the daily limit`() {
        val cached = CachedSpending(snapshot.copy(dailyLimitMinor = 2500), now)
        assertEquals(cached, SpendingModel.decodeCache(SpendingModel.encodeCache(cached)))
        assertEquals(cache(), SpendingModel.decodeCache(SpendingModel.encodeCache(cache())))
        assertEquals(2500L, SpendingModel.serverLimit(cached, "2026-12-30"))
        assertNull(SpendingModel.serverLimit(cache(), "2026-12-30"))
        assertNull(SpendingModel.serverLimit(null, "2026-12-30"))
    }

    @Test
    fun `serverLimit ignores a cached response from another day`() {
        val yesterday = CachedSpending(snapshot.copy(dailyLimitMinor = 2500), now)
        assertNull(SpendingModel.serverLimit(yesterday, "2026-12-31"))
    }

    @Test
    fun `effectiveLimit prefers the server`() {
        assertEquals(2500L, SpendingModel.effectiveLimit(snapshot.copy(dailyLimitMinor = 2500), 3000))
        assertEquals(0L, SpendingModel.effectiveLimit(snapshot.copy(dailyLimitMinor = 0), 3000))
        assertEquals(3000L, SpendingModel.effectiveLimit(snapshot, 3000))
    }

    @Test
    fun `figures with a zero limit`() {
        val spent = SpendingModel.figures(snapshot, 0)
        assertEquals(-1240L, spent.leftTodayMinor)
        assertEquals(1.0f, spent.spentFraction, 0f)
        assertEquals(0.0f, SpendingModel.figures(snapshot.copy(spentTodayMinor = 0), 0).spentFraction, 0f)
    }

    @Test
    fun `screen uses the server limit over the typed one`() {
        val withServer = CachedSpending(snapshot.copy(dailyLimitMinor = 2500), now)
        assertEquals(2500L, SpendingModel.screen(true, withServer, "2026-12-30", 3000, SpendingStatus.IDLE).figures?.limitMinor)
        assertEquals(3000L, SpendingModel.screen(true, cache(), "2026-12-30", 3000, SpendingStatus.IDLE).figures?.limitMinor)
    }
}
