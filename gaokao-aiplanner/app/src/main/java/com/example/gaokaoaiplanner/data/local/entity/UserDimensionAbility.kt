package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_dimension_ability")
data class UserDimensionAbility(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dimensionId: Long,         // 关联 AbilityDimension
    val abilityScore: Int,         // 0-100
    val confidenceLevel: Float,    // 置信度 0-1，基于样本量
    val sampleCount: Int,          // 答题样本数
    val lastUpdated: Long
)
