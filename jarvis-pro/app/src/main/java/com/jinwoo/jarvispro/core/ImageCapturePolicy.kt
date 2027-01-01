package com.jinwoo.jarvispro.core

/** 사진을 어떤 형태로 Gemini에 보낼지에 대한 결정. */
sealed interface ImageDecision {
    /** 재인코딩·리사이징 없이 원본 JPEG 바이트를 그대로 보낸다. */
    data class SendOriginal(val byteCount: Int, val estimatedBase64Chars: Int) : ImageDecision

    /** 절전용: 지정 크기 이하로 디코드·리사이즈 후 JPEG 품질 [jpegQuality]로 압축한다. */
    data class Compress(
        val sampleSize: Int,
        val targetWidth: Int,
        val targetHeight: Int,
        val jpegQuality: Int,
    ) : ImageDecision

    data class Rejected(val reason: String) : ImageDecision
}

/**
 * 사진 전송 정책 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * v5.2 버그: "초고화질 원본"을 켜도 3840px·q98로 **재인코딩**했고, Bitmap 전체 디코드로
 * 12MP 기준 수십~100MB 메모리 스파이크가 났다.
 * v6.0:
 *  - 무압축 ON → 원본 JPEG 바이트를 손대지 않고 그대로 전송(디코드 없음). 20MB 초과분은 거절.
 *  - 무압축 OFF → 2048px 이내로 샘플 디코드 + 품질 88 압축(빠른 응답).
 */
object ImageCapturePolicy {
    const val MAX_ORIGINAL_BYTES: Long = 20L * 1024 * 1024
    const val COMPRESS_MAX_DIMENSION: Int = 2048
    const val COMPRESS_JPEG_QUALITY: Int = 88

    /** JPEG 매직 바이트(FF D8 FF) 확인. */
    fun isJpeg(bytes: ByteArray?): Boolean =
        bytes != null && bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()

    fun decide(lossless: Boolean, byteCount: Int, width: Int, height: Int, jpeg: Boolean = true): ImageDecision {
        if (byteCount <= 0 || !jpeg) {
            return ImageDecision.Rejected("촬영한 사진이 비어 있거나 JPEG 형식이 아닙니다.")
        }
        if (lossless) {
            if (byteCount > MAX_ORIGINAL_BYTES) {
                val mb = byteCount / (1024.0 * 1024.0)
                return ImageDecision.Rejected(
                    "원본 사진이 %.1fMB로 20MB 한도를 넘어 전송할 수 없습니다. 설정에서 ‘초고화질 무압축 원본’을 끄면 압축해서 보냅니다.".format(mb),
                )
            }
            val b64 = ((byteCount + 2) / 3) * 4
            return ImageDecision.SendOriginal(byteCount, b64)
        }
        if (width <= 0 || height <= 0) {
            return ImageDecision.Rejected("사진 크기를 읽지 못해 압축할 수 없습니다.")
        }
        val longest = maxOf(width, height)
        var sample = 1
        while (longest / sample > COMPRESS_MAX_DIMENSION) {
            sample *= 2
        }
        return ImageDecision.Compress(
            sampleSize = sample,
            targetWidth = (width / sample).coerceAtLeast(1),
            targetHeight = (height / sample).coerceAtLeast(1),
            jpegQuality = COMPRESS_JPEG_QUALITY,
        )
    }

    /** 사람이 읽는 정책 요약(설정 화면 라벨용). */
    fun describe(lossless: Boolean): String =
        if (lossless) "켜짐 · 12MP 원본 JPEG를 재인코딩 없이 그대로 전송(최대 20MB)"
        else "꺼짐 · ${COMPRESS_MAX_DIMENSION}px 이내·품질 $COMPRESS_JPEG_QUALITY 압축으로 빠르게 전송"
}
