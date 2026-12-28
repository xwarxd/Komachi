package eu.kanade.presentation.updates

import eu.kanade.presentation.util.formatChapterNumber
import tachiyomi.domain.chapter.service.calculateChapterGap

/**
 * Sums up chapter [numbers], such as "21–30, 35". Null if any of them is unknown, since it would go unmentioned.
 */
internal fun formatChapterRanges(numbers: List<Double>): String? {
    if (numbers.isEmpty() || numbers.any { it < 0 }) return null

    val ranges = mutableListOf<ClosedFloatingPointRange<Double>>()
    for (number in numbers.distinct().sorted()) {
        val last = ranges.lastOrNull()
        if (last != null && calculateChapterGap(number, last.endInclusive) <= 0) {
            ranges[ranges.lastIndex] = last.start..number
        } else {
            ranges += number..number
        }
    }
    return ranges.joinToString { range ->
        val start = formatChapterNumber(range.start)
        if (range.start == range.endInclusive) start else "$start–${formatChapterNumber(range.endInclusive)}"
    }
}
