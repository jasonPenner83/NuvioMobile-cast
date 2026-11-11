package com.nuvio.app.features.cast.compat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastModelNamesTest {

    @Test
    fun `maps known receiver model names to presets`() {
        assertEquals("ultra", CastModelNames.suggestedProfileId("Chromecast Ultra"))
        assertEquals("google_tv", CastModelNames.suggestedProfileId("Chromecast HD"))
        assertEquals("google_tv", CastModelNames.suggestedProfileId("Chromecast with Google TV"))
        assertEquals("google_tv", CastModelNames.suggestedProfileId("Google TV"))
        assertEquals("google_tv_streamer", CastModelNames.suggestedProfileId("Google TV Streamer"))
        assertEquals("gen3", CastModelNames.suggestedProfileId("Chromecast"))
    }

    @Test
    fun `is case and whitespace insensitive`() {
        assertEquals("ultra", CastModelNames.suggestedProfileId("  chromecast ULTRA "))
    }

    @Test
    fun `unknown or blank models give no suggestion`() {
        assertNull(CastModelNames.suggestedProfileId(null))
        assertNull(CastModelNames.suggestedProfileId(""))
        assertNull(CastModelNames.suggestedProfileId("Nest Hub"))
        assertNull(CastModelNames.suggestedProfileId("BRAVIA 4K"))
    }

    @Test
    fun `suggested ids all resolve to presets`() {
        listOf("Chromecast Ultra", "Chromecast HD", "Google TV Streamer", "Chromecast").forEach {
            assertTrue(CastDevicePresets.byId(CastModelNames.suggestedProfileId(it)!!) != null, it)
        }
    }

    @Test
    fun `failure memory matches same codec container and height only`() {
        CastFailureMemory.clear()
        val failed = StreamTraits(height = 2160, videoCodec = VideoCodec.HEVC, container = MediaContainer.MKV)
        CastFailureMemory.recordFailure(failed)
        assertTrue(CastFailureMemory.isFailed(failed.copy(hasAtmos = true)))
        assertFalse(CastFailureMemory.isFailed(failed.copy(container = MediaContainer.MP4)))
        assertFalse(CastFailureMemory.isFailed(failed.copy(height = 1080)))
        CastFailureMemory.clear()
        assertFalse(CastFailureMemory.isFailed(failed))
    }
}
