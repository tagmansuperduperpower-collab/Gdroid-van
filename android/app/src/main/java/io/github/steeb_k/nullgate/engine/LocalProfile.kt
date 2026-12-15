package io.github.steeb_k.nullgate.engine

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONObject

/**
 * Rebuilt local profile: one small immutable record per device.
 *
 * Host/Guest is assigned by the network from the roster and is never stored or
 * selected here. The app background stays local-only; only display name, bio
 * and the compressed avatar are published to network members.
 */
data class LocalProfile(
    val displayName: String = "",
    val bio: String = "",
    val avatarBase64: String? = null,
    /** Local-only compressed JPEG background; never sent to other members. */
    val backgroundBase64: String? = null,
    /** Local-only looping background video (content URI); never sent to other members. */
    val backgroundVideoUri: String? = null,
)

object LocalProfileStore {
    private const val PREFS = "gdroid_van_profile"
    private const val KEY_PROFILE = "profile_v2"
    private const val LEGACY_KEY = "profile"
    private const val SCHEMA = 2
    private const val MAX_NAME = 32
    private const val MAX_BIO = 120
    private const val MAX_AVATAR_BYTES = 16 * 1024
    private const val MAX_BACKGROUND_BYTES = 256 * 1024

    @Synchronized
    fun load(context: Context): LocalProfile {
        val prefs = prefs(context)
        val current = runCatching { JSONObject(prefs.getString(KEY_PROFILE, null) ?: "") }.getOrNull()
        if (current != null && current.optInt("schema", 0) == SCHEMA) {
            return clean(parse(current)).also { persist(prefs, it) }
        }
        val migrated = runCatching { migrateLegacy(prefs.getString(LEGACY_KEY, null)) }.getOrNull()
            ?: LocalProfile()
        return clean(migrated).also { persist(prefs, it) }
    }

    @Synchronized
    fun save(context: Context, profile: LocalProfile): LocalProfile {
        val prefs = prefs(context)
        val cleaned = clean(profile)
        persist(prefs, cleaned)
        return cleaned
    }

    /** Handles both the single-object legacy record and the v1.9 collection format. */
    private fun migrateLegacy(raw: String?): LocalProfile? {
        if (raw.isNullOrBlank()) return null
        val json = JSONObject(raw)
        val source = json.optJSONArray("profiles")?.let { array ->
            val activeId = json.optString("activeId")
            var chosen: JSONObject? = null
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (chosen == null) chosen = item
                if (activeId.isNotBlank() && item.optString("id") == activeId) {
                    chosen = item
                    break
                }
            }
            chosen
        } ?: json
        if (source == null) return null
        return LocalProfile(
            displayName = source.optString("displayName"),
            bio = source.optString("bio"),
            avatarBase64 = source.optString("avatarBase64").ifBlank { null },
            backgroundBase64 = source.optString("backgroundBase64").ifBlank { null },
            backgroundVideoUri = source.optString("backgroundVideoUri").ifBlank { null },
        )
    }

    private fun parse(json: JSONObject) = LocalProfile(
        displayName = json.optString("displayName"),
        bio = json.optString("bio"),
        avatarBase64 = json.optString("avatarBase64").ifBlank { null },
        backgroundBase64 = json.optString("backgroundBase64").ifBlank { null },
        backgroundVideoUri = json.optString("backgroundVideoUri").ifBlank { null },
    )

    private fun clean(profile: LocalProfile) = profile.copy(
        displayName = profile.displayName.trim().take(MAX_NAME),
        bio = profile.bio.trim().take(MAX_BIO),
        avatarBase64 = profile.avatarBase64?.takeIf { decodedSize(it) in 0..MAX_AVATAR_BYTES },
        backgroundBase64 = profile.backgroundBase64?.takeIf { decodedSize(it) in 0..MAX_BACKGROUND_BYTES },
        backgroundVideoUri = profile.backgroundVideoUri?.takeIf { it.isNotBlank() },
    )

    private fun decodedSize(encoded: String): Int =
        runCatching { Base64.decode(encoded, Base64.DEFAULT).size }.getOrDefault(-1)

    private fun persist(prefs: SharedPreferences, profile: LocalProfile) {
        val json = JSONObject()
            .put("schema", SCHEMA)
            .put("displayName", profile.displayName)
            .put("bio", profile.bio)
            .putOpt("avatarBase64", profile.avatarBase64)
            .putOpt("backgroundBase64", profile.backgroundBase64)
            .putOpt("backgroundVideoUri", profile.backgroundVideoUri)
        prefs.edit().putString(KEY_PROFILE, json.toString()).commit()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
