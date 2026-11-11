package com.nuvio.app.features.cast.compat

/** Maps a Cast receiver's reported model name to a [CastDevicePresets] id. */
object CastModelNames {
    fun suggestedProfileId(modelName: String?): String? {
        val model = modelName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            "streamer" in model -> CastDevicePresets.GOOGLE_TV_STREAMER.id
            "ultra" in model -> CastDevicePresets.ULTRA.id
            "google tv" in model || "chromecast hd" in model -> CastDevicePresets.CHROMECAST_GOOGLE_TV.id
            model == "chromecast" -> CastDevicePresets.CHROMECAST_3RD_GEN.id
            else -> null
        }
    }
}
