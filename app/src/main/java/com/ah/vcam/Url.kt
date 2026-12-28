package com.ah.vcam

/** HTTPS only, with a host and no embedded credentials. */
fun isValidStreamUrl(url: String): Boolean = runCatching {
    val u = java.net.URI(url.trim())
    u.scheme.equals("https", true) && !u.host.isNullOrBlank() && u.userInfo == null
}.getOrDefault(false)
