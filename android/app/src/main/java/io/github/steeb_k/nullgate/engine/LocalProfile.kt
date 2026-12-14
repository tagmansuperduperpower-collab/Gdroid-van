package io.github.steeb_k.nullgate.engine

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.util.UUID

/** Local editor record; the active record is also published as a signed shared profile. */
data class LocalProfile(
    val id: String = "",
    val displayName: String = "",
    val kind: ProfileKind = ProfileKind.GUEST,
    val emoji: String = "",
    val bio: String = "",
    val avatarBase64: String? = null,
    /** Local-only compressed JPEG background; never included in the shared profile. */
    val backgroundBase64: String? = null,
)

enum class ProfileKind(val label: String) {
    HOST("Host"),
    GUEST("Guest"),
}

data class LocalProfileSnapshot(val profiles: List<LocalProfile>, val activeId: String) {
    val active: LocalProfile
        get() = profiles.firstOrNull { it.id == activeId } ?: profiles.first()
}

object LocalProfileStore {
    private const val PREFS = "gdroid_van_profile"
    private const val KEY_PROFILE = "profile"
    private const val SCHEMA = 3

    @Synchronized
    fun load(context: Context): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILE, null)
        val parsed = parseCollection(raw)
        val snapshot = parsed ?: migrateLegacy(raw) ?: defaultSnapshot(context)
        val normalized = normalize(snapshot, context)
        if (parsed == null || raw == null || !isCurrent(raw) || parsed.profiles.size != normalized.profiles.size) {
            persist(prefs, normalized)
        }
        return normalized
    }

    @Synchronized
    fun upsert(context: Context, profile: LocalProfile): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        val cleaned = clean(profile.copy(id = current.active.id))
        return normalize(LocalProfileSnapshot(listOf(cleaned), cleaned.id), context)
            .also { persist(prefs, it) }
    }

    private fun parseCollection(raw: String?): LocalProfileSnapshot? = runCatching {
        if (raw == null) return null
        val json = JSONObject(raw)
        val schema = json.optInt("schema", 0)
        if (schema !in 2..SCHEMA) return null
        val array = json.optJSONArray("profiles") ?: return null
        val profiles = buildList {
            for (i in 0 until array.length()) array.optJSONObject(i)?.let { add(parseProfile(it)) }
        }
        if (profiles.isEmpty()) return null
        LocalProfileSnapshot(profiles, json.optString("activeId"))
    }.getOrNull()

    private fun migrateLegacy(raw: String?): LocalProfileSnapshot? = runCatching {
        if (raw == null) return null
        val json = JSONObject(raw)
        if (json.has("schema")) return null
        LocalProfileSnapshot(listOf(clean(LocalProfile(
            id = UUID.randomUUID().toString(),
            displayName = json.optString("displayName"),
            kind = if (json.optString("kind") == "HOST") ProfileKind.HOST else ProfileKind.GUEST,
            emoji = json.optString("emoji"),
            bio = json.optString("bio"),
        ))), "")
    }.getOrNull()

    private fun parseProfile(json: JSONObject) = clean(LocalProfile(
        id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
        displayName = json.optString("displayName"),
        kind = if (json.optString("kind") == "HOST") ProfileKind.HOST else ProfileKind.GUEST,
        emoji = json.optString("emoji"),
        bio = json.optString("bio"),
        avatarBase64 = json.optString("avatarBase64").ifBlank { null },
        backgroundBase64 = json.optString("backgroundBase64").ifBlank { null },
    ))

    private fun defaultSnapshot(context: Context) =
        LocalProfileSnapshot(listOf(LocalProfile(id = UUID.randomUUID().toString(), displayName = defaultName(context))), "")

    /** A fresh install has no name. Publishing an empty one is rejected by the
     * engine, which left the device with no visible profile at all, so seed the
     * device name instead of an empty string. */
    private fun defaultName(context: Context): String =
        runCatching { EngineHolder.deviceName(context).take(32) }.getOrDefault("Guest")

    private fun normalize(snapshot: LocalProfileSnapshot, context: Context): LocalProfileSnapshot {
        val profiles = snapshot.profiles.map { clean(it.copy(id = it.id.ifBlank { UUID.randomUUID().toString() })) }
            .distinctBy { it.id }.ifEmpty { defaultSnapshot(context).profiles }
        // v1.9.0 keeps one identity per device. Older installations may contain
        // several records; preserve only the previously active record.
        val active = profiles.firstOrNull { it.id == snapshot.activeId } ?: profiles.first()
        val named = if (active.displayName.isBlank()) active.copy(displayName = defaultName(context)) else active
        return LocalProfileSnapshot(listOf(named), named.id)
    }

    private fun clean(profile: LocalProfile) = profile.copy(
        displayName = profile.displayName.trim().take(32),
        emoji = profile.emoji.take(8),
        bio = profile.bio.trim().take(120),
        avatarBase64 = profile.avatarBase64?.takeIf {
            runCatching { Base64.decode(it, Base64.DEFAULT).size <= 16 * 1024 }.getOrDefault(false)
        },
        backgroundBase64 = profile.backgroundBase64?.takeIf {
            runCatching { Base64.decode(it, Base64.DEFAULT).size <= 256 * 1024 }.getOrDefault(false)
        },
    )

    private fun isCurrent(raw: String) = runCatching { JSONObject(raw).optInt("schema", 0) == SCHEMA }.getOrDefault(false)

    private fun persist(prefs: android.content.SharedPreferences, snapshot: LocalProfileSnapshot) {
        val profile = snapshot.active
        val profiles = org.json.JSONArray().put(JSONObject().put("id", profile.id).put("displayName", profile.displayName)
            .put("kind", profile.kind.name).put("emoji", profile.emoji).put("bio", profile.bio)
            .putOpt("avatarBase64", profile.avatarBase64)
            .putOpt("backgroundBase64", profile.backgroundBase64))
        prefs.edit().putString(KEY_PROFILE, JSONObject().put("schema", SCHEMA)
            .put("activeId", snapshot.activeId).put("profiles", profiles).toString()).commit()
    }
}
