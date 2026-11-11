package com.nuvio.app.features.cast.compat

/**
 * Infers [StreamTraits] from the free text addons attach to a stream (name, title,
 * description), plus the filename hint and the URL path.
 *
 * Addon text is messy: emojis, newlines, dots/underscores as separators, brackets.
 * Everything is lowercased and collapsed to a single space-separated string before
 * matching, keeping only letters, digits, '+' and '-' (needed for "HDR10+", "DD+",
 * "DTS-HD", "E-AC-3"). Tokens are matched with explicit alphanumeric boundaries so
 * "DV" does not hit "DVDRip", "HDR" does not hit "HDRip", and so on.
 *
 * The parser reports what the text claims; it never guesses. Missing information stays
 * unknown so the evaluator can return a "maybe" rather than a false "compatible".
 */
object StreamTraitsParser {

    fun parse(input: StreamTextInput): StreamTraits {
        val urlPath = input.url?.let(::urlPath)
        val rawSources = listOfNotNull(input.name, input.title, input.description, input.filename, urlPath)
            .filter { it.isNotBlank() }
        if (rawSources.isEmpty()) return StreamTraits()

        val text = " " + rawSources.joinToString(" ") { normalize(it) } + " "

        val hdr = parseHdr(text)
        return StreamTraits(
            height = parseHeight(text),
            videoCodec = parseVideoCodec(text),
            hdrFormats = hdr.formats,
            hdrStated = hdr.stated,
            dolbyVisionProfile = hdr.dvProfile,
            bitDepth = parseBitDepth(text),
            audioCodecs = parseAudio(text),
            hasAtmos = rx("atmos").containsMatchIn(text),
            container = parseContainer(input, urlPath, text),
            is3D = parse3D(text),
        )
    }

    // ---------------------------------------------------------------- normalisation

    private fun normalize(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastSpace = true
        for (ch in raw.lowercase()) {
            val keep = ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '-'
            if (keep) {
                sb.append(ch); lastSpace = false
            } else if (!lastSpace) {
                sb.append(' '); lastSpace = true
            }
        }
        return sb.toString().trim()
    }

    /** Path portion of a URL, percent-decoded, without scheme, host, query or fragment. */
    private fun urlPath(url: String): String {
        var s = url.trim()
        val cut = s.indexOfAny(charArrayOf('?', '#'))
        if (cut >= 0) s = s.substring(0, cut)
        val scheme = s.indexOf("://")
        if (scheme >= 0) {
            val slash = s.indexOf('/', scheme + 3)
            s = if (slash >= 0) s.substring(slash) else ""
        }
        return percentDecode(s)
    }

    internal fun percentDecode(s: String): String {
        if ('%' !in s) return s
        val bytes = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val hi = hexVal(s[i + 1]); val lo = hexVal(s[i + 2])
                if (hi >= 0 && lo >= 0) {
                    bytes += ((hi shl 4) or lo).toByte(); i += 3; continue
                }
            }
            // Encode the literal char as UTF-8 bytes so mixed input decodes correctly.
            c.toString().encodeToByteArray().forEach { bytes += it }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun hexVal(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }

    // ---------------------------------------------------------------- regex helpers

    /** Not preceded by a letter/digit. */
    private const val B = "(?<![a-z0-9])"
    /** Not followed by a letter/digit. */
    private const val E = "(?![a-z0-9])"
    /** Not followed by a letter (digits allowed, for channel suffixes like "aac5 1", "ddp5 1"). */
    private const val EA = "(?![a-z])"

    private fun rx(body: String, end: String = E) = Regex("$B(?:$body)$end")

    // ---------------------------------------------------------------- height

    private val heightPatterns: List<Pair<Regex, Int>> = listOf(
        rx("2160[pi]|4k|uhd") to 2160,
        rx("1440p") to 1440,
        rx("1080[pi]|fhd") to 1080,
        rx("720p") to 720,
        rx("576[pi]") to 576,
        rx("480[pi]|sd") to 480,
    )
    private val dimensions = Regex("$B(\\d{3,4}) ?x ?(\\d{3,4})$E")

    private fun parseHeight(text: String): Int? {
        val found = heightPatterns.filter { it.first.containsMatchIn(text) }.map { it.second }.toMutableList()
        dimensions.findAll(text).forEach { m ->
            val w = m.groupValues[1].toInt(); val h = m.groupValues[2].toInt()
            if (w in 640..7680 && h in 360..4320 && w > h) found += normalizeDimensionHeight(w, h)
        }
        return found.maxOrNull()
    }

    /** Scope/letterboxed releases ("3840x1600") still count as their nominal tier. */
    private fun normalizeDimensionHeight(w: Int, h: Int): Int = when {
        w >= 3800 -> 2160
        w >= 2500 -> 1440
        w >= 1900 -> 1080
        w >= 1260 -> 720
        else -> h
    }

    // ---------------------------------------------------------------- video codec

    private val videoPatterns: List<Pair<Regex, VideoCodec>> = listOf(
        rx("av1") to VideoCodec.AV1,
        rx("x ?-?265|h ?-?265|hevc") to VideoCodec.HEVC,
        rx("vp ?-?9") to VideoCodec.VP9,
        rx("vp ?-?8") to VideoCodec.VP8,
        rx("x ?-?264|h ?-?264|avc") to VideoCodec.H264,
        rx("vc ?-?1") to VideoCodec.VC1,
        rx("mpeg ?-?2") to VideoCodec.MPEG2,
        rx("xvid|divx") to VideoCodec.XVID,
    )

    private fun parseVideoCodec(text: String): VideoCodec =
        videoPatterns.firstOrNull { it.first.containsMatchIn(text) }?.second ?: VideoCodec.UNKNOWN

    // ---------------------------------------------------------------- HDR

    private data class Hdr(val formats: Set<HdrFormat>, val stated: Boolean, val dvProfile: Int?)

    private val hdr10Plus = rx("hdr ?-?10 ?(?:\\+|plus)", end = "(?![a-z0-9])")
    private val hdr10 = rx("hdr ?-?10|hdr")
    private val dolbyVision = rx("dv|dovi|dolby ?vision")
    private val hlg = rx("hlg")
    private val sdr = rx("sdr")
    private val dvProfileNear = Regex("$B(?:dv|dovi|dolby ?vision)[ -]?(?:p|profile ?)([4-9])$E")
    private val profileWord = Regex("${B}profile ?([4-9])$E")

    private fun parseHdr(text: String): Hdr {
        val formats = mutableSetOf<HdrFormat>()
        val plus = hdr10Plus.containsMatchIn(text)
        if (plus) {
            // HDR10+ always rides on an HDR10 base layer.
            formats += HdrFormat.HDR10_PLUS; formats += HdrFormat.HDR10
        }
        val withoutPlus = hdr10Plus.replace(text, " ")
        if (hdr10.containsMatchIn(withoutPlus)) formats += HdrFormat.HDR10
        val dv = dolbyVision.containsMatchIn(text)
        if (dv) formats += HdrFormat.DOLBY_VISION
        if (hlg.containsMatchIn(text)) formats += HdrFormat.HLG

        val profile = if (dv) {
            (dvProfileNear.find(text) ?: profileWord.find(text))?.groupValues?.get(1)?.toInt()
        } else null

        val stated = formats.isNotEmpty() || sdr.containsMatchIn(text)
        return Hdr(formats, stated, profile)
    }

    // ---------------------------------------------------------------- bit depth

    private val bit10 = rx("10 ?-?bits?|hi10p?")
    private val bit12 = rx("12 ?-?bits?")
    private val bit8 = rx("8 ?-?bits?")

    private fun parseBitDepth(text: String): Int? = when {
        bit12.containsMatchIn(text) -> 12
        bit10.containsMatchIn(text) -> 10
        bit8.containsMatchIn(text) -> 8
        else -> null
    }

    // ---------------------------------------------------------------- audio

    private val eac3 = Regex("$B(?:ddp|dd\\+|eac3|e-?ac-?3|e ac 3|dolby digital plus)$EA")
    private val ac3 = Regex("$B(?:ac-?3|dd|dolby digital)$EA")
    // "DTS:X" must stand alone so "DTS.x264" is not read as DTS:X.
    private val dtsHd = Regex("$B(?:(?:dts ?-?hd(?: ?-?ma)?|dts ?-?ma)$EA|dts ?-?x$E)")
    private val dts = Regex("${B}dts$EA")
    private val simpleAudio: List<Pair<Regex, AudioCodec>> = listOf(
        Regex("${B}aac$EA") to AudioCodec.AAC,
        Regex("${B}mp3$EA") to AudioCodec.MP3,
        Regex("${B}opus$EA") to AudioCodec.OPUS,
        Regex("${B}vorbis$EA") to AudioCodec.VORBIS,
        Regex("${B}flac$EA") to AudioCodec.FLAC,
        Regex("$B(?:l ?-?pcm|pcm)$EA") to AudioCodec.PCM,
        Regex("$B(?:truehd|true ?-?hd)$EA") to AudioCodec.TRUEHD,
    )

    private fun parseAudio(text: String): Set<AudioCodec> {
        val out = linkedSetOf<AudioCodec>()
        simpleAudio.forEach { (r, c) -> if (r.containsMatchIn(text)) out += c }

        // Remove the "plus"/HD variants before testing for their core codec so
        // "DDP5.1" doesn't also read as AC3 and "DTS-HD MA" doesn't also read as DTS.
        if (eac3.containsMatchIn(text)) out += AudioCodec.EAC3
        if (ac3.containsMatchIn(eac3.replace(text, " "))) out += AudioCodec.AC3

        if (dtsHd.containsMatchIn(text)) out += AudioCodec.DTS_HD
        if (dts.containsMatchIn(dtsHd.replace(text, " "))) out += AudioCodec.DTS
        return out
    }

    // ---------------------------------------------------------------- container

    private val extensionMap = mapOf(
        "mp4" to MediaContainer.MP4,
        "m4v" to MediaContainer.MP4,
        "webm" to MediaContainer.WEBM,
        "mkv" to MediaContainer.MKV,
        "ts" to MediaContainer.MPEG_TS,
        "m2ts" to MediaContainer.MPEG_TS,
        "m3u8" to MediaContainer.HLS,
        "mpd" to MediaContainer.DASH,
        "avi" to MediaContainer.AVI,
    )
    private val extAlternation = extensionMap.keys.sortedByDescending { it.length }.joinToString("|")
    /** Extension at the very end of a filename / URL path. */
    private val trailingExt = Regex("\\.($extAlternation)\\s*$", RegexOption.IGNORE_CASE)
    /** Extension at the end of a token inside free text (a filename embedded in a title). */
    private val embeddedExt = Regex("\\.($extAlternation)(?=\\s|$|[\"')\\]])", RegexOption.IGNORE_CASE)

    private val containerWords: List<Pair<Regex, MediaContainer>> = listOf(
        rx("mpeg-?ts|mpeg ts") to MediaContainer.MPEG_TS,
        rx("m3u8|hls") to MediaContainer.HLS,
        rx("mkv") to MediaContainer.MKV,
        rx("mp4") to MediaContainer.MP4,
        rx("webm") to MediaContainer.WEBM,
    )

    private fun parseContainer(input: StreamTextInput, urlPath: String?, text: String): MediaContainer {
        input.filename?.let { trailingExt.find(it.trim()) }?.let { return extensionMap.getValue(it.groupValues[1].lowercase()) }
        urlPath?.let { trailingExt.find(it.trim()) }?.let { return extensionMap.getValue(it.groupValues[1].lowercase()) }

        // Filenames are often embedded in titles/descriptions; the last one wins.
        listOfNotNull(input.title, input.description, input.name).forEach { src ->
            embeddedExt.findAll(src).lastOrNull()?.let { return extensionMap.getValue(it.groupValues[1].lowercase()) }
        }
        return containerWords.firstOrNull { it.first.containsMatchIn(text) }?.second ?: MediaContainer.UNKNOWN
    }

    // ---------------------------------------------------------------- 3D

    private val strong3D = rx("h-?sbs|half ?-?sbs|h-?ou|half ?-?ou|3d ?-?(?:sbs|ou|tab|mvc)")
    private val token3D = rx("3d")
    private val layout3D = rx("sbs|ou|tab|mvc")

    private fun parse3D(text: String): Boolean =
        strong3D.containsMatchIn(text) || (token3D.containsMatchIn(text) && layout3D.containsMatchIn(text))
}
