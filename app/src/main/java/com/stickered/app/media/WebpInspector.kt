package com.stickered.app.media

data class WebpInfo(
    val width: Int,
    val height: Int,
    val animated: Boolean,
    val frameCount: Int,
    val totalDurationMs: Long,
    val minFrameDurationMs: Int,
    val hasAlpha: Boolean,
    val frameDurationsMs: IntArray,
)

/** Reads dimensions, animation state, frame durations and alpha presence from a WebP file. */
fun inspectWebp(bytes: ByteArray): WebpInfo? {
    if (!RiffWebp.isWebp(bytes)) return null

    var canvasWidth = 0
    var canvasHeight = 0
    var hasAlphaFlag = false
    var animationFlag = false
    var sawAnim = false
    val durations = ArrayList<Int>(16)

    for (chunk in RiffWebp.chunks(bytes)) {
        val p = chunk.payloadOffset
        when (chunk.fourCC) {
            "VP8X" -> {
                if (chunk.payloadSize < 10) return null
                val flags = bytes[p].toInt() and 0xFF
                hasAlphaFlag = flags and 0x10 != 0
                animationFlag = flags and 0x02 != 0
                canvasWidth = RiffWebp.u24le(bytes, p + 4) + 1
                canvasHeight = RiffWebp.u24le(bytes, p + 7) + 1
            }

            "ANIM" -> sawAnim = true

            "ANMF" -> {
                if (chunk.payloadSize < 16) return null
                durations += RiffWebp.u24le(bytes, p + 12)
            }

            "ALPH" -> hasAlphaFlag = true

            "VP8L" -> {
                if (chunk.payloadSize >= 5) {
                    hasAlphaFlag = hasAlphaFlag || ((bytes[p + 4].toInt() and 0x10) != 0)
                    if (canvasWidth == 0) {
                        val bits = (bytes[p + 1].toInt() and 0xFF) or
                            ((bytes[p + 2].toInt() and 0xFF) shl 8) or
                            ((bytes[p + 3].toInt() and 0xFF) shl 16) or
                            ((bytes[p + 4].toInt() and 0xFF) shl 24)
                        canvasWidth = (bits and 0x3FFF) + 1
                        canvasHeight = ((bits ushr 14) and 0x3FFF) + 1
                    }
                    if ((bytes[p + 4].toInt() and 0x10) != 0) hasAlphaFlag = true
                }
            }

            "VP8 " -> {
                if (chunk.payloadSize >= 10 && canvasWidth == 0) {
                    val w = (bytes[p + 6].toInt() and 0xFF) or ((bytes[p + 7].toInt() and 0xFF) shl 8)
                    val h = (bytes[p + 8].toInt() and 0xFF) or ((bytes[p + 9].toInt() and 0xFF) shl 8)
                    canvasWidth = w and 0x3FFF
                    canvasHeight = h and 0x3FFF
                }
            }
        }
    }

    if (canvasWidth <= 0 || canvasHeight <= 0) return null

    val animated = animationFlag || sawAnim || durations.isNotEmpty()
    val total = durations.sumOf { it.toLong() }
    val minDuration = if (durations.isEmpty()) 0 else durations.minOrNull() ?: 0

    return WebpInfo(
        width = canvasWidth,
        height = canvasHeight,
        animated = animated,
        frameCount = durations.size.coerceAtLeast(1),
        totalDurationMs = total,
        minFrameDurationMs = minDuration,
        hasAlpha = hasAlphaFlag,
        frameDurationsMs = durations.toIntArray(),
    )
}
