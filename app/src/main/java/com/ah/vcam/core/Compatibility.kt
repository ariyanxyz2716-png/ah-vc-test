package com.ah.vcam.core

data class DeviceFacts(
    val androidRelease: String,
    val sdk: Int,
    val manufacturer: String,
    val model: String,
    val abis: List<String>,
)

data class CameraEngineReport(
    val status: String,
    val rootStatus: String,
    val integrationAvailable: Boolean,
    val compatibility: String,
    val missing: List<String>,
)

/**
 * This build ships no camera integration. The report is deliberately constant
 * about that; only the device notes depend on the hardware.
 */
fun evaluateCameraEngine(facts: DeviceFacts): CameraEngineReport = CameraEngineReport(
    status = "Not included",
    rootStatus = "Unknown (not checked)",
    integrationAvailable = false,
    compatibility = if (facts.sdk >= 26) "Media Studio supported. Camera replacement not provided."
    else "Android 8.0 or newer is required.",
    missing = listOf(
        "Android has no standard public API for replacing another app's camera input.",
        "This app contains no system hook, root component or camera injection module.",
    ),
)
