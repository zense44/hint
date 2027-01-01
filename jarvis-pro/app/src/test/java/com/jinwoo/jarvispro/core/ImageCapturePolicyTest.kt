package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCapturePolicyTest {

    private fun jpeg(size: Int): ByteArray = ByteArray(size).also {
        it[0] = 0xFF.toByte()
        it[1] = 0xD8.toByte()
        it[2] = 0xFF.toByte()
    }

    @Test
    fun losslessSendsOriginalBytesUntouched() {
        val bytes = jpeg(3 * 1024 * 1024)
        val decision = ImageCapturePolicy.decide(lossless = true, byteCount = bytes.size, width = 4032, height = 3024, jpeg = ImageCapturePolicy.isJpeg(bytes))
        assertTrue(decision is ImageDecision.SendOriginal)
        decision as ImageDecision.SendOriginal
        assertEquals(bytes.size, decision.byteCount)
        assertEquals(((bytes.size + 2) / 3) * 4, decision.estimatedBase64Chars)
    }

    @Test
    fun losslessExactlyTwentyMegabytesIsAllowed() {
        val decision = ImageCapturePolicy.decide(true, 20 * 1024 * 1024, 8000, 6000)
        assertTrue(decision is ImageDecision.SendOriginal)
    }

    @Test
    fun losslessOverTwentyMegabytesIsRejected() {
        val decision = ImageCapturePolicy.decide(true, 20 * 1024 * 1024 + 1, 12000, 9000)
        assertTrue(decision is ImageDecision.Rejected)
        val reason = (decision as ImageDecision.Rejected).reason
        assertTrue(reason.contains("20MB"))
        assertTrue(reason.contains("초고화질 무압축 원본"))
    }

    @Test
    fun compressedPlanFor4000x3000SamplesByTwo() {
        val decision = ImageCapturePolicy.decide(false, 4_000_000, 4000, 3000)
        decision as ImageDecision.Compress
        assertEquals(2, decision.sampleSize)
        assertEquals(2000, decision.targetWidth)
        assertEquals(1500, decision.targetHeight)
        assertEquals(88, decision.jpegQuality)
    }

    @Test
    fun compressedPlanKeepsSmallPhotosUnchangedInSize() {
        val decision = ImageCapturePolicy.decide(false, 300_000, 1920, 1080)
        decision as ImageDecision.Compress
        assertEquals(1, decision.sampleSize)
        assertEquals(1920, decision.targetWidth)
        assertEquals(1080, decision.targetHeight)
    }

    @Test
    fun compressedPlanFor8000x6000SamplesByFour() {
        val decision = ImageCapturePolicy.decide(false, 9_000_000, 8000, 6000)
        decision as ImageDecision.Compress
        assertEquals(4, decision.sampleSize)
        assertEquals(2000, decision.targetWidth)
        assertEquals(1500, decision.targetHeight)
    }

    @Test
    fun compressedPlanFor4096x3072SamplesByTwo() {
        val decision = ImageCapturePolicy.decide(false, 5_000_000, 4096, 3072)
        decision as ImageDecision.Compress
        assertEquals(2, decision.sampleSize)
        assertEquals(2048, decision.targetWidth)
        assertEquals(1536, decision.targetHeight)
    }

    @Test
    fun compressedPlanAt2048BoundaryDoesNotSample() {
        val decision = ImageCapturePolicy.decide(false, 2_000_000, 2048, 2048)
        decision as ImageDecision.Compress
        assertEquals(1, decision.sampleSize)
        assertEquals(2048, decision.targetWidth)
    }

    @Test
    fun portraitOrientationUsesLongestSide() {
        val decision = ImageCapturePolicy.decide(false, 4_000_000, 3000, 4000)
        decision as ImageDecision.Compress
        assertEquals(2, decision.sampleSize)
        assertEquals(1500, decision.targetWidth)
        assertEquals(2000, decision.targetHeight)
    }

    @Test
    fun nonJpegOrEmptyIsRejected() {
        assertTrue(ImageCapturePolicy.decide(true, 0, 100, 100) is ImageDecision.Rejected)
        assertTrue(ImageCapturePolicy.decide(true, 1000, 100, 100, jpeg = false) is ImageDecision.Rejected)
        assertTrue(ImageCapturePolicy.decide(false, 1000, 0, 0) is ImageDecision.Rejected)
    }

    @Test
    fun isJpegChecksMagicBytes() {
        assertTrue(ImageCapturePolicy.isJpeg(jpeg(16)))
        assertFalse(ImageCapturePolicy.isJpeg(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertFalse(ImageCapturePolicy.isJpeg(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertFalse(ImageCapturePolicy.isJpeg(null))
    }

    @Test
    fun describeMatchesActualBehaviour() {
        val on = ImageCapturePolicy.describe(true)
        val off = ImageCapturePolicy.describe(false)
        assertTrue(on.contains("재인코딩 없이"))
        assertTrue(on.contains("20MB"))
        assertTrue(off.contains("2048px"))
        assertTrue(off.contains("88"))
        assertFalse(off.contains("원본"))
    }
}
