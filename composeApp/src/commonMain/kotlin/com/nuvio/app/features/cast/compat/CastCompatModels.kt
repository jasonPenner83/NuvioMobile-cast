package com.nuvio.app.features.cast.compat

/**
 * Shared vocabulary for deciding whether an addon stream will play on a Google Cast
 * device using the Default Media Receiver.
 *
 * Pure Kotlin, no platform or serialization dependencies, so it can be unit tested in
 * commonTest and reused by the Android cast sender and the cast stream picker UI.
 */

enum class VideoCodec { H264, HEVC, VP8, VP9, AV1, MPEG2, VC1, XVID, UNKNOWN }

enum class HdrFormat { HDR10, HDR10_PLUS, DOLBY_VISION, HLG }

enum class AudioCodec { AAC, MP3, OPUS, VORBIS, FLAC, PCM, AC3, EAC3, TRUEHD, DTS, DTS_HD, UNKNOWN }

enum class MediaContainer { MP4, WEBM, MKV, MPEG_TS, HLS, DASH, AVI, UNKNOWN }

/**
 * What we could infer about a stream from its addon name/title/description, filename and URL.
 * Every field may be unknown: addon titles are free text and frequently incomplete.
 */
data class StreamTraits(
    /** Vertical resolution, e.g. 2160, 1080, 720. Null when not stated. */
    val height: Int? = null,
    val videoCodec: VideoCodec = VideoCodec.UNKNOWN,
    /** Empty means SDR or not stated; see [hdrStated]. */
    val hdrFormats: Set<HdrFormat> = emptySet(),
    /** True when the text explicitly mentioned an HDR/DV/SDR tag. */
    val hdrStated: Boolean = false,
    /**
     * Dolby Vision profile when stated (5, 7, 8). Profile 5 has no HDR10 fallback layer;
     * 7 and 8 normally carry one.
     */
    val dolbyVisionProfile: Int? = null,
    /** 8 or 10 when stated ("10bit", "Hi10P"). */
    val bitDepth: Int? = null,
    val audioCodecs: Set<AudioCodec> = emptySet(),
    val hasAtmos: Boolean = false,
    val container: MediaContainer = MediaContainer.UNKNOWN,
    val is3D: Boolean = false,
)

/**
 * Raw text inputs for the parser, decoupled from [com.nuvio.app.features.streams.StreamItem]
 * so the parser stays trivially testable.
 */
data class StreamTextInput(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val filename: String? = null,
    val url: String? = null,
)

/**
 * Capabilities of a cast target. Presets live in [CastDevicePresets]; users can edit a copy.
 */
data class CastDeviceProfile(
    val id: String,
    val displayName: String,
    /** Max vertical resolution decodable per video codec. A codec missing from the map is unsupported. */
    val maxHeightByCodec: Map<VideoCodec, Int>,
    val hdrFormats: Set<HdrFormat>,
    /** Audio the device decodes itself. */
    val audioDecode: Set<AudioCodec>,
    /** Audio the device can bitstream to the TV/AVR over HDMI (only used when [passthroughEnabled]). */
    val audioPassthrough: Set<AudioCodec>,
    /** User toggle: the TV or AVR downstream accepts the passthrough formats. */
    val passthroughEnabled: Boolean = true,
    val containers: Set<MediaContainer>,
    /** Google documents that HEVC is not supported inside MPEG-TS on Cast devices. */
    val hevcInMpegTs: Boolean = false,
    /**
     * The device runs Android/Google TV, so NuvioTV can be installed on it and playback can be
     * handed off to the native app (ExoPlayer decodes MKV, DTS, etc. itself). Fixed per preset.
     */
    val canRunNuvioApp: Boolean = false,
    /**
     * User toggle, only honoured when [canRunNuvioApp] is true: skip compatibility filtering and
     * list every stream as castable, because the TV app will play it rather than the Cast receiver.
     */
    val bypassStreamFilter: Boolean = false,
) {
    /** True when filtering should be skipped for this device. */
    val isFilterBypassed: Boolean
        get() = canRunNuvioApp && bypassStreamFilter
}

enum class CastCompatVerdict { COMPATIBLE, MAYBE, INCOMPATIBLE }

/** Why a stream got its verdict. Shown to the user as short chips/explanations. */
enum class CastCompatReason(val label: String, val blocking: Boolean) {
    VIDEO_CODEC_UNSUPPORTED("Video codec not supported", true),
    RESOLUTION_TOO_HIGH("Resolution too high for this codec", true),
    DOLBY_VISION_NO_FALLBACK("Dolby Vision without HDR10 fallback", true),
    AUDIO_UNSUPPORTED("Audio format not supported", true),
    CONTAINER_UNSUPPORTED("Container not supported", true),
    HEVC_IN_TS("HEVC inside MPEG-TS is not supported", true),
    IS_3D("3D streams are not supported", true),

    HDR_DOWNGRADE("HDR not supported; may look washed out", false),
    CONTAINER_MKV("MKV often fails on Cast", false),
    PASSTHROUGH_REQUIRED("Audio needs TV/AVR passthrough", false),
    VIDEO_CODEC_UNKNOWN("Video codec not stated", false),
    RESOLUTION_UNKNOWN("Resolution not stated", false),
    AUDIO_UNKNOWN("Audio format not stated", false),
    CONTAINER_UNKNOWN("Container not stated", false),
    PREVIOUSLY_FAILED("Similar stream failed on this device before", false),
}

data class CastCompatResult(
    val verdict: CastCompatVerdict,
    val reasons: List<CastCompatReason>,
    /** Higher is better. Only meaningful for ordering streams within the same verdict. */
    val score: Int,
    val traits: StreamTraits,
)
