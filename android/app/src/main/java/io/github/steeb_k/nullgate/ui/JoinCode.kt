package io.github.steeb_k.nullgate.ui

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Five-character join codes.
 *
 * A join ticket is far too big to type, so the host publishes the current ticket
 * to a public relay under a random five-character code and the other device only
 * has to type that code. The relay is ntfy.sh (a public HTTP pub/sub service, no
 * account, cached messages): `POST https://ntfy.sh/<topic>` stores the ticket and
 * `GET .../json?poll=1&since=all` reads the newest one back.
 *
 * What protects the network is unchanged: the ticket is still an authenticated
 * invite and the mesh handshake still checks the PSK. Holding the code (or the
 * QR ticket) is enough to join — there is no host approval step any more.
 */
object JoinCode {
    /** No 0/O/1/I/L: the code gets read aloud and typed on another phone. */
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 5
    private const val BASE = "https://ntfy.sh"
    private const val TOPIC_PREFIX = "gvanjoin7"

    /** A fresh random code (spaces and case are ignored when fetching). */
    fun generate(): String = buildString(LENGTH) {
        repeat(LENGTH) { append(ALPHABET.random()) }
    }

    /**
     * A stable code for [ticket]: the same ticket always shows the same code, so
     * closing and reopening "Add friend" (or rotating the screen) does not
     * invalidate the code a friend was already given. It changes only when the
     * ticket itself changes (e.g. the host rotates the peer invite).
     */
    fun forTicket(ticket: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(ticket.trim().toByteArray())
        return buildString(LENGTH) {
            var i = 0
            while (length < LENGTH) {
                val byte = digest[i % digest.size].toInt() and 0xFF
                append(ALPHABET[byte % ALPHABET.length])
                i++
            }
        }
    }

    /** True when [raw] looks like a code rather than a ticket or invite link. */
    fun looksLikeCode(raw: String): Boolean {
        val value = normalise(raw)
        return value.length == LENGTH && value.all { it in ALPHABET }
    }

    fun normalise(raw: String): String =
        raw.trim().uppercase().filter { !it.isWhitespace() && it != '-' }

    private fun topic(code: String): String = "$BASE/$TOPIC_PREFIX${normalise(code)}"

    /** Publish (or refresh) the ticket behind [code]. */
    suspend fun publish(code: String, ticket: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(topic(code)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 10_000
                // Keep it readable for the next few minutes even if the app is killed,
                // but don't leave the network secret lying around for hours.
                setRequestProperty("Cache", "yes")
                setRequestProperty("Firebase", "no")
                setRequestProperty("Priority", "high")
            }
            conn.outputStream.use { it.write(ticket.trim().toByteArray()) }
            val status = conn.responseCode
            conn.disconnect()
            if (status !in 200..299) error("Code relay refused the invite ($status)")
            Log.i("JoinCode", "relay accepted invite (${ticket.length} chars)")
            Unit
        }
    }

    /** The newest ticket published under [code]. */
    suspend fun fetch(code: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${topic(code)}/json?poll=1&since=all").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (status !in 200..299) error("Code relay unreachable ($status)")
            body.lineSequence()
                .mapNotNull { line ->
                    runCatching { JSONObject(line).optString("message") }.getOrNull()
                }
                .lastOrNull { it.isNotBlank() }
                ?.trim()
                ?.takeIf { it.startsWith("ng1") }
                ?: error("No network found for code $code")
        }
    }
}
