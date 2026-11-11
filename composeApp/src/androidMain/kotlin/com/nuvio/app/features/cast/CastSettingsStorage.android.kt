package com.nuvio.app.features.cast

import android.content.Context
import android.content.SharedPreferences

internal actual object CastSettingsStorage {
    private const val preferencesName = "nuvio_cast_settings"
    private const val profileIdKey = "profile_id"
    private const val passthroughKey = "passthrough_enabled"
    private const val bypassKey = "bypass_filter"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadProfileId(): String? = preferences?.getString(profileIdKey, null)

    actual fun saveProfileId(id: String) {
        preferences?.edit()?.putString(profileIdKey, id)?.apply()
    }

    actual fun loadPassthroughEnabled(): Boolean? = loadBoolean(passthroughKey)

    actual fun savePassthroughEnabled(enabled: Boolean) {
        preferences?.edit()?.putBoolean(passthroughKey, enabled)?.apply()
    }

    actual fun loadBypassFilter(): Boolean? = loadBoolean(bypassKey)

    actual fun saveBypassFilter(enabled: Boolean) {
        preferences?.edit()?.putBoolean(bypassKey, enabled)?.apply()
    }

    private fun loadBoolean(key: String): Boolean? =
        preferences?.let { prefs ->
            if (prefs.contains(key)) prefs.getBoolean(key, false) else null
        }
}
