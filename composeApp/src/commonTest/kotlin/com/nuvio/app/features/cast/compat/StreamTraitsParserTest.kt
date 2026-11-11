package com.nuvio.app.features.cast.compat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamTraitsParserTest {

    private fun parse(
        name: String? = null,
        title: String? = null,
        description: String? = null,
        filename: String? = null,
        url: String? = null,
    ) = StreamTraitsParser.parse(StreamTextInput(name, title, description, filename, url))

    // ------------------------------------------------------------ realistic addon output

    @Test
    fun `torrentio 4k DV HDR remux style title`() {
        val t = parse(
            name = "Torrentio\n4k DV | HDR",
            title = "Movie.2023.2160p.WEB-DL.DDP5.1.Atmos.DV.HDR.H.265-GROUP.mkv\n👤 42 💾 18.2 GB ⚙️ ThePirateBay",
        )
        assertEquals(2160, t.height)
        assertEquals(VideoCodec.HEVC, t.videoCodec)
        assertEquals(setOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10), t.hdrFormats)
        assertTrue(t.hdrStated)
        assertEquals(setOf(AudioCodec.EAC3), t.audioCodecs)
        assertTrue(t.hasAtmos)
        assertEquals(MediaContainer.MKV, t.container)
        assertFalse(t.is3D)
    }

    @Test
    fun `simple webrip x264 aac`() {
        val t = parse(title = "1080p WEBRip x264 AAC")
        assertEquals(1080, t.height)
        assertEquals(VideoCodec.H264, t.videoCodec)
        assertEquals(setOf(AudioCodec.AAC), t.audioCodecs)
        assertFalse(t.hdrStated)
        assertEquals(MediaContainer.UNKNOWN, t.container)
    }

    @Test
    fun `yts style filename with mp4 extension`() {
        val t = parse(title = "Movie (2019) 1080p.BluRay.x264.AAC5.1-[YTS.MX].mp4")
        assertEquals(1080, t.height)
        assertEquals(VideoCodec.H264, t.videoCodec)
        assertEquals(setOf(AudioCodec.AAC), t.audioCodecs)
        assertEquals(MediaContainer.MP4, t.container)
    }

    @Test
    fun `comet style multiline description`() {
        val t = parse(
            name = "[RD⚡] Comet 1080p",
            description = "Show.S01E02.1080p.AMZN.WEB-DL.DDP5.1.H.264-NTb\n💾 2.1 GB 🔎 Torrentio\n🌐 English",
        )
        assertEquals(1080, t.height)
        assertEquals(VideoCodec.H264, t.videoCodec)
        assertEquals(setOf(AudioCodec.EAC3), t.audioCodecs)
    }

    @Test
    fun `mediafusion style with emoji separators`() {
        val t = parse(
            name = "MediaFusion | ⚡ RD 4K",
            description = "📂 Movie 2024\n💾 22.4 GB\n📺 HDR10+ 🎞️ HEVC 🎧 TrueHD Atmos 7.1",
        )
        assertEquals(2160, t.height)
        assertEquals(VideoCodec.HEVC, t.videoCodec)
        assertTrue(HdrFormat.HDR10_PLUS in t.hdrFormats)
        assertTrue(HdrFormat.HDR10 in t.hdrFormats, "HDR10+ implies an HDR10 base layer")
        assertEquals(setOf(AudioCodec.TRUEHD), t.audioCodecs)
        assertTrue(t.hasAtmos)
    }

    // ------------------------------------------------------------ height

    @Test
    fun `uhd and 4k map to 2160`() {
        assertEquals(2160, parse(title = "UHD BluRay").height)
        assertEquals(2160, parse(name = "4K").height)
    }

    @Test
    fun `720p and 480p parse`() {
        assertEquals(720, parse(title = "Show.S02E01.720p.HDTV.x264").height)
        assertEquals(480, parse(title = "Old.Movie.480p.DVDRip").height)
    }

    @Test
    fun `highest stated resolution wins`() {
        assertEquals(2160, parse(name = "1080p", title = "Movie.2160p.WEB-DL").height)
    }

    @Test
    fun `dimensions like 3840x1600 count as 2160`() {
        assertEquals(2160, parse(description = "Video: HEVC 3840x1600 10bit").height)
    }

    @Test
    fun `bare HD does not imply 720`() {
        assertNull(parse(title = "Movie HD Quality").height)
    }

    // ------------------------------------------------------------ video codec

    @Test
    fun `dotted h dot 265 is hevc`() {
        assertEquals(VideoCodec.HEVC, parse(title = "Movie.2160p.H.265").videoCodec)
    }

    @Test
    fun `avc remux is h264`() {
        assertEquals(VideoCodec.H264, parse(title = "Movie.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1").videoCodec)
    }

    @Test
    fun `av1 10bit opus`() {
        val t = parse(title = "Movie.2022.1080p.WEB.AV1.10bit.Opus.5.1.webm")
        assertEquals(VideoCodec.AV1, t.videoCodec)
        assertEquals(10, t.bitDepth)
        assertEquals(setOf(AudioCodec.OPUS), t.audioCodecs)
        assertEquals(MediaContainer.WEBM, t.container)
    }

    @Test
    fun `xvid and divx`() {
        assertEquals(VideoCodec.XVID, parse(title = "Movie.DVDRip.XviD-GRP.avi").videoCodec)
        assertEquals(VideoCodec.XVID, parse(title = "Movie DivX").videoCodec)
    }

    @Test
    fun `vp9 and vc-1 and mpeg-2`() {
        assertEquals(VideoCodec.VP9, parse(title = "Clip 2160p VP9").videoCodec)
        assertEquals(VideoCodec.VC1, parse(title = "Movie.1080p.BluRay.VC-1.TrueHD").videoCodec)
        assertEquals(VideoCodec.MPEG2, parse(title = "Movie.DVD9.MPEG-2.AC3").videoCodec)
    }

    @Test
    fun `hi10p is 10 bit`() {
        assertEquals(10, parse(title = "[Group] Anime - 01 [1080p Hi10P FLAC]").bitDepth)
    }

    // ------------------------------------------------------------ HDR

    @Test
    fun `dvdrip is not dolby vision`() {
        val t = parse(title = "Movie.2004.DVDRip.XviD")
        assertTrue(t.hdrFormats.isEmpty())
        assertFalse(t.hdrStated)
    }

    @Test
    fun `hdrip is not hdr`() {
        val t = parse(title = "Movie.2023.HDRip.x264.AAC")
        assertTrue(t.hdrFormats.isEmpty())
        assertFalse(t.hdrStated)
    }

    @Test
    fun `dv profile 5 without hdr10`() {
        val t = parse(title = "Movie.2160p.WEB-DL.DV.P5.HEVC")
        assertEquals(setOf(HdrFormat.DOLBY_VISION), t.hdrFormats)
        assertEquals(5, t.dolbyVisionProfile)
    }

    @Test
    fun `dovi profile 8 with hdr10`() {
        val t = parse(title = "Movie 2160p DoVi P8 HDR10 HEVC")
        assertEquals(setOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10), t.hdrFormats)
        assertEquals(8, t.dolbyVisionProfile)
    }

    @Test
    fun `profile 7 written out`() {
        val t = parse(description = "Dolby Vision Profile 7 FEL")
        assertTrue(HdrFormat.DOLBY_VISION in t.hdrFormats)
        assertEquals(7, t.dolbyVisionProfile)
    }

    @Test
    fun `hlg and sdr`() {
        assertEquals(setOf(HdrFormat.HLG), parse(title = "Broadcast.2160p.HLG.HEVC").hdrFormats)
        val sdr = parse(title = "Movie.2160p.SDR.x265")
        assertTrue(sdr.hdrFormats.isEmpty())
        assertTrue(sdr.hdrStated)
    }

    @Test
    fun `hdr10plus spelled out`() {
        val t = parse(title = "Movie.2160p.HDR10Plus.HEVC")
        assertTrue(HdrFormat.HDR10_PLUS in t.hdrFormats)
    }

    // ------------------------------------------------------------ audio

    @Test
    fun `ddp is eac3 not ac3`() {
        assertEquals(setOf(AudioCodec.EAC3), parse(title = "Show.1080p.DDP5.1.H.264").audioCodecs)
        assertEquals(setOf(AudioCodec.EAC3), parse(title = "Show 1080p DD+ 5.1").audioCodecs)
        assertEquals(setOf(AudioCodec.EAC3), parse(title = "Show 1080p E-AC-3").audioCodecs)
    }

    @Test
    fun `dd5 1 and ac3 are ac3`() {
        assertEquals(setOf(AudioCodec.AC3), parse(title = "Movie.720p.BluRay.DD5.1.x264").audioCodecs)
        assertEquals(setOf(AudioCodec.AC3), parse(title = "Movie.DVDRip.AC3").audioCodecs)
    }

    @Test
    fun `dts-hd ma is dts_hd only`() {
        assertEquals(setOf(AudioCodec.DTS_HD), parse(title = "Movie.1080p.BluRay.DTS-HD.MA.7.1.x264").audioCodecs)
    }

    @Test
    fun `dts x is dts_hd and plain dts is dts`() {
        assertEquals(setOf(AudioCodec.DTS_HD), parse(title = "Movie 2160p DTS:X HEVC").audioCodecs)
        assertEquals(setOf(AudioCodec.DTS), parse(title = "Movie.1080p.BluRay.DTS.x264").audioCodecs)
    }

    @Test
    fun `truehd atmos sets flag without extra codec`() {
        val t = parse(title = "Movie.2160p.UHD.BluRay.REMUX.TrueHD.Atmos.7.1.HEVC")
        assertEquals(setOf(AudioCodec.TRUEHD), t.audioCodecs)
        assertTrue(t.hasAtmos)
    }

    @Test
    fun `multiple audio tracks`() {
        val t = parse(title = "Movie.1080p.BluRay.x264.DTS-HD.MA.5.1.AC3.AAC")
        assertEquals(setOf(AudioCodec.DTS_HD, AudioCodec.AC3, AudioCodec.AAC), t.audioCodecs)
    }

    @Test
    fun `flac mp3 and lpcm`() {
        assertEquals(setOf(AudioCodec.FLAC), parse(title = "Concert 1080p FLAC").audioCodecs)
        assertEquals(setOf(AudioCodec.MP3), parse(title = "Movie.DVDRip.XviD.MP3").audioCodecs)
        assertEquals(setOf(AudioCodec.PCM), parse(title = "Movie.1080p.BluRay.LPCM.2.0").audioCodecs)
    }

    // ------------------------------------------------------------ container

    @Test
    fun `telesync TS is not an mpeg-ts container`() {
        val t = parse(title = "Movie.2025.TS.x264-GRP")
        assertEquals(MediaContainer.UNKNOWN, t.container)
    }

    @Test
    fun `ts extension is mpeg-ts`() {
        assertEquals(MediaContainer.MPEG_TS, parse(filename = "recording.ts").container)
        assertEquals(MediaContainer.MPEG_TS, parse(filename = "Movie.2160p.m2ts").container)
    }

    @Test
    fun `hls url with query string`() {
        val t = parse(url = "https://cdn.example.com/live/master.m3u8?token=abc.mkv&exp=1")
        assertEquals(MediaContainer.HLS, t.container)
    }

    @Test
    fun `url only container detection strips query`() {
        val t = parse(name = "Debrid", url = "https://dl.example.net/d/XYZ/Movie.2160p.HEVC.mp4?download=1")
        assertEquals(MediaContainer.MP4, t.container)
        assertEquals(2160, t.height)
        assertEquals(VideoCodec.HEVC, t.videoCodec)
    }

    @Test
    fun `percent encoded filename in url`() {
        val t = parse(url = "https://host.example/files/Movie%202020%201080p%20x265%20DDP5.1.mkv")
        assertEquals(MediaContainer.MKV, t.container)
        assertEquals(1080, t.height)
        assertEquals(VideoCodec.HEVC, t.videoCodec)
        assertEquals(setOf(AudioCodec.EAC3), t.audioCodecs)
    }

    @Test
    fun `filename hint wins over url extension`() {
        val t = parse(filename = "Movie.mkv", url = "https://proxy.example/stream/abc.mp4")
        assertEquals(MediaContainer.MKV, t.container)
    }

    @Test
    fun `dash mpd url`() {
        assertEquals(MediaContainer.DASH, parse(url = "https://cdn.example/v/manifest.mpd").container)
    }

    @Test
    fun `explicit container word`() {
        assertEquals(MediaContainer.MKV, parse(name = "Addon", description = "Format: MKV").container)
        assertEquals(MediaContainer.HLS, parse(name = "Live HLS 720p").container)
    }

    @Test
    fun `host names do not leak into traits`() {
        val t = parse(url = "https://hdr-dv-4k.example.com/abc123")
        assertTrue(t.hdrFormats.isEmpty())
        assertNull(t.height)
    }

    // ------------------------------------------------------------ 3D

    @Test
    fun `3d hsbs detected`() {
        assertTrue(parse(title = "Movie.2012.3D.1080p.BluRay.Half-SBS.x264").is3D)
        assertTrue(parse(title = "Movie 3D HSBS 1080p").is3D)
    }

    @Test
    fun `3d in an unrelated context is not flagged`() {
        assertFalse(parse(title = "Making of the 3D effects 1080p").is3D)
    }

    // ------------------------------------------------------------ empty

    @Test
    fun `empty input is all unknown`() {
        assertEquals(StreamTraits(), parse())
        assertEquals(StreamTraits(), parse(name = "  ", title = ""))
    }

    @Test
    fun `stream with only an addon label stays unknown`() {
        val t = parse(name = "Torrentio", title = "Movie Title")
        assertNull(t.height)
        assertEquals(VideoCodec.UNKNOWN, t.videoCodec)
        assertEquals(MediaContainer.UNKNOWN, t.container)
        assertTrue(t.audioCodecs.isEmpty())
    }
}
