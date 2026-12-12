package io.github.steeb_k.nullgate.ui

import android.net.Uri

/**
 * Human-shareable invitation wrapper around the existing authenticated join ticket.
 * The ticket remains the only admission credential; this URI only makes it easier to
 * move through QR, messaging and Android's share sheet.
 */
data class FriendInvite(
    val ticket: String,
    val networkName: String? = null,
    val hostName: String? = null,
)

object InviteLink {
    private const val SCHEME = "gvan"
    private const val AUTHORITY = "invite"
    private const val TICKET_PREFIX = "ng1"

    fun build(ticket: String, networkName: String, hostName: String): String =
        Uri.Builder()
            .scheme(SCHEME)
            .authority(AUTHORITY)
            .appendQueryParameter("ticket", ticket.trim())
            .appendQueryParameter("network", networkName.trim())
            .appendQueryParameter("host", hostName.trim())
            .build()
            .toString()

    /** Accepts our deep link or a raw ng1 ticket for QR backward compatibility. */
    fun parse(raw: String): FriendInvite? {
        val value = raw.trim()
        if (value.startsWith(TICKET_PREFIX)) {
            return value.takeIf { it.length > TICKET_PREFIX.length }?.let { FriendInvite(it) }
        }
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
        if (!uri.scheme.equals(SCHEME, ignoreCase = true) ||
            !uri.host.equals(AUTHORITY, ignoreCase = true)
        ) return null
        val ticket = uri.getQueryParameter("ticket")?.trim().orEmpty()
        if (!ticket.startsWith(TICKET_PREFIX) || ticket.length <= TICKET_PREFIX.length) return null
        return FriendInvite(
            ticket = ticket,
            networkName = uri.getQueryParameter("network")?.trim()?.takeIf { it.isNotEmpty() },
            hostName = uri.getQueryParameter("host")?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}
