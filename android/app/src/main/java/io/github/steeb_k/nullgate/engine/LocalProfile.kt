package io.github.steeb_k.nullgate.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A user-facing identity stored only on this Android device. */
data class LocalProfile(
    val id: String = "",
    val displayName: String = "",
    val kind: ProfileKind = ProfileKind.DEVICE,
    val emoji: String = "",
    val bio: String = "",
)

enum class ProfileKind(val label: String) {
    DEVICE("Peranti"),
    PLAYER("Pemain"),
    GUEST("Guest"),
}

data class LocalProfileSnapshot(
    val profiles: List<LocalProfile>,
    val activeId: String,
) {
    val active: LocalProfile
        get() = profiles.firstOrNull { it.id == activeId } ?: profiles.first()
}

/**
 * Versioned SharedPreferences-backed profile store. Profile data is deliberately
 * separate from the engine and is never sent through UniFFI or the P2P protocol.
 */
object LocalProfileStore {
    private const val PREFS = "gdroid_van_profile"
    private const val KEY_PROFILE = "profile"
    private const val SCHEMA = 2

    @Synchronized
    fun load(context: Context): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILE, null)
        val parsedV2 = parseV2(raw)
        val snapshot = parsedV2 ?: migrateLegacy(raw) ?: defaultSnapshot()
        val normalized = normalize(snapshot)
        if (parsedV2 == null || raw == null || !isV2(raw)) persist(prefs, normalized)
        return normalized
    }

    @Synchronized
    fun upsert(context: Context, profile: LocalProfile): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        val cleaned = clean(profile.copy(id = profile.id.ifBlank { UUID.randomUUID().toString() }))
        val index = current.profiles.indexOfFirst { it.id == cleaned.id }
        val profiles = current.profiles.toMutableList().apply {
            if (index >= 0) this[index] = cleaned else add(cleaned)
        }
        val next = normalize(LocalProfileSnapshot(profiles, current.activeId))
        persist(prefs, next)
        return next
    }

    @Synchronized
    fun setActive(context: Context, id: String): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        val next = normalize(current.copy(activeId = id))
        persist(prefs, next)
        return next
    }

    @Synchronized
    fun delete(context: Context, id: String): LocalProfileSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(context)
        if (current.profiles.size <= 1) return current
        val remaining = current.profiles.filterNot { it.id == id }
        val next = normalize(current.copy(profiles = remaining))
        persist(prefs, next)
        return next
    }

    private fun parseV2(raw: String?): LocalProfileSnapshot? = runCatching {
        if (raw == null) return null
        val json = JSONObject(raw)
        if (json.optInt("schema", 0) != SCHEMA) return null
        val array = json.optJSONArray("profiles") ?: return null
        val profiles = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(parseProfile(item))
            }
        }
        if (profiles.isEmpty()) return null
        LocalProfileSnapshot(profiles, json.optString("activeId"))
    }.getOrNull()

    /** Wrap the v1.2.0 single-profile JSON in the v2 collection format. */
    private fun migrateLegacy(raw: String?): LocalProfileSnapshot? = runCatching {
        if (raw == null) return null
        val json = JSONObject(raw)
        if (json.has("schema")) return null
        LocalProfileSnapshot(
            profiles = listOf(
                clean(LocalProfile(
                    id = UUID.randomUUID().toString(),
                    displayName = json.optString("displayName"),
                    kind = ProfileKind.entries.firstOrNull { it.name == json.optString("kind") }
                        ?: ProfileKind.DEVICE,
                    emoji = json.optString("emoji"),
                    bio = json.optString("bio"),
                )),
            ),
            activeId = "",
        )
    }.getOrNull()

    private fun parseProfile(json: JSONObject) = clean(LocalProfile(
        id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
        displayName = json.optString("displayName"),
        kind = ProfileKind.entries.firstOrNull { it.name == json.optString("kind") }
            ?: ProfileKind.DEVICE,
        emoji = json.optString("emoji"),
        bio = json.optString("bio"),
    ))

    private fun defaultSnapshot() = LocalProfileSnapshot(
        profiles = listOf(LocalProfile(id = UUID.randomUUID().toString())),
        activeId = "",
    )

    private fun normalize(snapshot: LocalProfileSnapshot): LocalProfileSnapshot {
        val profiles = snapshot.profiles.map { clean(it.copy(id = it.id.ifBlank { UUID.randomUUID().toString() })) }
            .distinctBy { it.id }
            .ifEmpty { defaultSnapshot().profiles }
        val active = profiles.firstOrNull { it.id == snapshot.activeId }?.id ?: profiles.first().id
        return LocalProfileSnapshot(profiles, active)
    }

    private fun clean(profile: LocalProfile) = profile.copy(
        displayName = profile.displayName.trim().take(32),
        emoji = profile.emoji.take(8),
        bio = profile.bio.trim().take(120),
    )

    private fun isV2(raw: String) = runCatching { JSONObject(raw).optInt("schema", 0) == SCHEMA }.getOrDefault(false)

    private fun persist(prefs: android.content.SharedPreferences, snapshot: LocalProfileSnapshot) {
        val profiles = JSONArray()
        snapshot.profiles.forEach { profile ->
            profiles.put(JSONObject()
                .put("id", profile.id)
                .put("displayName", profile.displayName)
                .put("kind", profile.kind.name)
                .put("emoji", profile.emoji)
                .put("bio", profile.bio))
        }
        prefs.edit().putString(KEY_PROFILE, JSONObject()
            .put("schema", SCHEMA)
            .put("activeId", snapshot.activeId)
            .put("profiles", profiles)
            .toString()).commit()
    }
}
