package eu.clearbudget.app.core

/** A till slip stays readable at this size, and a photo takes some 300 KB. */
private const val LONG_EDGE = 1600

data class PixelSize(val width: Int, val height: Int) {
    val longEdge: Int get() = maxOf(width, height)
}

/** The size a photo is stored in: same proportions, never enlarged, no side below 1. */
fun receiptSize(source: PixelSize): PixelSize {
    if (source.longEdge <= LONG_EDGE) return source
    fun scaled(side: Int) = (side.toLong() * LONG_EDGE / source.longEdge).toInt().coerceAtLeast(1)
    return PixelSize(scaled(source.width), scaled(source.height))
}

/** Largest power of two by which [source] can be read smaller without falling below the stored size. */
fun sampleSize(source: PixelSize): Int {
    var sample = 1
    while (source.longEdge / (sample * 2) >= LONG_EDGE) sample *= 2
    return sample
}

private val receiptName = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.jpg")

/** Names are "<random UUID>.jpg"; anything else, above all a path, is refused. */
fun isReceiptName(name: String): Boolean = receiptName.matches(name)
