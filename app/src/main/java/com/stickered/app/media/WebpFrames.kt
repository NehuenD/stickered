package com.stickered.app.media

/**
 * Converts the first frame of an animated WebP into a standalone still WebP.
 * Used for tray icons and previews, since some Android decoders return null for animated WebP.
 */
fun webpFirstFrameStill(bytes: ByteArray): ByteArray? {
    if (!RiffWebp.isWebp(bytes)) return null
    val chunks = RiffWebp.chunks(bytes)
    val anmf = chunks.firstOrNull { it.fourCC == "ANMF" } ?: return bytes
    if (anmf.payloadSize < 16) return null

    val frameX = RiffWebp.u24le(bytes, anmf.payloadOffset)
    val frameY = RiffWebp.u24le(bytes, anmf.payloadOffset + 3)
    val frameW = RiffWebp.u24le(bytes, anmf.payloadOffset + 6) + 1
    val frameH = RiffWebp.u24le(bytes, anmf.payloadOffset + 9) + 1
    if (frameW <= 0 || frameH <= 0) return null

    val frameDataStart = anmf.payloadOffset + 16
    val frameDataEnd = anmf.payloadOffset + anmf.payloadSize
    val frameChunks = ArrayList<RiffWebp.FrameChunk>(3)
    var offset = frameDataStart
    while (offset + 8 <= frameDataEnd) {
        val fourCC = RiffWebp.ascii(bytes, offset, 4)
        val size = RiffWebp.u32le(bytes, offset + 4).toInt()
        if (size < 0 || offset + 8 + size > frameDataEnd) break
        frameChunks += RiffWebp.FrameChunk(fourCC, offset + 8, size)
        offset += 8 + size + (size and 1)
    }
    val alpha = frameChunks.firstOrNull { it.fourCC == "ALPH" }
    val bitstream = frameChunks.firstOrNull { it.fourCC == "VP8 " || it.fourCC == "VP8L" } ?: return null

    val out = java.io.ByteArrayOutputStream()
    out.write("RIFF".toByteArray(Charsets.US_ASCII))
    out.write(byteArrayOf(0, 0, 0, 0))
    out.write("WEBP".toByteArray(Charsets.US_ASCII))

    val vp8x = ByteArray(10)
    val bitstreamHasAlpha = bitstream.fourCC == "VP8L" && bitstream.size >= 5 &&
        (bytes[bitstream.payloadOffset + 4].toInt() and 0x10) != 0
    vp8x[0] = if (alpha != null || bitstreamHasAlpha) 0x10 else 0
    RiffWebp.writeU24le(vp8x, 4, frameW - 1)
    RiffWebp.writeU24le(vp8x, 7, frameH - 1)
    writeChunk(out, "VP8X", vp8x)
    if (alpha != null) writeChunk(out, "ALPH", bytes.copyOfRange(alpha.payloadOffset, alpha.payloadOffset + alpha.size))
    writeChunk(out, bitstream.fourCC, bytes.copyOfRange(bitstream.payloadOffset, bitstream.payloadOffset + bitstream.size))

    val payload = out.toByteArray()
    RiffWebp.writeU32le(payload, 4, (payload.size - 8).toLong())
    return payload
}

fun animatedWebpHasAlpha(bytes: ByteArray): Boolean {
    if (!RiffWebp.isWebp(bytes)) return false
    for (chunk in RiffWebp.chunks(bytes)) {
        when (chunk.fourCC) {
            "ALPH" -> return true
            "VP8X" -> if (chunk.payloadSize >= 1 && (bytes[chunk.payloadOffset].toInt() and 0x10) != 0) return true
        }
    }
    return false
}

private fun writeChunk(out: java.io.ByteArrayOutputStream, fourCC: String, payload: ByteArray) {
    val header = ByteArray(8)
    RiffWebp.fourCC(fourCC, header, 0)
    RiffWebp.writeU32le(header, 4, payload.size.toLong())
    out.write(header)
    out.write(payload)
    if (payload.size and 1 == 1) out.write(0)
}
