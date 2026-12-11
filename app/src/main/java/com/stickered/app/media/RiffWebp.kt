package com.stickered.app.media

/** Minimal RIFF/WEBP reader used for validation and for the animated encoder. */
data class WebpChunk(val fourCC: String, val payloadOffset: Int, val payloadSize: Int)

object RiffWebp {

    fun isWebp(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            ascii(bytes, 0, 4) == "RIFF" &&
            ascii(bytes, 8, 4) == "WEBP"

    fun ascii(bytes: ByteArray, offset: Int, length: Int): String {
        if (offset < 0 || offset + length > bytes.size) return ""
        return String(bytes, offset, length, Charsets.US_ASCII)
    }

    data class FrameChunk(val fourCC: String, val payloadOffset: Int, val size: Int)

    fun u24le(bytes: ByteArray, offset: Int): Int {
        if (offset + 3 > bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16)
    }

    fun u32le(bytes: ByteArray, offset: Int): Long {
        if (offset + 4 > bytes.size) return 0
        return (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }

    fun chunks(bytes: ByteArray): List<WebpChunk> {
        if (!isWebp(bytes)) return emptyList()
        val result = ArrayList<WebpChunk>(6)
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val fourCC = ascii(bytes, offset, 4)
            val size = u32le(bytes, offset + 4)
            val payload = offset + 8
            if (size < 0 || payload + size > bytes.size) break
            result += WebpChunk(fourCC, payload, size.toInt())
            offset = payload + size.toInt() + (size.toInt() and 1)
            if (size.toInt() == 0) break
        }
        return result
    }

    /** Returns a chunk's bytes including the 8-byte header and RIFF padding. */
    fun frameChunkBytes(bytes: ByteArray, chunk: WebpChunk): ByteArray {
        val end = (chunk.payloadOffset + chunk.payloadSize).coerceAtMost(bytes.size)
        val paddedSize = chunk.payloadSize + (chunk.payloadSize and 1)
        val out = ByteArray(8 + paddedSize)
        fourCC(chunk.fourCC, out, 0)
        writeU32le(out, 4, chunk.payloadSize.toLong())
        System.arraycopy(bytes, chunk.payloadOffset, out, 8, end - chunk.payloadOffset)
        return out
    }

    fun fourCC(value: String, target: ByteArray, offset: Int) {
        val ascii = value.padEnd(4, ' ').take(4).toByteArray(Charsets.US_ASCII)
        System.arraycopy(ascii, 0, target, offset, 4)
    }

    fun writeU24le(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value shr 8) and 0xFF).toByte()
        target[offset + 2] = ((value shr 16) and 0xFF).toByte()
    }

    fun writeU32le(target: ByteArray, offset: Int, value: Long) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value shr 8) and 0xFF).toByte()
        target[offset + 2] = ((value shr 16) and 0xFF).toByte()
        target[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }
}
