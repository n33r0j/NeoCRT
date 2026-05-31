package com.example.neocrt

import org.junit.Assert.assertEquals
import org.junit.Test

class AsciiMapperTest {

    @Test
    fun mapBrightnessToAsciiExtremes() {
        assertEquals('Ñ', mapBrightnessToAscii(0))
        assertEquals(' ', mapBrightnessToAscii(255))
    }

    @Test
    fun buildAsciiFrameFromPixelsBuildsRows() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val pixels = intArrayOf(black, white, black, white)
        val ascii = buildAsciiFrameFromPixels(pixels, width = 2, height = 2)
        assertEquals("Ñ \nÑ ", ascii)
    }
}
