package com.nuvio.app.features.cast.compat

data class RankedCastStream<T>(val item: T, val result: CastCompatResult)

/**
 * Decides whether a stream (described by [StreamTraits]) will play on a [CastDeviceProfile]
 * through the Default Media Receiver, and ranks candidate streams for the cast picker.
 *
 * Verdict: any blocking [CastCompatReason] -> INCOMPATIBLE; otherwise any non-blocking reason
 * -> MAYBE; otherwise COMPATIBLE. When [CastDeviceProfile.isFilterBypassed] is true, every stream
 * is COMPATIBLE and only quality ordering applies.
 */
object CastCompatEvaluator {

    // Score weights (only used to order streams that share a verdict).
    /** Points per 10 lines of effective (capped) resolution: 2160p = 216, 1080p = 108. */
    private const val HEIGHT_DIVISOR = 10
    /** Stream carries HDR the device can actually output as HDR. */
    private const val HDR_SUPPORTED_BONUS = 40
    /** Containers the receiver plays most reliably. */
    private const val PREFERRED_CONTAINER_BONUS = 20
    /** Supported but less battle-tested containers (DASH, MPEG-TS). */
    private const val OTHER_CONTAINER_BONUS = 10
    /** Each non-blocking concern (unknowns, MKV, passthrough, HDR downgrade). */
    private const val MAYBE_REASON_PENALTY = 15
    /** A similar stream already failed on this device: push it to the bottom of its tier. */
    private const val PREVIOUSLY_FAILED_PENALTY = 500

    private val PREFERRED_CONTAINERS = setOf(MediaContainer.MP4, MediaContainer.WEBM, MediaContainer.HLS)

    fun evaluate(
        traits: StreamTraits,
        profile: CastDeviceProfile,
        previouslyFailed: Boolean = false,
    ): CastCompatResult {
        if (profile.isFilterBypassed) return evaluateBypassed(traits, previouslyFailed)

        val reasons = linkedSetOf<CastCompatReason>()

        val effectiveHeight = evaluateVideo(traits, profile, reasons)
        val hdrPlayable = evaluateHdr(traits, profile, reasons)
        evaluateAudio(traits, profile, reasons)
        evaluateContainer(traits, profile, reasons)
        if (traits.is3D) reasons += CastCompatReason.IS_3D
        if (previouslyFailed) reasons += CastCompatReason.PREVIOUSLY_FAILED

        val sortedReasons = reasons.sortedBy { it.ordinal }
        val verdict = when {
            sortedReasons.any { it.blocking } -> CastCompatVerdict.INCOMPATIBLE
            sortedReasons.isNotEmpty() -> CastCompatVerdict.MAYBE
            else -> CastCompatVerdict.COMPATIBLE
        }

        var score = (effectiveHeight ?: 0) / HEIGHT_DIVISOR
        if (hdrPlayable) score += HDR_SUPPORTED_BONUS
        score += when (traits.container) {
            in PREFERRED_CONTAINERS -> PREFERRED_CONTAINER_BONUS
            MediaContainer.DASH, MediaContainer.MPEG_TS -> OTHER_CONTAINER_BONUS
            else -> 0
        }
        score -= sortedReasons.count { !it.blocking && it != CastCompatReason.PREVIOUSLY_FAILED } *
            MAYBE_REASON_PENALTY
        if (previouslyFailed) score -= PREVIOUSLY_FAILED_PENALTY

        return CastCompatResult(verdict = verdict, reasons = sortedReasons, score = score, traits = traits)
    }

    /**
     * Device runs the Nuvio TV app and the user chose to skip filtering: everything is listed as
     * COMPATIBLE and ordered purely by quality (device caps ignored). A previous failure still
     * lowers the score but does not change the verdict.
     */
    private fun evaluateBypassed(traits: StreamTraits, previouslyFailed: Boolean): CastCompatResult {
        var score = (traits.height ?: 0) / HEIGHT_DIVISOR
        if (traits.hdrFormats.isNotEmpty()) score += HDR_SUPPORTED_BONUS
        if (previouslyFailed) score -= PREVIOUSLY_FAILED_PENALTY
        return CastCompatResult(
            verdict = CastCompatVerdict.COMPATIBLE,
            reasons = emptyList(),
            score = score,
            traits = traits,
        )
    }

    fun <T> rank(
        items: List<T>,
        profile: CastDeviceProfile,
        traitsOf: (T) -> StreamTraits,
        previouslyFailed: (T) -> Boolean = { false },
    ): List<RankedCastStream<T>> =
        items
            .map { RankedCastStream(it, evaluate(traitsOf(it), profile, previouslyFailed(it))) }
            // sortedWith is stable, so ties keep their original (addon) order.
            .sortedWith(
                compareBy<RankedCastStream<T>> { it.result.verdict.ordinal }
                    .thenByDescending { it.result.score },
            )

    /** Returns the effective (capped) height used for scoring, or null when unknown/unplayable. */
    private fun evaluateVideo(
        traits: StreamTraits,
        profile: CastDeviceProfile,
        reasons: MutableSet<CastCompatReason>,
    ): Int? {
        val height = traits.height
        val codec = traits.videoCodec

        if (codec != VideoCodec.UNKNOWN) {
            val cap = profile.maxHeightByCodec[codec]
            if (cap == null) {
                reasons += CastCompatReason.VIDEO_CODEC_UNSUPPORTED
                return null
            }
            return when {
                height == null -> {
                    reasons += CastCompatReason.RESOLUTION_UNKNOWN
                    null
                }
                height > cap -> {
                    reasons += CastCompatReason.RESOLUTION_TOO_HIGH
                    null
                }
                else -> height
            }
        }

        reasons += CastCompatReason.VIDEO_CODEC_UNKNOWN
        if (height == null) {
            reasons += CastCompatReason.RESOLUTION_UNKNOWN
            return null
        }
        val maxCap = profile.maxHeightByCodec.values.maxOrNull() ?: 0
        if (height > maxCap) {
            reasons.remove(CastCompatReason.VIDEO_CODEC_UNKNOWN)
            reasons += CastCompatReason.RESOLUTION_TOO_HIGH
            return null
        }
        return height
    }

    /** Returns true when the stream's HDR will be output as HDR on this device. */
    private fun evaluateHdr(
        traits: StreamTraits,
        profile: CastDeviceProfile,
        reasons: MutableSet<CastCompatReason>,
    ): Boolean {
        val formats = traits.hdrFormats
        if (formats.isEmpty()) return false

        val deviceHasDv = HdrFormat.DOLBY_VISION in profile.hdrFormats
        val hasDv = HdrFormat.DOLBY_VISION in formats

        // DV profile 5 has no HDR10 base layer: non-DV devices render wrong (green/purple) colours.
        if (hasDv && !deviceHasDv && traits.dolbyVisionProfile == 5) {
            reasons += CastCompatReason.DOLBY_VISION_NO_FALLBACK
            return false
        }

        val playable = formats.any { format ->
            format in profile.hdrFormats ||
                (format == HdrFormat.HDR10_PLUS && HdrFormat.HDR10 in profile.hdrFormats)
        }
        if (!playable) {
            // Either the device has no HDR at all, or the only layer is DV of unknown profile on a
            // non-DV device (often profile 5 on WEB-DLs) — we can't be sure it will look right.
            reasons += CastCompatReason.HDR_DOWNGRADE
        }
        return playable
    }

    private fun evaluateAudio(
        traits: StreamTraits,
        profile: CastDeviceProfile,
        reasons: MutableSet<CastCompatReason>,
    ) {
        val stated = traits.audioCodecs - AudioCodec.UNKNOWN
        val hasUnknownTrack = AudioCodec.UNKNOWN in traits.audioCodecs
        if (stated.isEmpty()) {
            reasons += CastCompatReason.AUDIO_UNKNOWN
            return
        }
        val decodable = stated.any { it in profile.audioDecode }
        if (decodable) return

        val passable = profile.passthroughEnabled && stated.any { it in profile.audioPassthrough }
        when {
            passable -> reasons += CastCompatReason.PASSTHROUGH_REQUIRED
            // An unstated extra track might be playable; don't hard-block.
            hasUnknownTrack -> reasons += CastCompatReason.AUDIO_UNKNOWN
            else -> reasons += CastCompatReason.AUDIO_UNSUPPORTED
        }
    }

    private fun evaluateContainer(
        traits: StreamTraits,
        profile: CastDeviceProfile,
        reasons: MutableSet<CastCompatReason>,
    ) {
        when (val container = traits.container) {
            MediaContainer.MKV -> reasons += CastCompatReason.CONTAINER_MKV
            MediaContainer.AVI -> reasons += CastCompatReason.CONTAINER_UNSUPPORTED
            MediaContainer.UNKNOWN -> reasons += CastCompatReason.CONTAINER_UNKNOWN
            else -> if (container !in profile.containers) reasons += CastCompatReason.CONTAINER_UNSUPPORTED
        }
        if (traits.videoCodec == VideoCodec.HEVC &&
            traits.container == MediaContainer.MPEG_TS &&
            !profile.hevcInMpegTs
        ) {
            reasons += CastCompatReason.HEVC_IN_TS
        }
    }
}
