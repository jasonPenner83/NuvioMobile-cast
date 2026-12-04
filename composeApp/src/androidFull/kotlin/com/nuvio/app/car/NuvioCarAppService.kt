package com.nuvio.app.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.nuvio.app.NuvioAppBootstrap
import com.nuvio.app.car.screens.CarHomeScreen
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.profiles.ProfileRepository

/**
 * Nuvio-aa entry point. Android Auto binds to this service when the user opens Nuvio on the car
 * screen.
 *
 * The app is declared in the NAVIGATION category so the host hands it a full-screen drawing
 * surface (meant for maps). [CarVideoSurface] renders ExoPlayer onto that surface. Google Play
 * does not allow this, so it only ships in the sideloaded `full` build, and the host has to
 * have "Unknown sources" enabled in Android Auto's developer settings.
 */
class NuvioCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        // Sideloaded personal build: accept any host (Android Auto, the desktop head unit, or
        // a host behind aa-proxy-rs).
        HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    @Suppress("DEPRECATION")
    override fun onCreateSession(): Session = NuvioCarSession()
}

class NuvioCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        CarAppData.ensureReady(carContext.applicationContext)
        val player = CarPlayer(carContext)
        val surface = CarVideoSurface(carContext, player)
        surface.register()
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                surface.unregister()
                player.release()
            }
        })
        return CarHomeScreen(carContext, player, surface)
    }
}

/** Brings up the parts of the app the car screens need when the phone UI never started. */
internal object CarAppData {
    fun ensureReady(context: android.content.Context) {
        NuvioAppBootstrap.ensureInitialized(context)
        if (!ProfileRepository.state.value.isLoaded) {
            runCatching { ProfileRepository.loadCachedProfiles() }
        }
        AddonRepository.initialize()
    }
}
