package com.nuvio.app.features.cast

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "NuvioCast"

/**
 * Google Cast sender backed by the Cast Application Framework and the Default Media Receiver
 * (configured in [CastOptionsProvider]).
 *
 * All Cast framework calls must happen on the main thread; [initialize] and the session listener
 * run there, and [load]/[stop] hop to it if called from elsewhere.
 */
actual object CastSender {
    actual val isSupported: Boolean = true

    private val _state = MutableStateFlow<CastSessionState>(CastSessionState.Unavailable)
    actual val state: StateFlow<CastSessionState> = _state.asStateFlow()

    private val _lastLoadResult = MutableStateFlow<CastLoadResult?>(null)
    actual val lastLoadResult: StateFlow<CastLoadResult?> = _lastLoadResult.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var castContext: CastContext? = null
    private var initializing = false

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _state.value = CastSessionState.Connecting
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            _state.value = session.toConnectedState()
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _state.value = CastSessionState.Disconnected
        }

        override fun onSessionEnding(session: CastSession) = Unit

        override fun onSessionEnded(session: CastSession, error: Int) {
            _state.value = CastSessionState.Disconnected
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _state.value = CastSessionState.Connecting
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            _state.value = session.toConnectedState()
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            _state.value = CastSessionState.Disconnected
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _state.value = CastSessionState.Disconnected
        }
    }

    /**
     * Loads the shared [CastContext] asynchronously. Safe to call more than once. If Google Play
     * services are missing or outdated, the state stays [CastSessionState.Unavailable].
     */
    fun initialize(context: Context) {
        val appContext = context.applicationContext
        onMain {
            if (castContext != null || initializing) return@onMain
            initializing = true
            try {
                CastContext.getSharedInstance(appContext, ContextCompat.getMainExecutor(appContext))
                    .addOnSuccessListener { ctx ->
                        initializing = false
                        castContext = ctx
                        ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
                        val current = ctx.sessionManager.currentCastSession
                        _state.value = if (current?.isConnected == true) {
                            current.toConnectedState()
                        } else {
                            CastSessionState.Disconnected
                        }
                    }
                    .addOnFailureListener { error ->
                        initializing = false
                        Log.w(TAG, "Cast unavailable", error)
                        _state.value = CastSessionState.Unavailable
                    }
            } catch (error: Exception) {
                // getSharedInstance can throw synchronously on devices without Play services.
                initializing = false
                Log.w(TAG, "Cast unavailable", error)
                _state.value = CastSessionState.Unavailable
            }
        }
    }

    actual fun load(request: CastMediaRequest): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            if (_state.value !is CastSessionState.Connected) return false
            mainHandler.post { load(request) }
            return true
        }
        val session = castContext?.sessionManager?.currentCastSession
        val client = session?.takeIf { it.isConnected }?.remoteMediaClient ?: return false

        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(request.toMediaInfo())
            .setAutoplay(true)
            .setCurrentTime(request.startPositionMs.coerceAtLeast(0L))
            .build()

        return try {
            client.load(loadRequest).setResultCallback { result ->
                _lastLoadResult.value = if (result.status.isSuccess) {
                    CastLoadResult.Started(request.url)
                } else {
                    CastLoadResult.Failed(
                        url = request.url,
                        message = result.status.statusMessage ?: "Cast error ${result.status.statusCode}",
                    )
                }
            }
            true
        } catch (error: Exception) {
            Log.w(TAG, "Cast load failed", error)
            _lastLoadResult.value = CastLoadResult.Failed(request.url, error.message)
            false
        }
    }

    actual fun stop() {
        onMain {
            val sessionManager = castContext?.sessionManager ?: return@onMain
            try {
                sessionManager.currentCastSession?.remoteMediaClient?.stop()
                sessionManager.endCurrentSession(true)
            } catch (error: Exception) {
                Log.w(TAG, "Cast stop failed", error)
            }
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun CastSession.toConnectedState(): CastSessionState {
        val device = castDevice
        return CastSessionState.Connected(
            deviceName = device?.friendlyName ?: "Cast device",
            modelName = device?.modelName,
        )
    }

    private fun CastMediaRequest.toMediaInfo(): MediaInfo {
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, title)
            subtitle?.takeIf { it.isNotBlank() }?.let { putString(MediaMetadata.KEY_SUBTITLE, it) }
            posterUrl?.takeIf { it.isNotBlank() }?.let { addImage(WebImage(Uri.parse(it))) }
        }
        val tracks = subtitles
            .filter { it.isWebVtt() }
            .mapIndexed { index, track ->
                MediaTrack.Builder((index + 1).toLong(), MediaTrack.TYPE_TEXT)
                    .setName(track.name ?: track.language)
                    .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                    .setContentId(track.url)
                    .setContentType("text/vtt")
                    .setLanguage(track.language)
                    .build()
            }
        return MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(contentType)
            .setMetadata(metadata)
            .setMediaTracks(tracks)
            .build()
    }

    private fun CastSubtitleTrack.isWebVtt(): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".vtt") || url.lowercase().contains("format=vtt")
    }
}

/**
 * Cast device chooser. Uses the stock [MediaRouteButton], which shows the device chooser and,
 * while connected, the controller dialog.
 *
 * MediaRouteButton needs an AppCompat theme and a FragmentActivity up its context chain to show
 * its dialogs. MainActivity is an AppCompatActivity, so we wrap the activity context in an
 * AppCompat dark theme (white icon on Nuvio's dark UI); the wrapper still unwraps to the activity.
 */
@Composable
actual fun CastDeviceButton(modifier: Modifier) {
    val state by CastSender.state.collectAsState()
    if (state is CastSessionState.Unavailable) return
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val themed = ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar)
            MediaRouteButton(themed).also { button ->
                try {
                    CastButtonFactory.setUpMediaRouteButton(themed, button)
                } catch (error: Exception) {
                    Log.w(TAG, "Unable to set up cast button", error)
                }
            }
        },
    )
}
