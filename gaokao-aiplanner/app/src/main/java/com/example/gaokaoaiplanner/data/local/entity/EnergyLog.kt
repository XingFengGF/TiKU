package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "energy_log")
data class EnergyLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val energyValue: Int,
    val triggerReason: TriggerReason,
    val taskCompletionRate: Float = 0.0f
) {
    enum class TriggerReason {
        TASK_COMPLETED,
        TASK_SKIPPED,
        DAILY_DECAY,
        WRONG_QUESTION_ADDED,
        ABILITY_IMPROVED,
        ENERGY_RECOVERY,
        SYSTEM_INIT
    }

    companion object {
        const val MIN_ENERGY = 0
        const val MAX_ENERGY = 100
        const val DEFAULT_ENERGY = 50
        const val RECOVERY_AMOUNT = 10
        const val DECAY_AMOUNT = 5
    }
}