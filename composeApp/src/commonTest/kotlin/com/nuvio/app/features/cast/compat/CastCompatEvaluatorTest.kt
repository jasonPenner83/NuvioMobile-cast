package com.nuvio.app.features.cast.compat

import com.nuvio.app.features.cast.compat.CastCompatReason.AUDIO_UNKNOWN
import com.nuvio.app.features.cast.compat.CastCompatReason.AUDIO_UNSUPPORTED
import com.nuvio.app.features.cast.compat.CastCompatReason.CONTAINER_MKV
import com.nuvio.app.features.cast.compat.CastCompatReason.CONTAINER_UNKNOWN
import com.nuvio.app.features.cast.compat.CastCompatReason.CONTAINER_UNSUPPORTED
import com.nuvio.app.features.cast.compat.CastCompatReason.DOLBY_VISION_NO_FALLBACK
import com.nuvio.app.features.cast.compat.CastCompatReason.HDR_DOWNGRADE
import com.nuvio.app.features.cast.compat.CastCompatReason.HEVC_IN_TS
import com.nuvio.app.features.cast.compat.CastCompatReason.IS_3D
import com.nuvio.app.features.cast.compat.CastCompatReason.PASSTHROUGH_REQUIRED
import com.nuvio.app.features.cast.compat.CastCompatReason.PREVIOUSLY_FAILED
import com.nuvio.app.features.cast.compat.CastCompatReason.RESOLUTION_TOO_HIGH
import com.nuvio.app.features.cast.compat.CastCompatReason.RESOLUTION_UNKNOWN
import com.nuvio.app.features.cast.compat.CastCompatReason.VIDEO_CODEC_UNKNOWN
import com.nuvio.app.features.cast.compat.CastCompatReason.VIDEO_CODEC_UNSUPPORTED
import com.nuvio.app.features.cast.compat.CastCompatVerdict.COMPATIBLE
import com.nuvio.app.features.cast.compat.CastCompatVerdict.INCOMPATIBLE
import com.nuvio.app.features.cast.compat.CastCompatVerdict.MAYBE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CastCompatEvaluatorTest {

    private val ultra = CastDevicePresets.ULTRA
    private val googleTv = CastDevicePresets.CHROMECAST_GOOGLE_TV
    private val streamer = CastDevicePresets.GOOGLE_TV_STREAMER
    private val gen3 = CastDevicePresets.CHROMECAST_3RD_GEN

    /** A fully-known, plain 1080p H.264 AAC MP4 stream: the baseline every device plays. */
    private fun traits(
        height: Int? = 1080,
        codec: VideoCodec = VideoCodec.H264,
        hdr: Set<HdrFormat> = emptySet(),
        dvProfile: Int? = null,
        audio: Set<AudioCodec> = setOf(AudioCodec.AAC),
        container: MediaContainer = MediaContainer.MP4,
        is3D: Boolean = false,
    ) = StreamTraits(
        height = height,
        videoCodec = codec,
        hdrFormats = hdr,
        hdrStated = hdr.isNotEmpty(),
        dolbyVisionProfile = dvProfile,
        audioCodecs = audio,
        container = container,
        is3D = is3D,
    )

    private fun eval(t: StreamTraits, profile: CastDeviceProfile = ultra, failed: Boolean = false) =
        CastCompatEvaluator.evaluate(t, profile, failed)

    // --- baseline ---

    @Test
    fun `plain 1080p H264 AAC MP4 is compatible on every preset`() {
        CastDevicePresets.all.forEach { preset ->
            val result = eval(traits(), preset)
            assertEquals(COMPATIBLE, result.verdict, preset.id)
            assertTrue(result.reasons.isEmpty(), preset.id)
        }
    }

    @Test
    fun `result carries the input traits`() {
        val t = traits()
        assertEquals(t, eval(t).traits)
    }

    // --- video ---

    @Test
    fun `4K H264 on Ultra is incompatible - the H264 trap`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.H264))
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(RESOLUTION_TOO_HIGH), result.reasons)
    }

    @Test
    fun `4K H264 on Chromecast with Google TV is compatible`() {
        assertEquals(COMPATIBLE, eval(traits(height = 2160), googleTv).verdict)
    }

    @Test
    fun `4K HEVC Dolby Vision MP4 on Ultra is compatible`() {
        val result = eval(
            traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10)),
        )
        assertEquals(COMPATIBLE, result.verdict)
    }

    @Test
    fun `4K HEVC Dolby Vision MKV on Ultra is maybe`() {
        val result = eval(
            traits(
                height = 2160,
                codec = VideoCodec.HEVC,
                hdr = setOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10),
                container = MediaContainer.MKV,
            ),
        )
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(CONTAINER_MKV), result.reasons)
    }

    @Test
    fun `HEVC on 3rd gen is unsupported`() {
        val result = eval(traits(codec = VideoCodec.HEVC), gen3)
        assertEquals(INCOMPATIBLE, result.verdict)
        assertTrue(VIDEO_CODEC_UNSUPPORTED in result.reasons)
    }

    @Test
    fun `AV1 plays only on the Google TV Streamer`() {
        val av1 = traits(height = 2160, codec = VideoCodec.AV1)
        CastDevicePresets.all.forEach { preset ->
            val expected = if (preset == streamer) COMPATIBLE else INCOMPATIBLE
            assertEquals(expected, eval(av1, preset).verdict, preset.id)
        }
    }

    @Test
    fun `legacy codecs are unsupported everywhere`() {
        listOf(VideoCodec.XVID, VideoCodec.MPEG2, VideoCodec.VC1).forEach { codec ->
            CastDevicePresets.all.forEach { preset ->
                val result = eval(traits(height = 480, codec = codec), preset)
                assertEquals(INCOMPATIBLE, result.verdict, "$codec on ${preset.id}")
                assertTrue(VIDEO_CODEC_UNSUPPORTED in result.reasons)
            }
        }
    }

    @Test
    fun `unsupported codec does not also report unknown resolution`() {
        val result = eval(traits(height = null, codec = VideoCodec.AV1))
        assertEquals(listOf(VIDEO_CODEC_UNSUPPORTED), result.reasons)
    }

    @Test
    fun `known codec with unknown height is maybe`() {
        val result = eval(traits(height = null, codec = VideoCodec.HEVC))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(RESOLUTION_UNKNOWN), result.reasons)
    }

    @Test
    fun `unknown codec within H264 cap is maybe`() {
        val result = eval(traits(height = 1080, codec = VideoCodec.UNKNOWN))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(VIDEO_CODEC_UNKNOWN), result.reasons)
    }

    @Test
    fun `unknown codec at 4K on Ultra is maybe because HEVC could carry it`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.UNKNOWN))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(VIDEO_CODEC_UNKNOWN), result.reasons)
    }

    @Test
    fun `unknown codec at 4K on 3rd gen is too high`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.UNKNOWN), gen3)
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(RESOLUTION_TOO_HIGH), result.reasons)
    }

    @Test
    fun `unknown codec and height reports both unknowns`() {
        val result = eval(traits(height = null, codec = VideoCodec.UNKNOWN))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(VIDEO_CODEC_UNKNOWN, RESOLUTION_UNKNOWN), result.reasons)
    }

    // --- HDR ---

    @Test
    fun `DV profile 5 on 3rd gen is blocked`() {
        val result = eval(
            traits(codec = VideoCodec.H264, hdr = setOf(HdrFormat.DOLBY_VISION), dvProfile = 5),
            gen3,
        )
        assertEquals(INCOMPATIBLE, result.verdict)
        assertTrue(DOLBY_VISION_NO_FALLBACK in result.reasons)
    }

    @Test
    fun `DV profile 5 on Chromecast with Google TV is fine`() {
        val result = eval(
            traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION), dvProfile = 5),
            googleTv,
        )
        assertEquals(COMPATIBLE, result.verdict)
    }

    @Test
    fun `DV with HDR10 layer on HDR10-only device plays as HDR10`() {
        val hdr10Only = ultra.copy(id = "custom", hdrFormats = setOf(HdrFormat.HDR10))
        val result = eval(
            traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10), dvProfile = 8),
            hdr10Only,
        )
        assertEquals(COMPATIBLE, result.verdict)
    }

    @Test
    fun `DV-only of unknown profile on HDR10-only device is maybe`() {
        val hdr10Only = ultra.copy(id = "custom", hdrFormats = setOf(HdrFormat.HDR10))
        val result = eval(
            traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION)),
            hdr10Only,
        )
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(HDR_DOWNGRADE), result.reasons)
    }

    @Test
    fun `HDR10 on a device without HDR is a downgrade`() {
        val result = eval(traits(hdr = setOf(HdrFormat.HDR10)), gen3)
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(HDR_DOWNGRADE), result.reasons)
    }

    @Test
    fun `HDR10 plus on Ultra falls back to HDR10 base layer`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.HDR10_PLUS)))
        assertEquals(COMPATIBLE, result.verdict)
    }

    @Test
    fun `HLG on Ultra is a downgrade`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.HLG)))
        assertEquals(listOf(HDR_DOWNGRADE), result.reasons)
    }

    // --- audio ---

    @Test
    fun `EAC3 only needs passthrough on Ultra`() {
        val result = eval(traits(audio = setOf(AudioCodec.EAC3)))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(PASSTHROUGH_REQUIRED), result.reasons)
    }

    @Test
    fun `EAC3 is decoded natively on the Google TV Streamer`() {
        assertEquals(COMPATIBLE, eval(traits(audio = setOf(AudioCodec.EAC3)), streamer).verdict)
    }

    @Test
    fun `AC3 only with passthrough disabled is unsupported`() {
        val noPassthrough = ultra.copy(passthroughEnabled = false)
        val result = eval(traits(audio = setOf(AudioCodec.AC3)), noPassthrough)
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(AUDIO_UNSUPPORTED), result.reasons)
    }

    @Test
    fun `TrueHD only is unsupported on every preset`() {
        CastDevicePresets.all.forEach { preset ->
            val result = eval(traits(audio = setOf(AudioCodec.TRUEHD)), preset)
            assertEquals(INCOMPATIBLE, result.verdict, preset.id)
        }
    }

    @Test
    fun `DTS and DTS-HD only are unsupported`() {
        assertEquals(INCOMPATIBLE, eval(traits(audio = setOf(AudioCodec.DTS))).verdict)
        assertEquals(INCOMPATIBLE, eval(traits(audio = setOf(AudioCodec.DTS_HD))).verdict)
    }

    @Test
    fun `TrueHD with AC3 fallback track needs passthrough rather than failing`() {
        val result = eval(traits(audio = setOf(AudioCodec.TRUEHD, AudioCodec.AC3)))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(PASSTHROUGH_REQUIRED), result.reasons)
    }

    @Test
    fun `DTS with AAC track is compatible`() {
        assertEquals(COMPATIBLE, eval(traits(audio = setOf(AudioCodec.DTS, AudioCodec.AAC))).verdict)
    }

    @Test
    fun `no stated audio is maybe`() {
        val result = eval(traits(audio = emptySet()))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(AUDIO_UNKNOWN), result.reasons)
    }

    @Test
    fun `unsupported audio plus an unknown track is maybe not blocked`() {
        val result = eval(traits(audio = setOf(AudioCodec.DTS, AudioCodec.UNKNOWN)))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(AUDIO_UNKNOWN), result.reasons)
    }

    // --- container ---

    @Test
    fun `AVI is unsupported`() {
        val result = eval(traits(container = MediaContainer.AVI))
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(CONTAINER_UNSUPPORTED), result.reasons)
    }

    @Test
    fun `unknown container is maybe`() {
        val result = eval(traits(container = MediaContainer.UNKNOWN))
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(CONTAINER_UNKNOWN), result.reasons)
    }

    @Test
    fun `container missing from a custom profile is unsupported`() {
        val noDash = ultra.copy(containers = ultra.containers - MediaContainer.DASH)
        assertEquals(INCOMPATIBLE, eval(traits(container = MediaContainer.DASH), noDash).verdict)
    }

    @Test
    fun `HEVC in MPEG-TS is blocked`() {
        val result = eval(traits(height = 2160, codec = VideoCodec.HEVC, container = MediaContainer.MPEG_TS))
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(HEVC_IN_TS), result.reasons)
    }

    @Test
    fun `H264 in MPEG-TS is fine`() {
        assertEquals(COMPATIBLE, eval(traits(container = MediaContainer.MPEG_TS)).verdict)
    }

    @Test
    fun `HLS and WEBM are compatible`() {
        assertEquals(COMPATIBLE, eval(traits(container = MediaContainer.HLS)).verdict)
        assertEquals(COMPATIBLE, eval(traits(codec = VideoCodec.VP9, height = 2160, container = MediaContainer.WEBM)).verdict)
    }

    // --- misc ---

    @Test
    fun `3D is blocked`() {
        val result = eval(traits(is3D = true))
        assertEquals(INCOMPATIBLE, result.verdict)
        assertEquals(listOf(IS_3D), result.reasons)
    }

    @Test
    fun `previously failed demotes a compatible stream to maybe`() {
        val result = eval(traits(), failed = true)
        assertEquals(MAYBE, result.verdict)
        assertEquals(listOf(PREVIOUSLY_FAILED), result.reasons)
    }

    @Test
    fun `blocking reasons are listed before non-blocking ones`() {
        val result = eval(traits(height = null, codec = VideoCodec.AV1, container = MediaContainer.MKV))
        assertTrue(result.reasons.first().blocking)
        assertFalse(result.reasons.last().blocking)
    }

    // --- scoring & ranking ---

    @Test
    fun `higher resolution scores higher within a verdict`() {
        val uhd = eval(traits(height = 2160, codec = VideoCodec.HEVC))
        val hd = eval(traits(height = 1080, codec = VideoCodec.HEVC))
        assertTrue(uhd.score > hd.score)
    }

    @Test
    fun `supported HDR scores higher than SDR at same resolution`() {
        val hdr = eval(traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.HDR10)))
        val sdr = eval(traits(height = 2160, codec = VideoCodec.HEVC))
        assertTrue(hdr.score > sdr.score)
    }

    @Test
    fun `rank orders by verdict then score`() {
        val items = listOf(
            "4k-h264" to traits(height = 2160, codec = VideoCodec.H264),
            "1080-mkv" to traits(container = MediaContainer.MKV),
            "720-mp4" to traits(height = 720),
            "4k-hevc" to traits(height = 2160, codec = VideoCodec.HEVC),
        )
        val ranked = CastCompatEvaluator.rank(items, ultra, traitsOf = { it.second })
        assertEquals(listOf("4k-hevc", "720-mp4", "1080-mkv", "4k-h264"), ranked.map { it.item.first })
        assertEquals(listOf(COMPATIBLE, COMPATIBLE, MAYBE, INCOMPATIBLE), ranked.map { it.result.verdict })
    }

    @Test
    fun `rank is stable for ties`() {
        val items = listOf("a", "b", "c", "d")
        val ranked = CastCompatEvaluator.rank(items, ultra, traitsOf = { traits() })
        assertEquals(items, ranked.map { it.item })
    }

    @Test
    fun `previously failed stream drops below other maybes`() {
        val items = listOf(
            "failed-4k" to traits(height = 2160, codec = VideoCodec.HEVC),
            "mkv-720" to traits(height = 720, container = MediaContainer.MKV),
        )
        val ranked = CastCompatEvaluator.rank(
            items,
            ultra,
            traitsOf = { it.second },
            previouslyFailed = { it.first == "failed-4k" },
        )
        assertEquals(listOf("mkv-720", "failed-4k"), ranked.map { it.item.first })
    }

    @Test
    fun `rank of empty list is empty`() {
        assertTrue(CastCompatEvaluator.rank(emptyList<String>(), ultra, traitsOf = { traits() }).isEmpty())
    }

    // --- Nuvio TV app bypass ---

    private val googleTvBypass = googleTv.copy(bypassStreamFilter = true)

    @Test
    fun `Google TV with bypass makes normally unplayable streams compatible`() {
        listOf(
            traits(container = MediaContainer.MKV),
            traits(audio = setOf(AudioCodec.TRUEHD)),
            traits(height = 2160, codec = VideoCodec.AV1),
            traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION), dvProfile = 5),
            traits(height = null, codec = VideoCodec.UNKNOWN, audio = emptySet(), container = MediaContainer.AVI),
        ).forEach { t ->
            val result = eval(t, googleTvBypass)
            assertEquals(COMPATIBLE, result.verdict, t.toString())
            assertTrue(result.reasons.isEmpty(), t.toString())
            assertEquals(t, result.traits)
        }
    }

    @Test
    fun `Ultra ignores the bypass toggle because it cannot run the app`() {
        val ultraBypass = ultra.copy(bypassStreamFilter = true)
        assertFalse(ultraBypass.isFilterBypassed)
        assertEquals(INCOMPATIBLE, eval(traits(height = 2160, codec = VideoCodec.H264), ultraBypass).verdict)
        assertEquals(MAYBE, eval(traits(container = MediaContainer.MKV), ultraBypass).verdict)
    }

    @Test
    fun `Google TV without bypass still filters`() {
        assertEquals(INCOMPATIBLE, eval(traits(audio = setOf(AudioCodec.TRUEHD)), googleTv).verdict)
    }

    @Test
    fun `bypass ranks by quality ignoring device caps`() {
        val items = listOf(
            "720" to traits(height = 720),
            "4k-av1-mkv" to traits(height = 2160, codec = VideoCodec.AV1, container = MediaContainer.MKV),
            "1080" to traits(height = 1080),
            "4k-dv" to traits(height = 2160, codec = VideoCodec.HEVC, hdr = setOf(HdrFormat.DOLBY_VISION)),
        )
        val ranked = CastCompatEvaluator.rank(items, googleTvBypass, traitsOf = { it.second })
        assertEquals(listOf("4k-dv", "4k-av1-mkv", "1080", "720"), ranked.map { it.item.first })
        assertTrue(ranked.all { it.result.verdict == COMPATIBLE })
    }

    @Test
    fun `bypass preserves original order on ties`() {
        val items = listOf("a", "b", "c")
        val ranked = CastCompatEvaluator.rank(items, googleTvBypass, traitsOf = { traits() })
        assertEquals(items, ranked.map { it.item })
    }

    @Test
    fun `bypass with previous failure demotes but stays compatible`() {
        val items = listOf("failed-4k" to traits(height = 2160), "720" to traits(height = 720))
        val ranked = CastCompatEvaluator.rank(
            items,
            googleTvBypass,
            traitsOf = { it.second },
            previouslyFailed = { it.first == "failed-4k" },
        )
        assertEquals(listOf("720", "failed-4k"), ranked.map { it.item.first })
        assertEquals(COMPATIBLE, ranked.last().result.verdict)
        assertTrue(ranked.last().result.reasons.isEmpty())
    }
}
