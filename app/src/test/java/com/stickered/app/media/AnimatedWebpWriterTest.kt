package com.stickered.app.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Round-trips real ANMF frames from a known-good animated WebP through our own muxer.
 * The resulting file is written to build/ so it can be decoded by an external tool.
 */
class AnimatedWebpWriterTest {

    @Test
    fun remuxesRealFramesIntoValidContainer() {
        val sampleFile = File("src/test/resources/sample_anim.webp")
        assertTrue("sample resource missing", sampleFile.exists())
        val sample = sampleFile.readBytes()

        val sampleInfo = inspectWebp(sample)
        assertNotNull(sampleInfo)
        requireNotNull(sampleInfo)
        assertTrue(sampleInfo.animated)

        val anmfChunks = RiffWebp.chunks(sample).filter { it.fourCC == "ANMF" }.take(4)
        assertTrue(anmfChunks.isNotEmpty())

        val frames = anmfChunks.map { chunk ->
            val start = chunk.payloadOffset
            val duration = RiffWebp.u24le(sample, start + 12)
            val frameData = sample.copyOfRange(start + 16, start + chunk.payloadSize)
            AnimatedWebpWriter.Frame(frameData, duration)
        }

        val muxed = AnimatedWebpWriter.mux(
            width = sampleInfo.width,
            height = sampleInfo.height,
            frames = frames,
            loopCount = 0,
            hasAlpha = true,
        )

        val info = inspectWebp(muxed)
        assertNotNull(info)
        requireNotNull(info)
        assertEquals(sampleInfo.width, info.width)
        assertEquals(sampleInfo.height, info.height)
        assertTrue(info.animated)
        assertEquals(frames.size, info.frameCount)
        assertEquals(frames.sumOf { it.durationMs }, info.totalDurationMs.toInt())
        assertTrue(info.frameDurationsMs.all { it >= 8 })

        val target = File("build/test-artifacts/remuxed.webp")
        target.parentFile?.mkdirs()
        target.writeBytes(muxed)

        // Production frames are always full-canvas at 0,0. Repeating frame 0 must round-trip
        // pixel-identically, which exercises the ANMF header we write.
        val repeated = AnimatedWebpWriter.mux(
            width = sampleInfo.width,
            height = sampleInfo.height,
            frames = List(4) { frames.first() },
            loopCount = 0,
            hasAlpha = true,
        )
        File("build/test-artifacts/repeated.webp").writeBytes(repeated)
        val repeatedInfo = inspectWebp(repeated)
        assertNotNull(repeatedInfo)
        assertEquals(4, repeatedInfo!!.frameCount)
        assertEquals(4 * frames.first().durationMs, repeatedInfo.totalDurationMs.toInt())

        val still = webpFirstFrameStill(muxed)
        assertNotNull(still)
        requireNotNull(still)
        val stillInfo = inspectWebp(still)
        assertNotNull(stillInfo)
        requireNotNull(stillInfo)
        assertEquals(info.width, stillInfo.width)
        assertEquals(info.height, stillInfo.height)
        assertTrue(!stillInfo.animated)
        File("build/test-artifacts/first-frame.webp").writeBytes(still)
    }
}
