package com.nuvio.app.features.cast

import platform.Foundation.NSUserDefaults

internal actual object CastSettingsStorage {
    private const val profileIdKey = "cast_profile_id"
    private const val passthroughKey = "cast_passthrough_enabled"
    private const val bypassKey = "cast_bypass_filter"

    actual fun loadProfileId(): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(profileIdKey)

    actual fun saveProfileId(id: String) {
        NSUserDefaults.standardUserDefaults.setObject(id, forKey = profileIdKey)
    }

    actual fun loadPassthroughEnabled(): Boolean? = loadBoolean(passthroughKey)

    actual fun savePassthroughEnabled(enabled: Boolean) {
        NSUserDefaults.standardUserDefaults.setBool(enabled, forKey = passthroughKey)
    }

    actual fun loadBypassFilter(): Boolean? = loadBoolean(bypassKey)

    actual fun saveBypassFilter(enabled: Boolean) {
        NSUserDefaults.standardUserDefaults.setBool(enabled, forKey = bypassKey)
    }

    private fun loadBoolean(key: String): Boolean? {
        val defaults = NSUserDefaults.standardUserDefaults
        return if (defaults.objectForKey(key) != null) defaults.boolForKey(key) else null
    }
}
