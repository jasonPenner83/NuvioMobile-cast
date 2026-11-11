package com.nuvio.app.features.cast.compat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastDevicePresetsTest {

    @Test
    fun `preset ids are unique`() {
        val ids = CastDevicePresets.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `preset ids are the stable persistence keys`() {
        assertEquals(
            listOf("ultra", "google_tv", "google_tv_streamer", "gen3", "gen1_2"),
            CastDevicePresets.all.map { it.id },
        )
    }

    @Test
    fun `byId round trips every preset`() {
        CastDevicePresets.all.forEach { preset ->
            assertEquals(preset, CastDevicePresets.byId(preset.id))
        }
    }

    @Test
    fun `byId returns null for unknown id`() {
        assertNull(CastDevicePresets.byId("nope"))
    }

    @Test
    fun `no preset lists MKV as a supported container`() {
        CastDevicePresets.all.forEach { assertFalse(MediaContainer.MKV in it.containers, it.id) }
    }

    @Test
    fun `no preset allows HEVC in MPEG-TS`() {
        CastDevicePresets.all.forEach { assertFalse(it.hevcInMpegTs, it.id) }
    }

    @Test
    fun `ultra caps H264 at 1080 but HEVC and VP9 at 2160`() {
        val ultra = CastDevicePresets.ULTRA
        assertEquals(1080, ultra.maxHeightByCodec[VideoCodec.H264])
        assertEquals(2160, ultra.maxHeightByCodec[VideoCodec.HEVC])
        assertEquals(2160, ultra.maxHeightByCodec[VideoCodec.VP9])
        assertNull(ultra.maxHeightByCodec[VideoCodec.AV1])
        assertEquals(setOf(HdrFormat.HDR10, HdrFormat.DOLBY_VISION), ultra.hdrFormats)
    }

    @Test
    fun `only the Google TV Streamer decodes AV1 and Dolby audio`() {
        CastDevicePresets.all.forEach { preset ->
            val isStreamer = preset.id == "google_tv_streamer"
            assertEquals(isStreamer, VideoCodec.AV1 in preset.maxHeightByCodec, preset.id)
            assertEquals(isStreamer, AudioCodec.EAC3 in preset.audioDecode, preset.id)
        }
    }

    @Test
    fun `older Chromecasts have no HDR and no HEVC`() {
        listOf(CastDevicePresets.CHROMECAST_3RD_GEN, CastDevicePresets.CHROMECAST_1ST_2ND_GEN).forEach {
            assertTrue(it.hdrFormats.isEmpty(), it.id)
            assertNull(it.maxHeightByCodec[VideoCodec.HEVC], it.id)
        }
    }

    @Test
    fun `every preset passes through AC3 and EAC3 by default`() {
        CastDevicePresets.all.forEach {
            assertTrue(it.passthroughEnabled, it.id)
            assertEquals(setOf(AudioCodec.AC3, AudioCodec.EAC3), it.audioPassthrough, it.id)
        }
    }

    @Test
    fun `only the two Google TV presets can run the Nuvio app`() {
        assertEquals(
            setOf("google_tv", "google_tv_streamer"),
            CastDevicePresets.all.filter { it.canRunNuvioApp }.map { it.id }.toSet(),
        )
    }

    @Test
    fun `no preset bypasses the stream filter by default`() {
        CastDevicePresets.all.forEach {
            assertFalse(it.bypassStreamFilter, it.id)
            assertFalse(it.isFilterBypassed, it.id)
        }
    }
}
