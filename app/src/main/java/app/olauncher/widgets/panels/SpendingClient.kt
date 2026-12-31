package app.olauncher.widgets.panels

import android.util.Log
import app.olauncher.widgets.model.SpendingModel
import app.olauncher.widgets.model.SpendingOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** The Spending panel's one request to the MoneyBudy backend. */
object SpendingClient {
    private const val TAG = "SpendingClient"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_BODY_BYTES = 16 * 1024

    /**
     * Redirects are not followed: the Authorization header must not travel to another host, and a
     * Convex site URL never redirects, so a 3xx counts as Failed. The blocking read cannot be
     * interrupted; the timeouts bound how long it outlives a cancelled caller.
     */
    suspend fun fetch(siteUrl: String, token: String, today: String): SpendingOutcome =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val opened = URL(SpendingModel.requestUrl(siteUrl, today)).openConnection() as HttpURLConnection
                connection = opened
                opened.requestMethod = "GET"
                opened.connectTimeout = CONNECT_TIMEOUT_MS
                opened.readTimeout = READ_TIMEOUT_MS
                opened.useCaches = false
                opened.instanceFollowRedirects = false
                opened.setRequestProperty("Authorization", "Bearer $token")
                opened.setRequestProperty("Accept", "application/json")
                val code = opened.responseCode
                val body = if (code == 200) {
                    opened.inputStream.use(::readCapped) ?: return@withContext SpendingOutcome.Failed
                } else {
                    null
                }
                SpendingModel.outcome(code, body, today)
            } catch (e: IOException) {
                // Never the URL's query, the token, headers or the body.
                Log.w(TAG, "Spending request failed: ${e.javaClass.simpleName}")
                SpendingOutcome.Unreachable
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                // A bad body or an unexpected client error must not take the launcher down.
                Log.w(TAG, "Spending request failed: ${e.javaClass.simpleName}")
                SpendingOutcome.Failed
            } catch (e: StackOverflowError) {
                // MiniJson recurses per nesting level, and a 16 KB body can nest deeply.
                Log.w(TAG, "Spending response too deeply nested")
                SpendingOutcome.Failed
            } finally {
                connection?.disconnect()
            }
        }

    /** Null when the body is larger than MAX_BODY_BYTES. */
    private fun readCapped(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > MAX_BODY_BYTES) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
