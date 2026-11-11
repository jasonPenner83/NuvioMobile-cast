package com.nuvio.app.features.cast.compat

import kotlin.test.Test
import kotlin.test.assertEquals

/** Parser + evaluator together, on realistic addon stream text. */
class CastCompatEndToEndTest {

    private fun verdict(profile: CastDeviceProfile, title: String, name: String? = null): CastCompatVerdict {
        val traits = StreamTraitsParser.parse(StreamTextInput(name = name, title = title))
        return CastCompatEvaluator.evaluate(traits, profile).verdict
    }

    @Test
    fun `4K HEVC HDR10 mp4 with EAC3 is compatible on Ultra`() {
        assertEquals(
            CastCompatVerdict.MAYBE, // EAC3 needs passthrough
            verdict(CastDevicePresets.ULTRA, "Movie.2023.2160p.WEB-DL.DDP5.1.HDR10.H.265-GRP.mp4"),
        )
        assertEquals(
            CastCompatVerdict.COMPATIBLE,
            verdict(CastDevicePresets.ULTRA, "Movie.2023.2160p.WEB-DL.AAC.HDR10.H.265-GRP.mp4"),
        )
    }

    @Test
    fun `4K H264 is incompatible on Ultra`() {
        assertEquals(
            CastCompatVerdict.INCOMPATIBLE,
            verdict(CastDevicePresets.ULTRA, "Movie.2023.2160p.WEB-DL.AAC.x264-GRP.mp4"),
        )
    }

    @Test
    fun `typical 1080p x264 AAC mp4 is compatible everywhere`() {
        CastDevicePresets.all.forEach { profile ->
            assertEquals(
                CastCompatVerdict.COMPATIBLE,
                verdict(profile, "Movie.2019.1080p.BluRay.x264.AAC5.1-[YTS.MX].mp4"),
                profile.id,
            )
        }
    }

    @Test
    fun `MKV remux with TrueHD only is incompatible on Ultra but castable on Google TV with bypass`() {
        val title = "Movie.2020.2160p.UHD.BluRay.REMUX.HEVC.DV.TrueHD.Atmos.7.1-GRP.mkv"
        assertEquals(CastCompatVerdict.INCOMPATIBLE, verdict(CastDevicePresets.ULTRA, title))
        assertEquals(
            CastCompatVerdict.COMPATIBLE,
            verdict(CastDevicePresets.CHROMECAST_GOOGLE_TV.copy(bypassStreamFilter = true), title),
        )
    }

    @Test
    fun `ranking puts castable 4K ahead of incompatible remux on Ultra`() {
        val items = listOf(
            "Movie.2160p.REMUX.HEVC.TrueHD.mkv",
            "Movie.1080p.WEB-DL.x264.AAC.mp4",
            "Movie.2160p.WEB-DL.HEVC.HDR10.AAC.mp4",
        )
        val ranked = CastCompatEvaluator.rank(
            items = items,
            profile = CastDevicePresets.ULTRA,
            traitsOf = { StreamTraitsParser.parse(StreamTextInput(title = it)) },
        ).map { it.item }
        assertEquals(listOf(items[2], items[1], items[0]), ranked)
    }
}
