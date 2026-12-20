package com.personal.queuesend.domain.model

data class AppTargetProfile(
    val packageName: String,
    val displayName: String,
    val inputViewIds: List<String> = emptyList(),
    val sendViewIds: List<String> = emptyList(),
    val chatTitleViewIds: List<String> = emptyList(),
    val isSmsApp: Boolean = false,
    val isSandbox: Boolean = false,
    val preferPasteFallback: Boolean = false
)
