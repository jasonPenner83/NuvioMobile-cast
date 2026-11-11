package com.nuvio.app.features.cast.compat

/**
 * Session-only memory of stream encodings that failed to cast, so similar streams are demoted.
 * Not persisted: receiver failures are often transient (network, expired links).
 */
object CastFailureMemory {
    private val failed = mutableSetOf<String>()

    fun signature(traits: StreamTraits): String =
        "${traits.videoCodec}|${traits.container}|${traits.height ?: 0}"

    fun recordFailure(traits: StreamTraits) {
        failed += signature(traits)
    }

    fun isFailed(traits: StreamTraits): Boolean = signature(traits) in failed

    fun clear() {
        failed.clear()
    }
}
