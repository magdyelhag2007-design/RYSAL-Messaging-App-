package com.example.data.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.PrivacyLevel
import com.example.data.model.UserProfile
import com.example.data.security.SecurityGuard
import java.io.File

/**
 * Result of validating a user-picked attachment before sending.
 */
data class MediaValidationResult(
    val allowed: Boolean,
    val isDangerous: Boolean = false,
    val isInlineSupported: Boolean = false,
    val errorAr: String? = null,
    val errorEn: String? = null
) {
    fun localizedError(isArabic: Boolean): String? = if (isArabic) errorAr else errorEn
}

data class VideoMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbnail: Bitmap?
)

data class PreparedImage(
    val base64: String,
    val width: Int,
    val height: Int,
    val compressedBytes: Int,
    val originalName: String
)

enum class FileOpenOutcome {
    OPENED,
    FILE_MISSING,
    NO_VIEWER_APP,
    DANGEROUS_BLOCKED,
    FAILED
}

/**
 * Strict, pure-Kotlin media/document validation and Story privacy helpers (Phase 3).
 *
 * Honesty note: Because this project currently has no provisioned Firebase Storage
 * bucket/rules on the Spark plan, only compact inline images/voice notes within
 * Firestore's safe document limit (<= 500,000 Base64 chars) are transmitted in-band.
 */
object MediaValidation {
    const val MAX_INLINE_BASE64_CHARS = 480_000
    const val MAX_VIDEO_INLINE_BYTES = 340_000L
    const val MAX_DOCUMENT_SIZE_BYTES = 25L * 1024L * 1024L
    const val MAX_VIDEO_DURATION_MS = 180_000L // 3 minutes
    const val MIN_VOICE_DURATION_MS = 600L
    const val MAX_VOICE_DURATION_SEC = 120L

    val safeDocumentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "csv", "rtf", "odt", "ods", "odp", "zip",
        "json", "xml", "md"
    )

    val safeImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
    val safeVideoExtensions = setOf("mp4", "mov", "mkv", "webm", "3gp")
    val safeAudioExtensions = setOf("m4a", "mp3", "aac", "ogg", "wav", "opus")

    val allAllowedExtensions = safeDocumentExtensions + safeImageExtensions + safeVideoExtensions + safeAudioExtensions

    val dangerousExtensions = setOf(
        "apk", "xapk", "apks", "exe", "msi", "bat", "cmd", "scr", "vbs", "vbe",
        "js", "jse", "wsf", "ps1", "sh", "jar", "dex", "so", "dll", "pif", "com",
        "hta", "lnk", "reg", "dmg", "pkg", "deb", "rpm"
    )

    fun extractExtension(fileName: String?): String {
        val clean = MediaHelper.sanitizeDisplayFileName(fileName)
        val dot = clean.lastIndexOf('.')
        if (dot < 0 || dot == clean.lastIndex) return ""
        return clean.substring(dot + 1).lowercase()
    }

    fun isSafeMime(mimeType: String?): Boolean {
        val m = mimeType?.lowercase()?.trim().orEmpty()
        if (m.isEmpty()) return false
        return m.startsWith("image/") ||
            m.startsWith("video/") ||
            m.startsWith("audio/") ||
            m == "application/pdf" ||
            m == "text/plain" ||
            m == "text/csv" ||
            m == "application/zip" ||
            m == "application/msword" ||
            m == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            m == "application/vnd.ms-excel" ||
            m == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
            m == "application/vnd.ms-powerpoint" ||
            m == "application/vnd.openxmlformats-officedocument.presentationml.presentation" ||
            m == "application/rtf" ||
            m == "application/json" ||
            m == "application/octet-stream"
    }

    fun validateAttachment(
        fileName: String?,
        mimeType: String?,
        sizeBytes: Long,
        maxSizeBytes: Long = MAX_DOCUMENT_SIZE_BYTES
    ): MediaValidationResult {
        val safeName = MediaHelper.sanitizeDisplayFileName(fileName)
        val risk = SecurityGuard.analyzeFileName(fileName)
        if (risk.isDangerous) {
            return MediaValidationResult(
                allowed = false,
                isDangerous = true,
                errorAr = risk.reason ?: "نوع الملف محظور لأسباب أمنية.",
                errorEn = "Blocked potentially dangerous file type."
            )
        }

        val ext = extractExtension(safeName)
        if (ext in dangerousExtensions) {
            return MediaValidationResult(
                allowed = false,
                isDangerous = true,
                errorAr = "امتداد الملف (.$ext) غير مسموح لأسباب أمنية.",
                errorEn = "File extension (.$ext) is blocked for security."
            )
        }

        if (sizeBytes < 0L) {
            return MediaValidationResult(
                allowed = false,
                errorAr = "حجم الملف غير صالح.",
                errorEn = "Invalid file size."
            )
        }

        if (sizeBytes > maxSizeBytes) {
            val maxMb = maxSizeBytes / (1024L * 1024L)
            return MediaValidationResult(
                allowed = false,
                errorAr = "حجم الملف يتجاوز الحد الأقصى المسموح ($maxMb MB).",
                errorEn = "File size exceeds the maximum allowed limit ($maxMb MB)."
            )
        }

        if (ext.isNotEmpty() && ext !in allAllowedExtensions && !isSafeMime(mimeType)) {
            return MediaValidationResult(
                allowed = false,
                errorAr = "صيغة الملف (.$ext) غير مدعومة.",
                errorEn = "File format (.$ext) is not supported."
            )
        }

        val inlineOk = (mimeType?.startsWith("image/") == true || ext in safeImageExtensions) &&
            sizeBytes <= MAX_INLINE_BASE64_CHARS

        return MediaValidationResult(
            allowed = true,
            isDangerous = false,
            isInlineSupported = inlineOk
        )
    }

    fun validateVideo(
        fileName: String?,
        mimeType: String?,
        sizeBytes: Long,
        durationMs: Long
    ): MediaValidationResult {
        val base = validateAttachment(fileName, mimeType, sizeBytes)
        if (!base.allowed) return base
        if (durationMs > MAX_VIDEO_DURATION_MS) {
            return MediaValidationResult(
                allowed = false,
                errorAr = "مدة الفيديو أطول من الحد المسموح (3 دقائق).",
                errorEn = "Video exceeds the maximum duration (3 minutes)."
            )
        }
        val ext = extractExtension(fileName)
        if (ext.isNotEmpty() && ext !in safeVideoExtensions && mimeType?.startsWith("video/") != true) {
            return MediaValidationResult(
                allowed = false,
                errorAr = "صيغة الفيديو غير مدعومة.",
                errorEn = "Unsupported video format."
            )
        }
        return MediaValidationResult(
            allowed = true,
            isInlineSupported = sizeBytes in 1..MAX_VIDEO_INLINE_BYTES
        )
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L)) / 1000L
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format("%d:%02d", m, s)
    }

    fun isVoiceRecordingValid(durationMs: Long, byteSize: Int): Boolean =
        durationMs >= MIN_VOICE_DURATION_MS && byteSize > 0
}

/**
 * Computes exact Story viewer allowlist enforcing user privacy settings AND hidden exceptions.
 */
object StoryPrivacyHelper {
    const val STORY_TTL_MS = 24L * 60L * 60L * 1000L

    fun buildAllowedUids(
        me: UserProfile,
        friendUids: List<String>,
        hiddenUids: List<String>,
        maxAllowed: Int = 50
    ): List<String> {
        val hiddenSet = hiddenUids.filter { it.isNotBlank() && it != me.uid }.toSet()
        val level = enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyStories }
            ?: PrivacyLevel.FRIENDS
        val baseAudience = when (level) {
            PrivacyLevel.NOBODY -> emptyList()
            PrivacyLevel.SPECIFIC -> me.privacyStoriesAllowUids.filter { it.isNotBlank() }
            PrivacyLevel.FRIENDS, PrivacyLevel.EVERYONE -> friendUids.filter { it.isNotBlank() }
        }
        val filtered = baseAudience.filter { it != me.uid && it !in hiddenSet }.distinct()
        return (listOf(me.uid) + filtered).take(maxAllowed.coerceIn(1, 50))
    }

    fun privacySummaryLabel(me: UserProfile, isArabic: Boolean): String {
        val level = enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyStories }
            ?: PrivacyLevel.FRIENDS
        return when (level) {
            PrivacyLevel.NOBODY -> if (isArabic) "أنا فقط (خاصة)" else "Only me (private)"
            PrivacyLevel.SPECIFIC -> if (isArabic) "أشخاص محددون (${me.privacyStoriesAllowUids.size})" else "Specific people (${me.privacyStoriesAllowUids.size})"
            PrivacyLevel.FRIENDS -> if (isArabic) "الأصدقاء فقط" else "Friends only"
            PrivacyLevel.EVERYONE -> if (isArabic) "الأصدقاء (ضمن حد القائمة)" else "Friends (list limit)"
        }
    }

    fun formatRemainingTime(remainingMs: Long, isArabic: Boolean): String {
        if (remainingMs <= 0L) return if (isArabic) "منتهية" else "Expired"
        val totalMin = (remainingMs / 60_000L).coerceAtLeast(1L)
        val h = totalMin / 60L
        val m = totalMin % 60L
        return if (isArabic) {
            if (h > 0L) "متبقٍ ${h}س ${m}د" else "متبقٍ ${m}د"
        } else {
            if (h > 0L) "${h}h ${m}m left" else "${m}m left"
        }
    }
}

/**
 * Android media utilities for EXIF-aware camera/gallery image prep, video thumbnailing,
 * and safe FileProvider viewing without broad storage permissions.
 */
object MediaDeviceHelper {
    fun mediaCacheDir(context: Context): File =
        File(context.cacheDir, "media_cache").apply { if (!exists()) mkdirs() }

    fun createCameraCaptureFile(context: Context): File {
        val dir = mediaCacheDir(context)
        return File(dir, "cam_${System.currentTimeMillis()}.jpg")
    }

    fun getFileProviderUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun extractExifRotationDegrees(context: Context, uri: Uri): Float = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    } catch (_: Exception) {
        0f
    }

    fun rotateBitmapIfNeeded(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        return try {
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
        }
    }

    fun prepareImageForInlineSend(
        context: Context,
        uri: Uri,
        maxDim: Int = 960,
        originalName: String = "photo.jpg"
    ): PreparedImage? = try {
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

        val rotated = rotateBitmapIfNeeded(raw, extractExifRotationDegrees(context, uri))
        val result = MediaHelper.compressBitmapToInlineJpeg(rotated, maxBytes = MediaHelper.MAX_INLINE_IMAGE_BYTES)
        val w = rotated.width
        val h = rotated.height
        rotated.recycle()

        result?.let { (b64, byteLen) ->
            PreparedImage(
                base64 = b64,
                width = w,
                height = h,
                compressedBytes = byteLen,
                originalName = MediaHelper.sanitizeDisplayFileName(originalName)
            )
        }
    } catch (_: Exception) {
        null
    }

    fun readVideoMetadata(context: Context, uri: Uri): VideoMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val thumb = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            VideoMetadata(durationMs = durationMs, width = width, height = height, thumbnail = thumb)
        } catch (_: Exception) {
            VideoMetadata(0L, 0, 0, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun copyUriToMediaCache(context: Context, uri: Uri, cacheKey: String, extension: String): File? = try {
        val safeKey = cacheKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80).ifBlank { "media" }
        val safeExt = extension.replace(Regex("[^a-zA-Z0-9]"), "").take(10)
        val fileName = if (safeExt.isNotEmpty()) "$safeKey.$safeExt" else safeKey
        val dir = mediaCacheDir(context).canonicalFile
        val dest = File(dir, fileName).canonicalFile
        if (dest.parentFile != dir) return null
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        dest.takeIf { it.exists() && it.length() > 0L }
    } catch (_: Exception) {
        null
    }

    fun findCachedMediaFile(context: Context, messageId: String, fileName: String?): File? {
        val dir = mediaCacheDir(context)
        val safeKey = messageId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)
        val ext = MediaValidation.extractExtension(fileName)
        val exact = if (ext.isNotEmpty()) File(dir, "$safeKey.$ext") else File(dir, safeKey)
        if (exact.exists() && exact.length() > 0L) return exact
        return dir.listFiles()?.firstOrNull { it.isFile && it.name.startsWith("${safeKey}.") && it.length() > 0L }
    }

    fun openFileSafely(context: Context, file: File, mimeType: String?, fileName: String?): FileOpenOutcome {
        if (!file.exists() || file.length() <= 0L) return FileOpenOutcome.FILE_MISSING
        if (SecurityGuard.analyzeFileName(fileName ?: file.name).isDangerous) {
            return FileOpenOutcome.DANGEROUS_BLOCKED
        }
        return try {
            val uri = getFileProviderUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType?.takeIf { it.isNotBlank() } ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) {
                FileOpenOutcome.NO_VIEWER_APP
            } else {
                context.startActivity(intent)
                FileOpenOutcome.OPENED
            }
        } catch (_: ActivityNotFoundException) {
            FileOpenOutcome.NO_VIEWER_APP
        } catch (_: Exception) {
            FileOpenOutcome.FAILED
        }
    }

    fun cleanupStoryLocalCache(context: Context, storyId: String) {
        val safeKey = storyId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)
        val dir = mediaCacheDir(context)
        dir.listFiles()?.filter { it.isFile && it.name.startsWith("story_${safeKey}") }?.forEach {
            runCatching { it.delete() }
        }
    }
}
