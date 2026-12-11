package io.github.steeb_k.nullgate.engine

import android.content.Context
import org.json.JSONObject

/** A user-facing identity stored only on this Android device. */
data class LocalProfile(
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

/** Small SharedPreferences-backed store; no profile field is sent over the network. */
object LocalProfileStore {
    private const val PREFS = "gdroid_van_profile"
    private const val KEY_PROFILE = "profile"

    fun load(context: Context): LocalProfile {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PROFILE, null) ?: return LocalProfile()
        return runCatching {
            val json = JSONObject(raw)
            LocalProfile(
                displayName = json.optString("displayName"),
                kind = ProfileKind.entries.firstOrNull { it.name == json.optString("kind") }
                    ?: ProfileKind.DEVICE,
                emoji = json.optString("emoji"),
                bio = json.optString("bio"),
            )
        }.getOrDefault(LocalProfile())
    }

    fun save(context: Context, profile: LocalProfile) {
        val json = JSONObject()
            .put("displayName", profile.displayName.trim().take(32))
            .put("kind", profile.kind.name)
            .put("emoji", profile.emoji.take(2))
            .put("bio", profile.bio.trim().take(120))
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE, json.toString())
            .apply()
    }
}
