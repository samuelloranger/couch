package cloud.samlo.couch.mosaic

import kotlin.math.abs

/**
 * The D-pad's spatial rule for the Mosaic, on plain boxes so it can be tested on a JVM. Left and
 * Right stay on the row (boxes that overlap vertically) and stop at its ends; Up and Down take the
 * nearest box beyond, preferring the one straight across. Ties go to the earlier box, so Right from
 * the tall hero lands on the upper tile row.
 */
object MosaicNav {
    const val UP = 0
    const val DOWN = 1
    const val LEFT = 2
    const val RIGHT = 3

    /** Slack for boxes that touch: scaled neighbours never count as overlapping. */
    private const val TOLERANCE = 2

    /** The index of the box [direction] of [from] among [boxes], or -1 when it is the edge. */
    fun pick(from: Box, direction: Int, boxes: List<Box>): Int {
        var best = -1
        var bestScore = Int.MAX_VALUE
        boxes.forEachIndexed { i, b ->
            if (b === from) return@forEachIndexed
            val score = score(from, direction, b)
            if (score >= 0 && score < bestScore) {
                best = i
                bestScore = score
            }
        }
        return best
    }

    private fun score(from: Box, direction: Int, b: Box): Int {
        val cx = abs((from.x + from.right) - (b.x + b.right)) / 2
        val cy = abs((from.y + from.bottom) - (b.y + b.bottom)) / 2
        val overlapV = minOf(from.bottom, b.bottom) - maxOf(from.y, b.y)
        return when (direction) {
            UP -> if (b.bottom <= from.y + TOLERANCE) (from.y - b.bottom).coerceAtLeast(0) + cx else -1
            DOWN -> if (b.y >= from.bottom - TOLERANCE) (b.y - from.bottom).coerceAtLeast(0) + cx else -1
            LEFT -> if (b.right <= from.x + TOLERANCE && overlapV > 0) (from.x - b.right).coerceAtLeast(0) * 4 + cy else -1
            RIGHT -> if (b.x >= from.right - TOLERANCE && overlapV > 0) (b.x - from.right).coerceAtLeast(0) * 4 + cy else -1
            else -> -1
        }
    }
}
