package com.binaryunit.aodled.render

// Cutout "snake", Material's indeterminate circular progress indicator on the hole's outline: the lit arc stretches
// from 20° to 270° of the outline and shrinks back, four strokes per cycle, while the whole of it keeps turning
// clockwise, so every stroke starts and stops somewhere else. Timings and angles are Material's
// (CircularIndeterminateAnimatorDelegate). 1520° of steady turn plus 4 × 250° of strokes is exactly seven turns: a
// cycle ends where it began, so the frames repeat every [SNAKE_PERIOD_MS] and the GPU's cache of blurred segments
// stays bounded. Angles are fractions of one contour's length, counted from its leftmost point.

const val SNAKE_PERIOD_MS = 5400L
private const val SNAKE_STROKES = 4
private const val SNAKE_STROKE_MS = 667L
private val SNAKE_EXPAND_AT = longArrayOf(0, 1350, 2700, 4050)
private val SNAKE_COLLAPSE_AT = longArrayOf(667, 2017, 3367, 4717)
private const val SNAKE_TURN = 1520f / 360f // steady turn over a cycle
const val SNAKE_STROKE = 250f / 360f // how far the head runs ahead in a stroke, and the tail after it
const val SNAKE_MIN = 20f / 360f // the shortest the arc gets

/** The lit part of a contour, from [tail] to [head], as fractions of its length; either may lie outside 0..1. */
data class SnakeSpan(val tail: Float, val head: Float)

fun snakeSpan(tMs: Long): SnakeSpan {
    val t = tMs % SNAKE_PERIOD_MS
    val turn = t.toFloat() / SNAKE_PERIOD_MS * SNAKE_TURN
    var head = turn
    var tail = turn - SNAKE_MIN
    for (i in 0 until SNAKE_STROKES) {
        head += SNAKE_STROKE * standard(strokeProgress(t, SNAKE_EXPAND_AT[i]))
        tail += SNAKE_STROKE * standard(strokeProgress(t, SNAKE_COLLAPSE_AT[i]))
    }
    return SnakeSpan(tail, head)
}

private fun strokeProgress(t: Long, start: Long) = ((t - start).toFloat() / SNAKE_STROKE_MS).coerceIn(0f, 1f)

// Material's standard curve (fast out, slow in)
private fun standard(x: Float) = cubicBezier(0.4f, 0f, 0.2f, 1f, x)

/** Index of the leftmost sample; on a flat left side (within half a pixel) the topmost of those. */
fun snakeStart(xs: FloatArray, ys: FloatArray): Int {
    val minX = xs.min()
    return xs.indices.filter { xs[it] - minX < 0.5f }.minBy { ys[it] }
}

/** Winding as seen on screen (y grows downwards), from the shoelace sum. */
fun isClockwise(xs: FloatArray, ys: FloatArray): Boolean {
    var sum = 0f
    for (i in xs.indices) {
        val j = (i + 1) % xs.size
        sum += xs[i] * ys[j] - xs[j] * ys[i]
    }
    return sum > 0
}

/**
 * Distances (from, to) along a contour of [length] to light for [span], starting at [start] and running clockwise
 * on screen. Not wrapped: either end may fall outside 0..length.
 */
fun snakeRange(start: Float, length: Float, span: SnakeSpan, clockwise: Boolean): Pair<Float, Float> =
    if (clockwise) start + span.tail * length to start + span.head * length
    else start - span.head * length to start - span.tail * length
