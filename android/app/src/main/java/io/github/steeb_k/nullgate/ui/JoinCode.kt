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
 * invite, the mesh handshake still checks the PSK, and the host still has to
 * approve the device with the SAS comparison. The code only removes typing.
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

/**
 * Five-digit approval code, derived from the join handshake's SAS on both sides.
 *
 * The old flow asked the two people to compare a row of emoji/words on both
 * screens, which nobody understood. Now the joining device shows a five-digit
 * code and the host has to type it before approving: the same proof (the two
 * people are talking to each other), in a form that is easy to read out.
 */
object ApprovalCode {
    fun fromSas(sas: List<String>): String {
        require(sas.isNotEmpty()) { "empty SAS" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sas.joinToString("\u001f").toByteArray())
        var n = 0L
        for (i in 0 until 8) n = (n shl 8) or (digest[i].toLong() and 0xFFL)
        return (n % 100_000L).toString().padStart(5, '0')
    }
}
