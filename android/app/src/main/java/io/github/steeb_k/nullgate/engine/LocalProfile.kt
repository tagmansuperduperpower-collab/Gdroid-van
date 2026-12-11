package io.github.steeb_k.nullgate.engine

import android.content.Context
import android.util.Base64
import org.json.JSONArray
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
        val snapshot = parsed ?: migrateLegacy(raw) ?: defaultSnapshot()
        val normalized = normalize(snapshot)
        if (parsed == null || raw == null || !isCurrent(raw)) persist(prefs, normalized)
        return normalized
    }

    @Synchronized
    fun upsert(context: Context, profile: LocalProfile): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        val cleaned = clean(profile.copy(id = profile.id.ifBlank { UUID.randomUUID().toString() }))
        val profiles = current.profiles.toMutableList()
        val index = profiles.indexOfFirst { it.id == cleaned.id }
        if (index >= 0) profiles[index] = cleaned else profiles.add(cleaned)
        return normalize(LocalProfileSnapshot(profiles, current.activeId)).also { persist(prefs, it) }
    }

    @Synchronized
    fun setActive(context: Context, id: String): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return normalize(load(context).copy(activeId = id)).also { persist(prefs, it) }
    }

    @Synchronized
    fun delete(context: Context, id: String): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        if (current.profiles.size <= 1) return current
        return normalize(current.copy(profiles = current.profiles.filterNot { it.id == id }))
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
    ))

    private fun defaultSnapshot() = LocalProfileSnapshot(listOf(LocalProfile(id = UUID.randomUUID().toString())), "")

    private fun normalize(snapshot: LocalProfileSnapshot): LocalProfileSnapshot {
        val profiles = snapshot.profiles.map { clean(it.copy(id = it.id.ifBlank { UUID.randomUUID().toString() })) }
            .distinctBy { it.id }.ifEmpty { defaultSnapshot().profiles }
        val active = profiles.firstOrNull { it.id == snapshot.activeId }?.id ?: profiles.first().id
        return LocalProfileSnapshot(profiles, active)
    }

    private fun clean(profile: LocalProfile) = profile.copy(
        displayName = profile.displayName.trim().take(32),
        emoji = profile.emoji.take(8),
        bio = profile.bio.trim().take(120),
        avatarBase64 = profile.avatarBase64?.takeIf {
            runCatching { Base64.decode(it, Base64.DEFAULT).size <= 16 * 1024 }.getOrDefault(false)
        },
    )

    private fun isCurrent(raw: String) = runCatching { JSONObject(raw).optInt("schema", 0) == SCHEMA }.getOrDefault(false)

    private fun persist(prefs: android.content.SharedPreferences, snapshot: LocalProfileSnapshot) {
        val profiles = JSONArray()
        snapshot.profiles.forEach { profile ->
            profiles.put(JSONObject().put("id", profile.id).put("displayName", profile.displayName)
                .put("kind", profile.kind.name).put("emoji", profile.emoji).put("bio", profile.bio)
                .putOpt("avatarBase64", profile.avatarBase64))
        }
        prefs.edit().putString(KEY_PROFILE, JSONObject().put("schema", SCHEMA)
            .put("activeId", snapshot.activeId).put("profiles", profiles).toString()).commit()
    }
}
