package com.personal.queuesend.domain.model

data class AppCalibration(
    val packageName: String,
    val orientation: Int,
    val inputNormX: Float? = null,
    val inputNormY: Float? = null,
    val sendNormX: Float,
    val sendNormY: Float,
    val imeWasVisible: Boolean = true,
    val preferGestureFallback: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
