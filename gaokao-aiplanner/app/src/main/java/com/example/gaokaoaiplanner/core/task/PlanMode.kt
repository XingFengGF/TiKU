package com.example.gaokaoaiplanner.core.task

enum class PlanMode(val displayName: String, val taskCountOffset: Int, val questionMultiplier: Float) {
    EXTREME("极限提分", 1, 1.3f),
    BALANCED("均衡稳步", 0, 1.0f),
    EASY("轻松保基", -1, 0.7f);

    companion object {
        fun fromDisplayName(name: String): PlanMode {
            return values().find { it.displayName == name } ?: BALANCED
        }
    }
}
