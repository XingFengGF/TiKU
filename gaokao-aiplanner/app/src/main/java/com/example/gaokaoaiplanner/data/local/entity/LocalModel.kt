
package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_models")
data class LocalModel(
    @PrimaryKey
    val id: String,
    val name: String,
    val displayName: String,
    val description: String,
    val modelSize: String,
    val modelType: ModelType,
    val modelPath: String? = null,
    val isDownloaded: Boolean = false,
    val isEnabled: Boolean = false,
    val downloadUrl: String,
    val mirrorSource: MirrorSource,
    val ramRequirement: Int,
    val cpuRequirement: Int,
    val lastUsed: Long = 0L
) {
    enum class ModelType {
        QWEN_0_6B,
        QWEN_2B,
        MINICPM_0_5B,
        MINICPM_2B,
        GEMMA_4_E2B,
        QWEN_3_5_2B,
        MINICPM_4_0_2B
    }

    enum class MirrorSource {
        QWEN_MIRROR,
        MINICPM_MIRROR,
        MODEL_SCOPE
    }
}
