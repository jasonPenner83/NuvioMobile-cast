package com.nuvio.app.features.cast

import com.nuvio.app.features.cast.compat.CastDevicePresets
import com.nuvio.app.features.cast.compat.CastDeviceProfile
import com.nuvio.app.features.cast.compat.CastModelNames
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class CastSettingsUiState(
    val profileId: String = CastSettingsRepository.DEFAULT_PROFILE_ID,
    val passthroughEnabled: Boolean = true,
    val bypassFilter: Boolean = false,
    /** True once the user (or an auto-suggestion) has saved a profile choice. */
    val hasSavedProfile: Boolean = false,
) {
    val preset: CastDeviceProfile
        get() = CastDevicePresets.byId(profileId) ?: CastDevicePresets.ULTRA

    /** The preset with the user's toggles applied; this is what the evaluator should use. */
    val activeProfile: CastDeviceProfile
        get() = preset.copy(
            passthroughEnabled = passthroughEnabled,
            bypassStreamFilter = bypassFilter,
        )
}

internal object CastSettingsRepository {
    const val DEFAULT_PROFILE_ID = "ultra"

    private val _uiState = MutableStateFlow(CastSettingsUiState())
    val uiState: StateFlow<CastSettingsUiState> = _uiState.asStateFlow()

    private var hasLoaded = false

    fun ensureLoaded() {
        if (hasLoaded) return
        loadFromDisk()
    }

    private fun loadFromDisk() {
        hasLoaded = true
        val savedId = CastSettingsStorage.loadProfileId()?.takeIf { CastDevicePresets.byId(it) != null }
        _uiState.value = CastSettingsUiState(
            profileId = savedId ?: DEFAULT_PROFILE_ID,
            passthroughEnabled = CastSettingsStorage.loadPassthroughEnabled() ?: true,
            bypassFilter = CastSettingsStorage.loadBypassFilter() ?: false,
            hasSavedProfile = savedId != null,
        )
    }

    val activeProfile: CastDeviceProfile
        get() {
            ensureLoaded()
            return _uiState.value.activeProfile
        }

    fun setProfileId(id: String) {
        ensureLoaded()
        if (CastDevicePresets.byId(id) == null) return
        val current = _uiState.value
        if (current.profileId == id && current.hasSavedProfile) return
        _uiState.value = current.copy(profileId = id, hasSavedProfile = true)
        CastSettingsStorage.saveProfileId(id)
    }

    fun setPassthroughEnabled(enabled: Boolean) {
        ensureLoaded()
        if (_uiState.value.passthroughEnabled == enabled) return
        _uiState.value = _uiState.value.copy(passthroughEnabled = enabled)
        CastSettingsStorage.savePassthroughEnabled(enabled)
    }

    fun setBypassFilter(enabled: Boolean) {
        ensureLoaded()
        if (_uiState.value.bypassFilter == enabled) return
        _uiState.value = _uiState.value.copy(bypassFilter = enabled)
        CastSettingsStorage.saveBypassFilter(enabled)
    }

    /**
     * Picks a profile from the receiver's model name the first time a device connects,
     * but never overrides a profile the user already chose.
     */
    fun applySuggestionIfUnset(modelName: String?) {
        ensureLoaded()
        if (_uiState.value.hasSavedProfile) return
        val suggested = CastModelNames.suggestedProfileId(modelName) ?: return
        setProfileId(suggested)
    }
}
