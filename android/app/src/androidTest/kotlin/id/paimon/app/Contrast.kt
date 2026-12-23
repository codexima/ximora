package id.paimon.app

import kotlin.math.pow

/** Contrast measured from drawn pixels, by the WCAG formula. Colors are ARGB. */
fun luminance(color: Int): Double {
    fun channel(shift: Int) = ((color shr shift and 0xff) / 255.0).let { if (it <= .04045) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }
    return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
}
fun contrast(a: Int, b: Int): Double { val (dim, bright) = listOf(luminance(a), luminance(b)).sorted(); return (bright + .05) / (dim + .05) }

/** Every color with how many pixels have it. */
private fun colorCounts(pixels: IntArray): List<Pair<Int, Int>> {
    val sorted = pixels.sortedArray(); val counts = mutableListOf<Pair<Int, Int>>(); var start = 0
    for (i in 1..sorted.size) if (i == sorted.size || sorted[i] != sorted[start]) { counts += sorted[start] to i - start; start = i }
    return counts
}

/** The most common color. */
fun backgroundOf(pixels: IntArray): Int = colorCounts(pixels).maxBy { it.second }.first

/**
 * How strongly the strokes stand out from the background. Letters have soft edges, so this takes the contrast that the
 * strongest `share` of the other pixels reach, not the average, and not one stray pixel either.
 */
fun drawnContrast(pixels: IntArray, share: Double = .05): Double {
    val background = backgroundOf(pixels); val others = colorCounts(pixels).filter { it.first != background }.map { contrast(it.first, background) to it.second }.sortedByDescending { it.first }
    var left = others.sumOf { it.second } * share
    return others.firstOrNull { left -= it.second; left < 0 }?.first ?: 1.0
}
