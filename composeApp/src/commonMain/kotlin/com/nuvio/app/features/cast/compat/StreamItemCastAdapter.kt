package com.nuvio.app.features.cast.compat

import com.nuvio.app.features.streams.StreamItem

/** Text fields of an addon stream that describe its encoding, for [StreamTraitsParser]. */
fun StreamItem.toCastTextInput(): StreamTextInput = StreamTextInput(
    name = name,
    title = title,
    description = description,
    filename = behaviorHints.filename,
    url = playableDirectUrl,
)

/** Parsed encoding traits for this stream. */
fun StreamItem.castTraits(): StreamTraits = StreamTraitsParser.parse(toCastTextInput())

/** Evaluates and orders streams for casting to [profile], best candidates first. */
fun List<StreamItem>.rankForCast(
    profile: CastDeviceProfile,
    previouslyFailed: (StreamItem) -> Boolean = { false },
): List<RankedCastStream<StreamItem>> = CastCompatEvaluator.rank(
    items = this,
    profile = profile,
    traitsOf = { it.castTraits() },
    previouslyFailed = previouslyFailed,
)
