package com.jinwoo.jarvispro.voice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.jinwoo.jarvispro.core.ImageDecision
import java.io.ByteArrayOutputStream

/**
 * "초고화질 무압축 원본"이 꺼져 있을 때만 쓰는 절전용 압축기.
 * 원본이 켜져 있으면 이 클래스를 거치지 않고 JPEG 바이트를 그대로 보낸다(디코드 없음 → OOM 방지).
 */
object ImageCompressor {
    fun compress(jpeg: ByteArray, plan: ImageDecision.Compress): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = plan.sampleSize.coerceAtLeast(1)
            }
            val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options) ?: return null
            val scaled = if (decoded.width != plan.targetWidth || decoded.height != plan.targetHeight) {
                Bitmap.createScaledBitmap(decoded, plan.targetWidth, plan.targetHeight, true)
            } else {
                decoded
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, plan.jpegQuality, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray()
        } catch (e: OutOfMemoryError) {
            null
        } catch (e: Exception) {
            null
        }
    }
}
