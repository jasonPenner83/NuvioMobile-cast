package com.nuvio.app.features.cast

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Casting is Android-only for now; iOS needs the Google Cast iOS SDK wired in separately. */
actual object CastSender {
    actual val isSupported: Boolean = false

    private val _state = MutableStateFlow<CastSessionState>(CastSessionState.Unavailable)
    actual val state: StateFlow<CastSessionState> = _state.asStateFlow()

    private val _lastLoadResult = MutableStateFlow<CastLoadResult?>(null)
    actual val lastLoadResult: StateFlow<CastLoadResult?> = _lastLoadResult.asStateFlow()

    actual fun load(request: CastMediaRequest): Boolean = false

    actual fun stop() = Unit
}

@Composable
actual fun CastDeviceButton(modifier: Modifier) = Unit
