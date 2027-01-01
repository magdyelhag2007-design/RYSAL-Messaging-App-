package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

data class PickedFileInfo(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long
)

object MediaHelper {
    const val MAX_INLINE_IMAGE_BYTES = 260_000
    const val MAX_AVATAR_RAW_BYTES = 75_000 // Base64 ~100k chars, safely under 120k Firestore rule cap
    const val MAX_AVATAR_BASE64_CHARS = 120_000
    const val MAX_ATTACHMENT_SIZE_BYTES = 25L * 1024L * 1024L

    fun compressAvatarToBase64(context: Context, uri: Uri): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > 360 || (bounds.outHeight / sampleSize) > 360) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            // Center-crop to square so circular avatars never stretch or look off-center
            val side = minOf(decoded.width, decoded.height)
            val xOff = (decoded.width - side) / 2
            val yOff = (decoded.height - side) / 2
            val squared = Bitmap.createBitmap(decoded, xOff, yOff, side, side)
            if (squared !== decoded) decoded.recycle()

            val scaled = if (side > 320) Bitmap.createScaledBitmap(squared, 320, 320, true).also {
                if (it !== squared) squared.recycle()
            } else squared

            var quality = 82
            var bytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                bytes = out.toByteArray()
                quality -= 8
            } while (bytes.size > MAX_AVATAR_RAW_BYTES && quality >= 30)

            scaled.recycle()
            if (bytes.size > MAX_AVATAR_RAW_BYTES) null
            else Base64.encodeToString(bytes, Base64.NO_WRAP).takeIf { it.length <= MAX_AVATAR_BASE64_CHARS }
        } catch (_: Exception) {
            null
        }
    }

    fun compressBitmapToInlineJpeg(bitmap: Bitmap, maxBytes: Int = MAX_INLINE_IMAGE_BYTES): Pair<String, Int>? {
        var quality = 80
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 8
        } while (bytes.size > maxBytes && quality >= 28)

        return if (bytes.size > maxBytes) null
        else {
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (b64.length <= MediaValidation.MAX_INLINE_BASE64_CHARS) b64 to bytes.size else null
        }
    }

    fun compressImageToBase64(context: Context, uri: Uri, maxDim: Int = 720): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val rotated = MediaDeviceHelper.rotateBitmapIfNeeded(
                raw,
                MediaDeviceHelper.extractExifRotationDegrees(context, uri)
            )
            val compressed = compressBitmapToInlineJpeg(rotated, MAX_INLINE_IMAGE_BYTES)
            rotated.recycle()
            compressed?.first
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(b64: String?): Bitmap? {
        if (b64.isNullOrBlank() || b64.length > 600_000) return null
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun sanitizeDisplayFileName(raw: String?): String {
        val cleaned = raw.orEmpty()
            .replace('/', '_')
            .replace('\\', '_')
            .filterNot {
                it.code < 0x20 || it.code == 0x7F ||
                    it in setOf('\u202A', '\u202B', '\u202C', '\u202D', '\u202E', '\u2066', '\u2067', '\u2068', '\u2069', '\u200E', '\u200F')
            }
            .trim()
            .trim('.')
            .take(120)
        return cleaned.ifBlank { "attachment" }
    }

    fun readFileInfo(context: Context, uri: Uri): PickedFileInfo {
        var name = "attachment"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        return PickedFileInfo(name = sanitizeDisplayFileName(name), mimeType = mime, sizeBytes = size.coerceAtLeast(0L))
    }

    fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

/**
 * Generates a deterministic 25x25 visual matrix with authentic QR finder patterns
 * derived from SHA-256 of the invite link/username for instant RYSAL identity cards.
 * Note: For camera-scannable ISO QR encoding across third-party scanners, users
 * also get the exact copyable/shareable `rysal://user/{username}` link right below.
 */
object IdentityCodeMatrix {
    fun build(data: String, size: Int = 25): Array<BooleanArray> {
        val grid = Array(size) { BooleanArray(size) }
        fun drawFinder(row: Int, col: Int) {
            for (r in 0..6) {
                for (c in 0..6) {
                    val outer = r == 0 || r == 6 || c == 0 || c == 6
                    val inner = r in 2..4 && c in 2..4
                    grid[row + r][col + c] = outer || inner
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)
        val hash = MessageDigest.getInstance("SHA-256").digest(data.toByteArray())
        val hash2 = MessageDigest.getInstance("SHA-256").digest(hash)
        val combined = hash + hash2
        var bitIdx = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val inTopLeft = r <= 7 && c <= 7
                val inTopRight = r <= 7 && c >= size - 8
                val inBottomLeft = r >= size - 8 && c <= 7
                if (inTopLeft || inTopRight || inBottomLeft) continue
                val byteVal = combined[(bitIdx / 8) % combined.size].toInt() and 0xFF
                grid[r][c] = ((byteVal shr (bitIdx % 8)) and 1) == 1
                bitIdx++
            }
        }
        return grid
    }
}
