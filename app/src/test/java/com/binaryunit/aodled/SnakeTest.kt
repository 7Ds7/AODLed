package com.binaryunit.aodled

import com.binaryunit.aodled.render.SNAKE_MIN
import com.binaryunit.aodled.render.SNAKE_PERIOD_MS
import com.binaryunit.aodled.render.SNAKE_STROKE
import com.binaryunit.aodled.render.SnakeSpan
import com.binaryunit.aodled.render.isClockwise
import com.binaryunit.aodled.render.snakeRange
import com.binaryunit.aodled.render.snakeSpan
import com.binaryunit.aodled.render.snakeStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.floor

class SnakeTest {
    private fun frac(x: Float) = x - floor(x)

    @Test fun `starts as the shortest arc at the outline's start`() {
        assertEquals(SnakeSpan(-SNAKE_MIN, 0f), snakeSpan(0))
    }

    @Test fun `arc stays between its shortest and longest`() {
        for (t in 0 until SNAKE_PERIOD_MS step 5) {
            val s = snakeSpan(t)
            val arc = s.head - s.tail
            assertTrue("t=$t $s", arc >= SNAKE_MIN - 1e-4f && arc <= SNAKE_MIN + SNAKE_STROKE + 1e-4f)
        }
    }

    @Test fun `only ever moves clockwise, without jumps`() {
        var last = snakeSpan(0)
        for (t in 5L until SNAKE_PERIOD_MS step 5) {
            val s = snakeSpan(t)
            assertTrue("t=$t head went back", s.head >= last.head - 1e-5f)
            assertTrue("t=$t tail went back", s.tail >= last.tail - 1e-5f)
            assertTrue("t=$t head jumped", s.head - last.head < 0.05f)
            assertTrue("t=$t tail jumped", s.tail - last.tail < 0.05f)
            last = s
        }
    }

    @Test fun `a cycle is exactly seven turns`() {
        val end = snakeSpan(SNAKE_PERIOD_MS - 1)
        assertEquals(7f, end.head, 0.01f)
        assertEquals(7f - SNAKE_MIN, end.tail, 0.01f)
    }

    @Test fun `each stroke starts somewhere else`() {
        // where the head sets off at the start of each of the four strokes
        val starts = listOf(0L, 1350L, 2700L, 4050L).map { frac(snakeSpan(it).head) }
        for (i in starts.indices) for (j in i + 1 until starts.size) {
            val d = abs(starts[i] - starts[j]).let { minOf(it, 1 - it) }
            assertTrue("strokes $i and $j start at the same place: $starts", d > 0.05f)
        }
    }

    @Test fun `leftmost sample is the start`() =
        assertEquals(2, snakeStart(floatArrayOf(10f, 5f, 1f, 5f), floatArrayOf(0f, 5f, 10f, 15f)))

    @Test fun `flat left side starts at its top`() =
        assertEquals(3, snakeStart(floatArrayOf(10f, 0f, 0.3f, 0f, 10f), floatArrayOf(0f, 50f, 30f, 20f, 40f)))

    @Test fun `clockwise square is detected`() {
        // right, down, left, up on a y-down screen = clockwise
        assertTrue(isClockwise(floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(0f, 0f, 1f, 1f)))
        assertFalse(isClockwise(floatArrayOf(0f, 0f, 1f, 1f), floatArrayOf(0f, 1f, 1f, 0f)))
    }

    @Test fun `clockwise range runs forward`() =
        assertEquals(25f to 75f, snakeRange(0f, 100f, SnakeSpan(0.25f, 0.75f), clockwise = true))

    @Test fun `counter-clockwise range runs backwards`() =
        assertEquals(-75f to -25f, snakeRange(0f, 100f, SnakeSpan(0.25f, 0.75f), clockwise = false))

    @Test fun `range may cross zero unwrapped`() =
        assertEquals(90f to 140f, snakeRange(90f, 100f, SnakeSpan(0f, 0.5f), clockwise = true))
}
