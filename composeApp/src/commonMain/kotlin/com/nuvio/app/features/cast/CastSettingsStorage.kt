package com.nuvio.app.features.cast

internal expect object CastSettingsStorage {
    fun loadProfileId(): String?
    fun saveProfileId(id: String)
    fun loadPassthroughEnabled(): Boolean?
    fun savePassthroughEnabled(enabled: Boolean)
    fun loadBypassFilter(): Boolean?
    fun saveBypassFilter(enabled: Boolean)
}
