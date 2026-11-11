package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.cast.CastSettingsRepository
import com.nuvio.app.features.cast.compat.CastDevicePresets
import com.nuvio.app.features.cast.compat.CastDeviceProfile
import com.nuvio.app.features.cast.compat.HdrFormat
import com.nuvio.app.features.cast.compat.VideoCodec
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaybackCastSettings(
    isTablet: Boolean,
) {
    val castSettings by remember {
        CastSettingsRepository.ensureLoaded()
        CastSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val selectedPreset = castSettings.preset

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 12.dp)) {
        SettingsSection(
            title = stringResource(Res.string.settings_cast_section_device),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                CastDevicePresets.all.forEachIndexed { index, preset ->
                    if (index > 0) SettingsGroupDivider(isTablet = isTablet)
                    val selected = preset.id == selectedPreset.id
                    SettingsNavigationRow(
                        title = preset.displayName,
                        description = preset.capabilitySummary(),
                        isTablet = isTablet,
                        trailingContent = {
                            RadioButton(selected = selected, onClick = null)
                        },
                        onClick = { CastSettingsRepository.setProfileId(preset.id) },
                    )
                }
            }
        }
        SettingsSection(
            title = stringResource(Res.string.settings_cast_section_options),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_cast_passthrough_title),
                    description = stringResource(Res.string.settings_cast_passthrough_subtitle),
                    checked = castSettings.passthroughEnabled,
                    isTablet = isTablet,
                    onCheckedChange = CastSettingsRepository::setPassthroughEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                val canBypass = selectedPreset.canRunNuvioApp
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_cast_bypass_title),
                    description = stringResource(
                        if (canBypass) {
                            Res.string.settings_cast_bypass_subtitle
                        } else {
                            Res.string.settings_cast_bypass_unavailable
                        },
                    ),
                    checked = canBypass && castSettings.bypassFilter,
                    enabled = canBypass,
                    isTablet = isTablet,
                    onCheckedChange = CastSettingsRepository::setBypassFilter,
                )
            }
        }
    }
}

/** e.g. "4K HEVC, VP9 · 1080p H.264 · HDR10, Dolby Vision". */
private fun CastDeviceProfile.capabilitySummary(): String {
    val byHeight = maxHeightByCodec
        .filterKeys { it != VideoCodec.VP8 }
        .entries
        .groupBy({ it.value }, { it.key.label })
        .entries
        .sortedByDescending { it.key }
        .map { (height, codecs) -> "${height.resolutionLabel()} ${codecs.joinToString(", ")}" }
    val hdr = hdrFormats.sortedBy { it.ordinal }.joinToString(", ") { it.label }
    return (byHeight + listOfNotNull(hdr.takeIf { it.isNotEmpty() })).joinToString(" · ")
}

private fun Int.resolutionLabel(): String = if (this >= 2160) "4K" else "${this}p"

private val VideoCodec.label: String
    get() = when (this) {
        VideoCodec.H264 -> "H.264"
        VideoCodec.HEVC -> "HEVC"
        VideoCodec.AV1 -> "AV1"
        else -> name
    }

private val HdrFormat.label: String
    get() = when (this) {
        HdrFormat.HDR10 -> "HDR10"
        HdrFormat.HDR10_PLUS -> "HDR10+"
        HdrFormat.DOLBY_VISION -> "Dolby Vision"
        HdrFormat.HLG -> "HLG"
    }
