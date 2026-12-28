package ai.opencode.server.model

import kotlinx.serialization.Serializable

@Serializable
data class OpenCodeGoQuota(val rolling: Window, val weekly: Window, val monthly: Window) {
    @Serializable
    data class Window(val percent: Double, val limited: Boolean, val resetsAt: Long) {
        val remaining: Double get() = if (limited) 0.0 else 1.0 - percent.coerceIn(0.0, 100.0) / 100.0
    }
}
