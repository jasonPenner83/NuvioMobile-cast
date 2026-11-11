package com.nuvio.app.features.cast.compat

/**
 * Built-in Google Cast device profiles for the Default Media Receiver.
 *
 * Source: Google's published Cast supported-media spec,
 * https://developers.google.com/cast/docs/media
 *
 * The [CastDeviceProfile.id] values ("ultra", "google_tv", "google_tv_streamer", "gen3", "gen1_2")
 * are stable persistence keys: never rename them, only add new ones.
 *
 * [CastDeviceProfile.canRunNuvioApp] is true only for the Google TV devices, which can run the
 * Nuvio Android TV app; bypassStreamFilter defaults to false on every preset.
 *
 * MKV is intentionally absent from every preset. Google does not list it as a supported
 * container; the evaluator treats MKV as MAYBE rather than as a supported container.
 */
object CastDevicePresets {

    private val COMMON_AUDIO_DECODE = setOf(
        AudioCodec.AAC,
        AudioCodec.MP3,
        AudioCodec.OPUS,
        AudioCodec.VORBIS,
        AudioCodec.FLAC,
        AudioCodec.PCM,
    )

    private val COMMON_PASSTHROUGH = setOf(AudioCodec.AC3, AudioCodec.EAC3)

    private val COMMON_CONTAINERS = setOf(
        MediaContainer.MP4,
        MediaContainer.WEBM,
        MediaContainer.MPEG_TS,
        MediaContainer.HLS,
        MediaContainer.DASH,
    )

    private val ALL_HDR = setOf(
        HdrFormat.HDR10,
        HdrFormat.HDR10_PLUS,
        HdrFormat.DOLBY_VISION,
        HdrFormat.HLG,
    )

    val ULTRA = CastDeviceProfile(
        id = "ultra",
        displayName = "Chromecast Ultra",
        maxHeightByCodec = mapOf(
            VideoCodec.H264 to 1080,
            VideoCodec.VP8 to 2160,
            VideoCodec.HEVC to 2160,
            VideoCodec.VP9 to 2160,
        ),
        hdrFormats = setOf(HdrFormat.HDR10, HdrFormat.DOLBY_VISION),
        audioDecode = COMMON_AUDIO_DECODE,
        audioPassthrough = COMMON_PASSTHROUGH,
        containers = COMMON_CONTAINERS,
    )

    val CHROMECAST_GOOGLE_TV = CastDeviceProfile(
        id = "google_tv",
        displayName = "Chromecast with Google TV",
        maxHeightByCodec = mapOf(
            VideoCodec.H264 to 2160,
            VideoCodec.HEVC to 2160,
            VideoCodec.VP9 to 2160,
        ),
        hdrFormats = ALL_HDR,
        audioDecode = COMMON_AUDIO_DECODE,
        audioPassthrough = COMMON_PASSTHROUGH,
        containers = COMMON_CONTAINERS,
        // Runs Android TV apps: casting can hand off to the Nuvio TV app instead of the receiver.
        canRunNuvioApp = true,
    )

    val GOOGLE_TV_STREAMER = CastDeviceProfile(
        id = "google_tv_streamer",
        displayName = "Google TV Streamer",
        maxHeightByCodec = mapOf(
            VideoCodec.H264 to 2160,
            VideoCodec.HEVC to 2160,
            VideoCodec.VP9 to 2160,
            VideoCodec.AV1 to 2160,
        ),
        hdrFormats = ALL_HDR,
        // Decodes Dolby audio (incl. Atmos) itself.
        audioDecode = COMMON_AUDIO_DECODE + setOf(AudioCodec.AC3, AudioCodec.EAC3),
        audioPassthrough = COMMON_PASSTHROUGH,
        containers = COMMON_CONTAINERS,
        // Runs Android TV apps: casting can hand off to the Nuvio TV app instead of the receiver.
        canRunNuvioApp = true,
    )

    val CHROMECAST_3RD_GEN = CastDeviceProfile(
        id = "gen3",
        displayName = "Chromecast (3rd gen)",
        maxHeightByCodec = mapOf(
            VideoCodec.H264 to 1080,
            VideoCodec.VP8 to 1080,
        ),
        hdrFormats = emptySet(),
        audioDecode = COMMON_AUDIO_DECODE,
        audioPassthrough = COMMON_PASSTHROUGH,
        containers = COMMON_CONTAINERS,
    )

    val CHROMECAST_1ST_2ND_GEN = CastDeviceProfile(
        id = "gen1_2",
        displayName = "Chromecast (1st/2nd gen)",
        maxHeightByCodec = mapOf(
            VideoCodec.H264 to 1080,
            VideoCodec.VP8 to 1080,
        ),
        hdrFormats = emptySet(),
        audioDecode = COMMON_AUDIO_DECODE,
        audioPassthrough = COMMON_PASSTHROUGH,
        containers = COMMON_CONTAINERS,
    )

    val all: List<CastDeviceProfile> = listOf(
        ULTRA,
        CHROMECAST_GOOGLE_TV,
        GOOGLE_TV_STREAMER,
        CHROMECAST_3RD_GEN,
        CHROMECAST_1ST_2ND_GEN,
    )

    fun byId(id: String): CastDeviceProfile? = all.firstOrNull { it.id == id }
}
