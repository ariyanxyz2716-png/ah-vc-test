package com.ah.vcam

import com.ah.vcam.core.*
import com.ah.vcam.data.MediaEntity
import com.ah.vcam.data.MediaFiles
import com.ah.vcam.data.ProfileEntity
import com.ah.vcam.ui.LibraryFilter
import com.ah.vcam.ui.LibrarySort
import com.ah.vcam.ui.filterMedia
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun formatting() {
        assertEquals("0:05", formatDuration(5_000))
        assertEquals("1:02:03", formatDuration(3_723_000))
        assertEquals("Unknown", formatSize(-1))
        assertEquals("1.5 KB", formatSize(1536))
    }

    @Test fun mediaValidation() {
        assertEquals(MediaType.VIDEO, mediaTypeFromMime("video/mp4"))
        assertEquals(MediaType.IMAGE, mediaTypeFromMime("image/png"))
        assertNull(mediaTypeFromMime("application/pdf"))
        assertNull(mediaTypeFromMime(null))
        assertEquals(4, MediaFiles.sampleSize(12000, 9000, 4096))
        assertEquals(1, MediaFiles.sampleSize(100, 100, 4096))
    }

    @Test fun profileRoundTripRemovesSecretsAndUris() {
        val original = ProfileEntity(
            name = "Studio", mediaType = "STREAM", videoUri = "content://private/1",
            streamUrl = "https://example.com/live.m3u8?token=abc#x", speed = 1.5f, rotation = 90,
        )
        val text = ProfileCodec.encode(original)
        assertFalse(text.contains("token"))
        assertFalse(text.contains("content:"))
        val decoded = ProfileCodec.decode(text, 42).getOrThrow()
        assertEquals("Studio", decoded.name)
        assertEquals("https://example.com/live.m3u8", decoded.streamUrl)
        assertEquals(1.5f, decoded.speed, 0f)
        assertEquals(90, decoded.rotation)
        assertEquals(42, decoded.createdAt)
        assertFalse(decoded.active)
    }

    @Test fun profileImportRejectsBadInput() {
        val good = ProfileCodec.encode(ProfileEntity(name = "A"))
        assertTrue(ProfileCodec.decode("not json", 0).isFailure)
        assertTrue(ProfileCodec.decode("{}", 0).isFailure)
        assertTrue(ProfileCodec.decode(good.replace("\"version\": 1", "\"version\": 9"), 0).isFailure)
        assertTrue(ProfileCodec.decode(good.replace("\"streamUrl\": \"\"", "\"streamUrl\": \"http://x.com\""), 0).isFailure)
        assertTrue(ProfileCodec.decode("x".repeat(30_000), 0).isFailure)
    }

    @Test fun libraryFiltering() {
        val items = listOf(
            MediaEntity("a", "Beach", "VIDEO", size = 10, addedAt = 1, favorite = true),
            MediaEntity("b", "apple", "IMAGE", size = 30, addedAt = 2, lastOpenedAt = 5),
        )
        fun ids(f: LibraryFilter, q: String = "", s: LibrarySort = LibrarySort.DATE) = filterMedia(items, f, q, s).map { it.uri }
        assertEquals(listOf("b", "a"), ids(LibraryFilter.ALL))
        assertEquals(listOf("b", "a"), ids(LibraryFilter.ALL, s = LibrarySort.NAME))
        assertEquals(listOf("a"), ids(LibraryFilter.VIDEOS))
        assertEquals(listOf("a"), ids(LibraryFilter.FAVORITES))
        assertEquals(listOf("b"), ids(LibraryFilter.RECENT))
        assertEquals(listOf("a"), ids(LibraryFilter.ALL, "bea"))
    }

    @Test fun cameraEngineNeverClaimsIntegration() {
        val report = evaluateCameraEngine(DeviceFacts("16", 36, "Xiaomi", "Redmi", listOf("arm64-v8a")))
        assertFalse(report.integrationAvailable)
        assertTrue(report.rootStatus.startsWith("Unknown"))
    }

    @Test fun logRedactsAddresses() {
        val text = AppLog.redact("failed https://a.example/x?k=1 and content://media/2")
        assertEquals("failed [redacted] and [redacted]", text)
    }
}
