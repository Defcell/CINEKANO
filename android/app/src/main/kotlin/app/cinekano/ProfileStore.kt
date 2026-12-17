package app.cinekano

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal enum class ProfileAvatarGroup(val titleDe: String, val titleEn: String) {
    AVATAR("Avatare", "Avatars"),
    KNETE("Knete", "Clay"),
}

internal enum class ProfileAvatar(
    val id: String,
    val group: ProfileAvatarGroup,
    @param:DrawableRes val drawableRes: Int,
) {
    AVATAR_01("avatar_01", ProfileAvatarGroup.AVATAR, R.drawable.avatar_01),
    AVATAR_02("avatar_02", ProfileAvatarGroup.AVATAR, R.drawable.avatar_02),
    AVATAR_03("avatar_03", ProfileAvatarGroup.AVATAR, R.drawable.avatar_03),
    AVATAR_04("avatar_04", ProfileAvatarGroup.AVATAR, R.drawable.avatar_04),
    AVATAR_05("avatar_05", ProfileAvatarGroup.AVATAR, R.drawable.avatar_05),
    AVATAR_06("avatar_06", ProfileAvatarGroup.AVATAR, R.drawable.avatar_06),
    AVATAR_07("avatar_07", ProfileAvatarGroup.AVATAR, R.drawable.avatar_07),
    AVATAR_08("avatar_08", ProfileAvatarGroup.AVATAR, R.drawable.avatar_08),
    AVATAR_09("avatar_09", ProfileAvatarGroup.AVATAR, R.drawable.avatar_09),
    AVATAR_10("avatar_10", ProfileAvatarGroup.AVATAR, R.drawable.avatar_10),
    AVATAR_11("avatar_11", ProfileAvatarGroup.AVATAR, R.drawable.avatar_11),
    AVATAR_12("avatar_12", ProfileAvatarGroup.AVATAR, R.drawable.avatar_12),
    AVATAR_13("avatar_13", ProfileAvatarGroup.AVATAR, R.drawable.avatar_13),
    AVATAR_14("avatar_14", ProfileAvatarGroup.AVATAR, R.drawable.avatar_14),
    AVATAR_15("avatar_15", ProfileAvatarGroup.AVATAR, R.drawable.avatar_15),
    KNETE_01("knete_01", ProfileAvatarGroup.KNETE, R.drawable.knete_01),
    KNETE_02("knete_02", ProfileAvatarGroup.KNETE, R.drawable.knete_02),
    KNETE_03("knete_03", ProfileAvatarGroup.KNETE, R.drawable.knete_03),
    KNETE_04("knete_04", ProfileAvatarGroup.KNETE, R.drawable.knete_04),
    KNETE_05("knete_05", ProfileAvatarGroup.KNETE, R.drawable.knete_05),
    KNETE_06("knete_06", ProfileAvatarGroup.KNETE, R.drawable.knete_06),
    KNETE_07("knete_07", ProfileAvatarGroup.KNETE, R.drawable.knete_07),
    KNETE_08("knete_08", ProfileAvatarGroup.KNETE, R.drawable.knete_08),
    KNETE_09("knete_09", ProfileAvatarGroup.KNETE, R.drawable.knete_09),
    KNETE_10("knete_10", ProfileAvatarGroup.KNETE, R.drawable.knete_10),
    KNETE_11("knete_11", ProfileAvatarGroup.KNETE, R.drawable.knete_11),
    KNETE_12("knete_12", ProfileAvatarGroup.KNETE, R.drawable.knete_12),
    KNETE_13("knete_13", ProfileAvatarGroup.KNETE, R.drawable.knete_13),
    KNETE_14("knete_14", ProfileAvatarGroup.KNETE, R.drawable.knete_14),
    KNETE_15("knete_15", ProfileAvatarGroup.KNETE, R.drawable.knete_15);

    fun contentDescription(en: Boolean): String {
        val number = id.substringAfter('_').toIntOrNull() ?: 1
        return "${if (en) group.titleEn else group.titleDe} $number"
    }

    companion object {
        val avatars: List<ProfileAvatar> = entries.filter { it.group == ProfileAvatarGroup.AVATAR }
        val clay: List<ProfileAvatar> = entries.filter { it.group == ProfileAvatarGroup.KNETE }

        fun fromId(id: String?): ProfileAvatar {
            if (id.isNullOrBlank()) return AVATAR_01
            entries.firstOrNull { it.id == id }?.let { return it }
            return when (id) {
                "avatar_1" -> AVATAR_01
                "avatar_2" -> AVATAR_02
                "avatar_3" -> AVATAR_03
                "avatar_4" -> AVATAR_04
                "avatar_5" -> AVATAR_05
                else -> AVATAR_01
            }
        }
    }
}

internal data class UserProfile(
    val id: String,
    val name: String,
    val avatarId: String,
) {
    val avatar: ProfileAvatar
        get() = ProfileAvatar.fromId(avatarId)
}

internal object ProfileStore {
    private const val PREFS_NAME = "cinekano_profiles_v1"
    private const val KEY_PROFILES = "profiles"
    private const val KEY_ACTIVE = "active_id"

    private fun store(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun all(context: Context): List<UserProfile> {
        val raw = store(context).getString(KEY_PROFILES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val avatarId = obj.optString("avatarId").trim()
                    if (id.isNotEmpty() && name.isNotEmpty()) {
                        add(UserProfile(id, name, ProfileAvatar.fromId(avatarId).id))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun saveAll(context: Context, profiles: List<UserProfile>, activeId: String) {
        val arr = JSONArray()
        for (p in profiles) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("avatarId", p.avatarId)
            )
        }
        store(context).edit()
            .putString(KEY_PROFILES, arr.toString())
            .putString(KEY_ACTIVE, activeId)
            .commit()
    }

    @Synchronized
    fun active(context: Context): UserProfile? {
        val list = all(context)
        if (list.isEmpty()) return null
        val activeId = store(context).getString(KEY_ACTIVE, "").orEmpty()
        return list.firstOrNull { it.id == activeId } ?: list.first().also {
            store(context).edit().putString(KEY_ACTIVE, it.id).commit()
        }
    }

    @Synchronized
    fun activeId(context: Context): String = active(context)?.id.orEmpty()

    @Synchronized
    fun byId(context: Context, id: String): UserProfile? =
        all(context).firstOrNull { it.id == id }

    @Synchronized
    fun nextDefaultName(context: Context): String {
        val used = all(context).map { it.name.trim().lowercase() }.toSet()
        var index = 1
        while ("profile $index" in used || "profil $index" in used) {
            index++
        }
        return "Profile $index"
    }

    @Synchronized
    fun nextDefaultAvatar(context: Context): ProfileAvatar {
        val usedIds = all(context).map { it.avatarId }.toSet()
        return ProfileAvatar.entries.firstOrNull { it.id !in usedIds }
            ?: ProfileAvatar.entries[all(context).size % ProfileAvatar.entries.size]
    }

    @Synchronized
    fun create(context: Context, rawName: String, avatarId: String): UserProfile {
        val existing = all(context)
        val cleanName = rawName.trim().ifBlank { nextDefaultName(context) }.take(32)
        val cleanAvatar = ProfileAvatar.fromId(avatarId).id
        val profile = UserProfile(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            name = cleanName,
            avatarId = cleanAvatar,
        )
        saveAll(context, existing + profile, profile.id)
        return profile
    }

    @Synchronized
    fun update(context: Context, id: String, rawName: String, avatarId: String): UserProfile? {
        val existing = all(context)
        val index = existing.indexOfFirst { it.id == id }
        if (index < 0) return null
        val current = existing[index]
        val updated = current.copy(
            name = rawName.trim().ifBlank { current.name }.take(32),
            avatarId = ProfileAvatar.fromId(avatarId).id,
        )
        val next = existing.toMutableList().apply { set(index, updated) }
        val activeId = store(context).getString(KEY_ACTIVE, "").orEmpty()
        saveAll(context, next, activeId.ifBlank { updated.id })
        return updated
    }

    @Synchronized
    fun select(context: Context, id: String): UserProfile? {
        val existing = all(context)
        val target = existing.firstOrNull { it.id == id } ?: return null
        store(context).edit().putString(KEY_ACTIVE, target.id).commit()
        return target
    }

    @Synchronized
    fun delete(context: Context, id: String): UserProfile? {
        val existing = all(context)
        val remaining = existing.filterNot { it.id == id }
        val currentActive = store(context).getString(KEY_ACTIVE, "").orEmpty()
        val nextActive =
            if (currentActive == id) remaining.firstOrNull()?.id.orEmpty()
            else currentActive
        saveAll(context, remaining, nextActive)
        purgeProfileStorage(context, id)
        return remaining.firstOrNull { it.id == nextActive }
    }

    fun preferences(context: Context, profileId: String = activeId(context)): SharedPreferences {
        val key = if (profileId.isBlank()) "preferences_unassigned" else "preferences_p_$profileId"
        return context.applicationContext.getSharedPreferences(key, Context.MODE_PRIVATE)
    }

    fun scope(profileId: String, rawScope: String): String =
        if (profileId.isBlank()) rawScope else "p_${profileId}_$rawScope"

    /** Assign pre-profile data once, to the first profile on this installation. */
    @Synchronized
    fun importLegacyData(context: Context, profileId: String, sessions: SessionStore) {
        if (profileId.isBlank() || store(context).getBoolean("legacy_imported", false)) return
        val session = sessions.loadLegacy()
        val legacyAccount = app.cinekano.core.SiteClient().run {
            restoreSession(session)
            accountScope()
        }
        val prefixes = listOf("library", "following", "playback", "viewing")
        for (prefix in prefixes) {
            val guestKey = if (prefix in listOf("library", "following")) prefix else "${prefix}_guest"
            val guestDestination = "${prefix}_${scope(profileId, "guest")}"
            if (legacyAccount != "guest" && prefix in listOf("playback", "viewing")) {
                copyPreferences(context, "${prefix}_$legacyAccount", guestDestination, mergePlayback = true)
            }
            copyPreferences(context, guestKey, guestDestination, mergePlayback = true)
            for (catalog in listOf("series", "movies")) {
                copyPreferences(context, "${prefix}_local_$catalog", "${prefix}_${scope(profileId, "local_$catalog")}")
            }
        }
        copyPreferences(context, "preferences", "preferences_p_$profileId")
        copyPreferences(context, "custom_titles", "custom_titles_p_$profileId")
        copyPreferences(context, "series_collections_v1", "series_collections_v1_p_$profileId")
        for (catalog in listOf("anime", "series", "movies")) {
            copyPreferences(context, "community_favorites_$catalog", "community_favorites_p_${profileId}_$catalog")
        }
        val inbox = "episodes_inbox_${scope(profileId, "inbox")}"
        copyPreferences(context, "episodes_inbox_guest", inbox)
        if (legacyAccount != "guest") copyPreferences(context, "episodes_inbox_$legacyAccount", inbox)
        if (session.isNotBlank()) sessions.save(profileId, session)
        check(store(context).edit().putBoolean("legacy_imported", true).commit())
    }

    private fun copyPreferences(
        context: Context,
        from: String,
        to: String,
        mergePlayback: Boolean = false,
    ) {
        val source = context.getSharedPreferences(from, Context.MODE_PRIVATE).all
        if (source.isEmpty()) return
        val destination = context.getSharedPreferences(to, Context.MODE_PRIVATE)
        val current = destination.all
        val editor = destination.edit()
        for ((key, value) in source) {
            if (key in current && (!mergePlayback || updatedAt(value) <= updatedAt(current[key]))) continue
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        check(editor.commit())
    }

    private fun updatedAt(value: Any?): Long = when (value) {
        is Long -> value
        is String -> runCatching { JSONObject(value).optLong("updated") }.getOrDefault(0)
        else -> 0
    }

    private fun purgeProfileStorage(context: Context, profileId: String) {
        if (profileId.isBlank()) return
        val appContext = context.applicationContext
        SessionStore.clearProfile(appContext, profileId)
        val sharedPrefsDir = File(appContext.filesDir.parentFile, "shared_prefs")
        val markers = listOf("p_${profileId}_", "_p_$profileId.xml")
        sharedPrefsDir.listFiles()?.forEach { file ->
            val name = file.name
            if (name.endsWith(".xml") && markers.any { name.contains(it) }) {
                val prefName = name.removeSuffix(".xml")
                appContext.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit()
                appContext.deleteSharedPreferences(prefName)
                file.delete()
            }
        }
    }
}
