package com.ah.vcam.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.ah.vcam.core.MediaType
import com.ah.vcam.core.mediaTypeFromMime

/** All access goes through content URIs; no filesystem paths are assumed. */
object MediaFiles {
    private const val MAX_SAVE_EDGE = 4096

    fun persist(context: Context, uri: Uri) {
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, read or write) }
            .onFailure { runCatching { context.contentResolver.takePersistableUriPermission(uri, read) } }
    }

    fun release(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun isAvailable(resolver: ContentResolver, uri: String): Boolean = runCatching {
        resolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /** Returns null for files that are not images or videos, or cannot be read. */
    fun describe(context: Context, uri: Uri, now: Long): MediaEntity? = runCatching {
        val resolver = context.contentResolver
        val type = mediaTypeFromMime(resolver.getType(uri)) ?: return null
        var name = "Untitled"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { name = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        var width = 0
        var height = 0
        var duration = 0L
        if (type == MediaType.VIDEO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                fun read(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
                width = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
                height = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                duration = read(MediaMetadataRetriever.METADATA_KEY_DURATION)
            } catch (_: Exception) {
            } finally {
                r.release()
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            width = bounds.outWidth.coerceAtLeast(0)
            height = bounds.outHeight.coerceAtLeast(0)
        }
        MediaEntity(uri.toString(), name, type.name, size, duration, width, height, addedAt = now)
    }.getOrNull()

    fun rename(context: Context, uri: Uri, name: String): Uri? = runCatching {
        DocumentsContract.renameDocument(context.contentResolver, uri, name)
    }.getOrNull()

    fun delete(context: Context, uri: Uri): Boolean = runCatching {
        DocumentsContract.deleteDocument(context.contentResolver, uri)
    }.getOrDefault(false)

    fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample > maxEdge) sample *= 2
        return sample
    }

    /** Writes a rotated/flipped PNG copy to [target]. The original is never touched. */
    fun saveEditedCopy(context: Context, source: Uri, target: Uri, angle: Float, flipX: Boolean, flipY: Boolean): Boolean =
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_SAVE_EDGE)
            }
            val bitmap = resolver.openInputStream(source)!!.use { BitmapFactory.decodeStream(it, null, options) }!!
            val exif = resolver.openInputStream(source)!!.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
            val matrix = Matrix().apply {
                when (exif) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                }
                // Same order as on screen: mirror first, then rotate.
                postScale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)
                postRotate(angle)
            }
            val edited = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            resolver.openOutputStream(target)!!.use { edited.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
            false
        } catch (_: OutOfMemoryError) {
            false
        }

    fun writeText(context: Context, target: Uri, text: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(target, "wt")!!.use { it.write(text.toByteArray()) }
    }.isSuccess

    fun readText(context: Context, source: Uri, limit: Int = 30_000): String? = runCatching {
        context.contentResolver.openInputStream(source)!!.use { input ->
            val reader = input.reader()
            val buffer = CharArray(limit)
            var total = 0
            while (total < limit) {
                val n = reader.read(buffer, total, limit - total)
                if (n < 0) break
                total += n
            }
            String(buffer, 0, total)
        }
    }.getOrNull()
}
