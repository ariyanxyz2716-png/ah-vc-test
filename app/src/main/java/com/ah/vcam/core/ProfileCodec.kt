package com.ah.vcam.core

import com.ah.vcam.data.ProfileEntity
import com.ah.vcam.isValidStreamUrl
import org.json.JSONObject

/**
 * Versioned JSON format for profile export and import.
 * Device-specific media URIs are never exported, and stream URLs are exported
 * without query or fragment because those often carry access tokens.
 */
object ProfileCodec {
    const val FORMAT = "ah-vcam-profile"
    const val VERSION = 1
    private const val MAX_CHARS = 20_000

    fun stripSecrets(url: String): String =
        if (!isValidStreamUrl(url)) "" else url.trim().substringBefore('#').substringBefore('?')

    fun encode(p: ProfileEntity): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("name", p.name)
        .put("description", p.description)
        .put("mediaType", p.mediaType)
        .put("streamUrl", stripSecrets(p.streamUrl))
        .put("speed", p.speed.toDouble())
        .put("loop", p.loop)
        .put("volume", p.volume.toDouble())
        .put("aspect", p.aspect)
        .put("rotation", p.rotation)
        .put("zoomMode", p.zoomMode)
        .toString(2)

    fun decode(text: String, now: Long): Result<ProfileEntity> = runCatching {
        require(text.length <= MAX_CHARS) { "File is too large for a profile" }
        val o = JSONObject(text)
        require(o.optString("format") == FORMAT) { "Not an AH profile file" }
        require(o.optInt("version") == VERSION) { "Unsupported profile version" }
        val name = o.optString("name").trim()
        require(name.isNotEmpty() && name.length <= 80) { "Profile name must be 1-80 characters" }
        val type = o.optString("mediaType", MediaType.VIDEO.name)
        require(MediaType.entries.any { it.name == type }) { "Unknown media type" }
        val url = o.optString("streamUrl")
        require(url.isEmpty() || isValidStreamUrl(url)) { "Stream URL must be HTTPS without credentials" }
        val speed = o.optDouble("speed", 1.0).toFloat()
        require(speed in 0.25f..2f) { "Speed out of range" }
        val volume = o.optDouble("volume", 1.0).toFloat()
        require(volume in 0f..1f) { "Volume out of range" }
        ProfileEntity(
            name = name,
            description = o.optString("description").take(500),
            mediaType = type,
            streamUrl = stripSecrets(url),
            speed = speed,
            loop = o.optBoolean("loop"),
            volume = volume,
            aspect = o.optString("aspect", "FIT").takeIf { it in ASPECTS } ?: "FIT",
            rotation = ((o.optInt("rotation") % 360) + 360) % 360 / 90 * 90,
            zoomMode = if (o.optString("zoomMode") == "FILL") "FILL" else "FIT",
            createdAt = now,
        )
    }

    val ASPECTS = listOf("FIT", "STRETCH", "ZOOM")
}
