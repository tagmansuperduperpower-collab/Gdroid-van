package io.github.steeb_k.nullgate.ui

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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

    /** True when [raw] looks like a code rather than a ticket or invite link. */
    fun looksLikeCode(raw: String): Boolean {
        val value = normalise(raw)
        return value.length == LENGTH && value.all { it in ALPHABET }
    }

    fun normalise(raw: String): String =
        raw.trim().uppercase().filter { !it.isWhitespace() && it != '-' }

    private fun topic(code: String): String = "$BASE/$TOPIC_PREFIX${normalise(code)}"

    /** Publish (or refresh) the ticket behind [code]. */
    fun publish(code: String, ticket: String): Result<Unit> = runCatching {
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
    }

    /** The newest ticket published under [code]. */
    fun fetch(code: String): Result<String> = runCatching {
        val conn = (URL("${topic(code)}/json?poll=1&since=all").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val status = conn.responseCode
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
