package com.ah.vcam.core

enum class MediaType { VIDEO, IMAGE, STREAM }

/** Common description of something the studios can preview. */
sealed interface MediaSource {
    val uri: String
    val label: String

    data class Video(override val uri: String, override val label: String = "Video") : MediaSource
    data class Image(override val uri: String, override val label: String = "Image") : MediaSource
    data class Stream(override val uri: String, override val label: String = "Stream") : MediaSource
}

val PLAYBACK_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

fun formatDuration(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, s)
    else "%d:%02d".format(java.util.Locale.US, m, s)
}

fun formatSize(bytes: Long): String = when {
    bytes < 0 -> "Unknown"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(java.util.Locale.US, bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(java.util.Locale.US, bytes / 1048576.0)
    else -> "%.2f GB".format(java.util.Locale.US, bytes / 1073741824.0)
}

fun mediaTypeFromMime(mime: String?): MediaType? = when {
    mime == null -> null
    mime.startsWith("video/") -> MediaType.VIDEO
    mime.startsWith("image/") -> MediaType.IMAGE
    else -> null
}
