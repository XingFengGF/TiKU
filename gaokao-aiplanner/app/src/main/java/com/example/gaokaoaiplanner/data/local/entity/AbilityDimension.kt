package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ability_dimension")
data class AbilityDimension(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,           // 数学/物理/化学/生物
    val dimensionName: String,     // 如"抽象思维"
    val description: String,       // 维度说明
    val defaultWeight: Float       // 默认权重（用于综合分合成）
)
