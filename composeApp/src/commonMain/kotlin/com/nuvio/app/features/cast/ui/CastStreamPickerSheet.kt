package com.nuvio.app.features.cast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.features.cast.CastLoadResult
import com.nuvio.app.features.cast.CastMediaRequest
import com.nuvio.app.features.cast.CastSender
import com.nuvio.app.features.cast.CastSettingsRepository
import com.nuvio.app.features.cast.CastSubtitleTrack
import com.nuvio.app.features.cast.compat.CastCompatVerdict
import com.nuvio.app.features.cast.compat.CastFailureMemory
import com.nuvio.app.features.cast.compat.MediaContainer
import com.nuvio.app.features.cast.compat.RankedCastStream
import com.nuvio.app.features.cast.compat.castTraits
import com.nuvio.app.features.cast.compat.rankForCast
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Context about what is being cast, used for receiver metadata. */
internal data class CastPlaybackContext(
    val title: String,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val startPositionMs: Long = 0L,
)

/** A stream the Cast receiver can be handed directly, or after debrid resolution. */
internal fun StreamItem.isCastable(): Boolean {
    val hasProxyHeaders = !behaviorHints.proxyHeaders?.request.isNullOrEmpty()
    if (hasProxyHeaders) return false
    return playableDirectUrl != null || DirectDebridPlaybackResolver.shouldResolveToPlayableStream(this)
}

internal fun MediaContainer.castContentType(): String = when (this) {
    MediaContainer.HLS -> "application/x-mpegURL"
    MediaContainer.DASH -> "application/dash+xml"
    MediaContainer.WEBM -> "video/webm"
    else -> "video/mp4"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CastStreamPickerSheet(
    deviceName: String,
    streams: List<StreamItem>,
    playback: CastPlaybackContext,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val castSettings by remember {
        CastSettingsRepository.ensureLoaded()
        CastSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val lastLoadResult by CastSender.lastLoadResult.collectAsStateWithLifecycle()

    var failureVersion by remember { mutableStateOf(0) }
    var showIncompatible by remember { mutableStateOf(false) }
    var showNotCastable by remember { mutableStateOf(false) }
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    var pendingStream by remember { mutableStateOf<StreamItem?>(null) }
    var autoRetried by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val profile = castSettings.activeProfile
    val (castable, notCastable) = remember(streams) { streams.partition { it.isCastable() } }
    val ranked = remember(castable, profile, failureVersion) {
        castable.rankForCast(profile) { CastFailureMemory.isFailed(it.castTraits()) }
    }

    fun dismiss() {
        coroutineScope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) }
    }

    fun castStream(stream: StreamItem) {
        if (busy) return
        coroutineScope.launch {
            busy = true
            val playable: StreamItem? = if (stream.playableDirectUrl != null) {
                stream
            } else {
                when (
                    val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                        stream = stream,
                        season = playback.season,
                        episode = playback.episode,
                    )
                ) {
                    is DirectDebridPlayableResult.Success -> resolved.stream
                    else -> {
                        resolved.toastMessage()?.let { NuvioToastController.show(it) }
                        null
                    }
                }
            }
            val url = playable?.playableDirectUrl
            if (playable == null || url == null) {
                busy = false
                return@launch
            }
            // Prefer the original stream's text (it usually carries the quality tags); fall back to the resolved one.
            val traits = stream.castTraits().takeIf { it.container != MediaContainer.UNKNOWN } ?: playable.castTraits()
            val request = CastMediaRequest(
                url = url,
                contentType = traits.container.castContentType(),
                title = playback.title,
                subtitle = playback.subtitle,
                posterUrl = playback.posterUrl,
                startPositionMs = playback.startPositionMs,
                subtitles = stream.externalSubtitles
                    .filter { it.url.substringBefore('?').endsWith(".vtt", ignoreCase = true) }
                    .map { CastSubtitleTrack(url = it.url, language = it.language, name = it.name) },
            )
            pendingUrl = url
            pendingStream = stream
            if (!CastSender.load(request)) {
                pendingUrl = null
                pendingStream = null
                busy = false
                NuvioToastController.show(getString(Res.string.cast_picker_load_failed))
            }
        }
    }

    LaunchedEffect(lastLoadResult) {
        val result = lastLoadResult ?: return@LaunchedEffect
        when (result) {
            is CastLoadResult.Started -> if (result.url == pendingUrl) {
                pendingUrl = null
                busy = false
                dismiss()
            }
            is CastLoadResult.Failed -> if (result.url == pendingUrl) {
                val failed = pendingStream
                pendingUrl = null
                pendingStream = null
                busy = false
                failed?.let { CastFailureMemory.recordFailure(it.castTraits()) }
                failureVersion++
                val next = if (!autoRetried) {
                    castable
                        .rankForCast(profile) { CastFailureMemory.isFailed(it.castTraits()) }
                        .firstOrNull { it.result.verdict == CastCompatVerdict.COMPATIBLE && it.item != failed }
                        ?.item
                } else {
                    null
                }
                if (next != null) {
                    autoRetried = true
                    NuvioToastController.show(getString(Res.string.cast_picker_trying_next))
                    castStream(next)
                } else {
                    NuvioToastController.show(getString(Res.string.cast_picker_load_failed))
                }
            }
        }
    }

    NuvioModalBottomSheet(
        onDismissRequest = { dismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = nuvioSafeBottomPadding(16.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.cast_picker_title, deviceName),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(Res.string.cast_picker_profile, profile.displayName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }

            if (streams.isEmpty()) {
                Text(
                    text = stringResource(Res.string.cast_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
                return@Column
            }

            val compatible = ranked.filter { it.result.verdict == CastCompatVerdict.COMPATIBLE }
            val maybe = ranked.filter { it.result.verdict == CastCompatVerdict.MAYBE }
            val incompatible = ranked.filter { it.result.verdict == CastCompatVerdict.INCOMPATIBLE }
            val headerCompatible = stringResource(Res.string.cast_picker_group_compatible)
            val headerMaybe = stringResource(Res.string.cast_picker_group_maybe)
            val headerIncompatible = stringResource(Res.string.cast_picker_group_incompatible, incompatible.size)
            val headerNotCastable = stringResource(Res.string.cast_picker_group_not_castable, notCastable.size)
            val notCastableReason = stringResource(Res.string.cast_picker_not_castable_reason)

            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                if (compatible.isNotEmpty()) {
                    item(key = "h_compatible") { GroupHeader(headerCompatible) }
                    items(compatible, key = { "c_" + it.key() }) { ranked ->
                        RankedRow(ranked, enabled = !busy) { castStream(ranked.item) }
                    }
                }
                if (maybe.isNotEmpty()) {
                    item(key = "h_maybe") { GroupHeader(headerMaybe) }
                    items(maybe, key = { "m_" + it.key() }) { ranked ->
                        RankedRow(ranked, enabled = !busy) { castStream(ranked.item) }
                    }
                }
                if (incompatible.isNotEmpty()) {
                    item(key = "h_incompatible") {
                        GroupHeader(headerIncompatible, expanded = showIncompatible) {
                            showIncompatible = !showIncompatible
                        }
                    }
                    if (showIncompatible) {
                        items(incompatible, key = { "i_" + it.key() }) { ranked ->
                            RankedRow(ranked, enabled = !busy) { castStream(ranked.item) }
                        }
                    }
                }
                if (notCastable.isNotEmpty()) {
                    item(key = "h_not_castable") {
                        GroupHeader(headerNotCastable, expanded = showNotCastable) {
                            showNotCastable = !showNotCastable
                        }
                    }
                    if (showNotCastable) {
                        items(notCastable, key = { "n_" + it.rowKey() }) { stream ->
                            StreamRow(
                                stream = stream,
                                icon = Icons.Default.Block,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                reasons = listOf(notCastableReason),
                                enabled = false,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun RankedCastStream<StreamItem>.key(): String = item.rowKey()

private fun StreamItem.rowKey(): String =
    "${addonId}|${url ?: infoHash ?: ""}|${fileIdx ?: -1}|${name.orEmpty()}|${title.orEmpty()}".hashCode().toString()

@Composable
private fun GroupHeader(
    text: String,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onToggle != null) it.clickable(onClick = onToggle) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (expanded != null) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RankedRow(
    ranked: RankedCastStream<StreamItem>,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val (icon, tint) = when (ranked.result.verdict) {
        CastCompatVerdict.COMPATIBLE -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
        CastCompatVerdict.MAYBE -> Icons.Default.Warning to MaterialTheme.colorScheme.tertiary
        CastCompatVerdict.INCOMPATIBLE -> Icons.Default.Block to MaterialTheme.colorScheme.error
    }
    StreamRow(
        stream = ranked.item,
        icon = icon,
        iconTint = tint,
        reasons = ranked.result.reasons.take(2).map { it.label },
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun StreamRow(
    stream: StreamItem,
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    reasons: List<String>,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp).padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stream.streamLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = stream.title?.takeIf { it.isNotBlank() } ?: stream.description?.takeIf { it.isNotBlank() }
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stream.addonName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (reasons.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    reasons.forEach { reason ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
