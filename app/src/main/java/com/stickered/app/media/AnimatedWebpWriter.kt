package com.stickered.app.media

import java.io.ByteArrayOutputStream

/**
 * A tiny, dependency-free animated WebP muxer.
 *
 * Each frame is produced by Android's own still-image WebP encoder. We then lift its
 * ALPH/VP8 (or VP8L) chunks into an ANMF frame and wrap everything in the RIFF animation
 * container. This avoids shipping libwebp/FFmpeg native binaries while producing the
 * exact format WhatsApp expects.
 */
object AnimatedWebpWriter {

    data class Frame(val payload: ByteArray, val durationMs: Int)

    private const val MIN_DURATION_MS = 8
    private const val MAX_DURATION_MS = 0xFFFFFF

    /** Extracts the padded ALPH + VP8/VP8L chunks from a still WebP, ready for an ANMF frame. */
    fun extractFramePayload(stillWebp: ByteArray): ByteArray? {
        if (!RiffWebp.isWebp(stillWebp)) return null
        val out = ByteArrayOutputStream(stillWebp.size)
        var hasBitstream = false
        for (chunk in RiffWebp.chunks(stillWebp)) {
            when (chunk.fourCC) {
                "ALPH" -> out.write(RiffWebp.frameChunkBytes(stillWebp, chunk))
                "VP8 ", "VP8L" -> {
                    out.write(RiffWebp.frameChunkBytes(stillWebp, chunk))
                    hasBitstream = true
                }
            }
        }
        return if (hasBitstream) out.toByteArray() else null
    }

    fun mux(width: Int, height: Int, frames: List<Frame>, loopCount: Int = 0, hasAlpha: Boolean = true): ByteArray {
        require(frames.isNotEmpty()) { "No frames to mux" }
        require(width in 1..0xFFFFFF && height in 1..0xFFFFFF) { "Bad canvas size" }

        val body = ByteArrayOutputStream(frames.sumOf { it.payload.size } + 64)

        // VP8X: animation flag + alpha flag, canvas width/height minus one.
        val alphaPresent = hasAlpha && frames.any { payloadHasAlpha(it.payload) }
        val vp8x = ByteArray(10)
        vp8x[0] = (((if (alphaPresent) 0x10 else 0) or 0x02)).toByte()
        RiffWebp.writeU24le(vp8x, 4, width - 1)
        RiffWebp.writeU24le(vp8x, 7, height - 1)
        writeChunk(body, "VP8X", vp8x)

        // ANIM: transparent background, infinite loop.
        val anim = ByteArray(6)
        anim[0] = 0; anim[1] = 0; anim[2] = 0; anim[3] = 0
        anim[4] = (loopCount and 0xFF).toByte()
        anim[5] = ((loopCount shr 8) and 0xFF).toByte()
        writeChunk(body, "ANIM", anim)

        for (frame in frames) {
            val duration = frame.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
            val header = ByteArray(16)
            // Frame X/Y are stored divided by two; we always draw full-canvas frames at 0,0.
            RiffWebp.writeU24le(header, 0, 0)
            RiffWebp.writeU24le(header, 3, 0)
            RiffWebp.writeU24le(header, 6, width - 1)
            RiffWebp.writeU24le(header, 9, height - 1)
            RiffWebp.writeU24le(header, 12, duration)
            // Bit 1 = blending method (1 = do not blend / overwrite).
            // Bit 0 = disposal method (0 = leave canvas).
            header[15] = 0x02

            val payload = ByteArrayOutputStream(header.size + frame.payload.size)
            payload.write(header)
            payload.write(frame.payload)
            writeChunk(body, "ANMF", payload.toByteArray())
        }

        val payload = body.toByteArray()
        val out = ByteArray(12 + payload.size)
        RiffWebp.fourCC("RIFF", out, 0)
        RiffWebp.writeU32le(out, 4, (payload.size + 4).toLong())
        RiffWebp.fourCC("WEBP", out, 8)
        System.arraycopy(payload, 0, out, 12, payload.size)
        return out
    }

    private fun writeChunk(out: ByteArrayOutputStream, fourCC: String, payload: ByteArray) {
        val header = ByteArray(8)
        RiffWebp.fourCC(fourCC, header, 0)
        RiffWebp.writeU32le(header, 4, payload.size.toLong())
        out.write(header)
        out.write(payload)
        if (payload.size and 1 == 1) out.write(0)
    }

    private fun payloadHasAlpha(payload: ByteArray): Boolean {
        var offset = 0
        while (offset + 8 <= payload.size) {
            val fourCC = RiffWebp.ascii(payload, offset, 4)
            val size = RiffWebp.u32le(payload, offset + 4).toInt()
            if (size < 0 || offset + 8 + size > payload.size) return false
            if (fourCC == "ALPH") return true
            if (fourCC == "VP8L" && size >= 5) {
                return (payload[offset + 12].toInt() and 0x10) != 0
            }
            offset += 8 + size + (size and 1)
            if (size == 0) break
        }
        return false
    }
}
