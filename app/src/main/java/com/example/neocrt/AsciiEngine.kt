package com.example.neocrt

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

data class AsciiFrame(
    val chars: CharArray,
    val colors: IntArray,
    val cols: Int,
    val rows: Int
)

data class AsciiSettings(
    val brightness: Double = 0.0,
    val contrast: Double = 1.5,
    val sharpLow: Int = 30,
    val sharpMid: Int = 80,
    val foregroundSet: String = "standard",
    val backgroundSet: String = "background",
    val colorMode: Boolean = false,
    val invert: Boolean = false,
    val phosphorColor: Int = Color.rgb(0x33, 0xFF, 0x66)
)

object AsciiEngine {

    val charSets: Map<String, String> = mapOf(
        "standard" to "Ñ@#W$9876543210?!abc;:+=-,._ ",
        "simple" to "@%#*+=-:. ",
        "blocks" to "█▓▒░ ",
        "matrix" to "01",
        "edges" to "|/\\_- ",
        "background" to "   ..-"
    )

    private val lookupCache = mutableMapOf<String, IntArray>()

    fun renderFrame(
        bitmap: Bitmap,
        cols: Int,
        rows: Int,
        settings: AsciiSettings = AsciiSettings()
    ): AsciiFrame {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            safeCols,
            safeRows,
            true
        )

        val foregroundDensity = charSets[settings.foregroundSet]
            ?: charSets.getValue("standard")
        val backgroundDensity = charSets[settings.backgroundSet]
            ?: charSets.getValue("background")

        val foregroundLookup = lookupFor(foregroundDensity)
        val backgroundLookup = lookupFor(backgroundDensity)

        val lum = IntArray(safeCols * safeRows)
        var index = 0

        for (y in 0 until safeRows) {
            for (x in 0 until safeCols) {
                val pixel = scaled.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)

                val luminance = 0.299 * r + 0.587 * g + 0.114 * b
                val adjusted =
                    ((luminance - 128.0) * settings.contrast + 128.0 + settings.brightness)
                        .coerceIn(0.0, 255.0)

                lum[index] = adjusted.toInt()
                index += 1
            }
        }

        val chars = CharArray(safeCols * safeRows)
        val colors = IntArray(safeCols * safeRows)
        index = 0

        val monochromeGlyphColor = if (settings.invert) {
            Color.BLACK
        } else {
            settings.phosphorColor
        }

        index = 0
        for (y in 0 until safeRows) {
            for (x in 0 until safeCols) {
                val sharp = sharpness(lum, x, y, safeCols, safeRows)
                val base = lum[index].toDouble()

                val adjusted = when {
                    sharp < settings.sharpLow -> base * 0.15
                    sharp < settings.sharpMid -> base * 0.5
                    else -> base
                }.coerceIn(0.0, 255.0)

                val density =
                    if (sharp > settings.sharpMid) foregroundDensity else backgroundDensity
                val lookup =
                    if (sharp > settings.sharpMid) foregroundLookup else backgroundLookup

                val charIndex = lookup[adjusted.toInt()]
                chars[index] = density[charIndex]

                if (settings.colorMode) {
                    val pixel = scaled.getPixel(x, y)
                    colors[index] = Color.rgb(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                } else {
                    colors[index] = monochromeGlyphColor
                }
                index += 1
            }
        }

        return AsciiFrame(chars, colors, safeCols, safeRows)
    }

    private fun lookupFor(density: String): IntArray {
        return lookupCache.getOrPut(density) {
            IntArray(256) { value ->
                (value * (density.length - 1)) / 255
            }
        }
    }

    private fun sharpness(
        lum: IntArray,
        x: Int,
        y: Int,
        cols: Int,
        rows: Int
    ): Int {
        if (x <= 0 || y <= 0 || x >= cols - 1 || y >= rows - 1) {
            return 0
        }

        val idx = y * cols + x
        val left = lum[idx - 1]
        val right = lum[idx + 1]
        val top = lum[idx - cols]
        val bottom = lum[idx + cols]

        return abs(left - right) + abs(top - bottom)
    }

}