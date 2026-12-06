package com.velo.core.model

/** Build information supplied by the application module. */
data class AppInfo(
    val versionName: String,
    val versionCode: Long,
    val isDebugBuild: Boolean,
)
