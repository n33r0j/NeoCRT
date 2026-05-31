package com.example.neocrt

private const val DENSITY =
    "Ñ@#W$9876543210?!abc;:+=-,._ "

fun mapBrightnessToAscii(
    brightness: Int,
    density: String = DENSITY
): Char {
    val clamped = brightness.coerceIn(0, 255)
    val index = (clamped * (density.length - 1)) / 255
    return density[index]
}

fun buildAsciiFrameFromPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    density: String = DENSITY
): String {
    if (width <= 0 || height <= 0) {
        return ""
    }

    val expected = width * height
    if (pixels.size < expected) {
        return ""
    }

    val builder = StringBuilder(expected + height)
    var index = 0

    for (row in 0 until height) {
        for (col in 0 until width) {
            val pixel = pixels[index]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val brightness =
                (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            builder.append(mapBrightnessToAscii(brightness, density))
            index += 1
        }
        if (row != height - 1) {
            builder.append('\n')
        }
    }

    return builder.toString()
}
