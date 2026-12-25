package com.jinwoo.rokidhint.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns

/** 시스템 클립보드에 복사. */
fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Android 공유 시트로 텍스트 공유. */
fun shareText(context: Context, text: String, subject: String = "로키드 힌트") {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, "공유")
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

/** 문서 선택기(ACTION_OPEN_DOCUMENT) URI 의 표시 이름. */
fun documentDisplayName(context: Context, uri: Uri): String? {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}

/** URI 에서 최대 [maxBytes] 만큼 읽는다. (큰 파일로 메모리가 터지지 않게) */
fun readUriBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        out.toByteArray()
    }
}.getOrNull()

/** URI 에서 UTF-8 텍스트를 읽는다. BOM 은 지운다. */
fun readUriText(context: Context, uri: Uri, maxBytes: Int): String? {
    val bytes = readUriBytes(context, uri, maxBytes) ?: return null
    val text = String(bytes, Charsets.UTF_8)
    return text.removePrefix("\uFEFF")
}
