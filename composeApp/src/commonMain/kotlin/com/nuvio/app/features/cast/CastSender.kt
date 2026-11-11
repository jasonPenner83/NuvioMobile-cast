package com.nuvio.app.features.cast

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow

/** Subtitle track to send with a cast load. The Default Media Receiver only renders WebVTT. */
data class CastSubtitleTrack(
    val url: String,
    val language: String,
    val name: String? = null,
)

/** Everything the receiver needs to start playback. */
data class CastMediaRequest(
    val url: String,
    /** MIME type, e.g. "video/mp4", "application/x-mpegURL", "application/dash+xml", "video/webm". */
    val contentType: String,
    val title: String,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    val startPositionMs: Long = 0L,
    val subtitles: List<CastSubtitleTrack> = emptyList(),
)

sealed interface CastSessionState {
    /** Casting isn't available on this platform/build, or Cast framework failed to initialise. */
    data object Unavailable : CastSessionState

    /** Cast is available but no session is active. */
    data object Disconnected : CastSessionState

    data object Connecting : CastSessionState

    /**
     * Session established. [modelName] is the receiver's reported model (e.g. "Chromecast Ultra"),
     * used to suggest a device profile.
     */
    data class Connected(val deviceName: String, val modelName: String?) : CastSessionState
}

/** Outcome of a load, reported asynchronously via [CastSender.lastLoadResult]. */
sealed interface CastLoadResult {
    data class Started(val url: String) : CastLoadResult
    data class Failed(val url: String, val message: String?) : CastLoadResult
}

/**
 * Platform cast sender. Android implements this with the Google Cast SDK and the Default Media
 * Receiver; iOS is a no-op for now ([isSupported] = false).
 */
expect object CastSender {
    val isSupported: Boolean
    val state: StateFlow<CastSessionState>

    /** Most recent load outcome, or null. Lets the UI fall back to the next stream on failure. */
    val lastLoadResult: StateFlow<CastLoadResult?>

    /** Starts playback on the connected receiver. Returns false immediately if there is no session. */
    fun load(request: CastMediaRequest): Boolean

    /** Stops playback and ends the session. */
    fun stop()
}

/** The platform device-chooser button (MediaRouteButton on Android). Renders nothing where unsupported. */
@Composable
expect fun CastDeviceButton(modifier: Modifier = Modifier)
