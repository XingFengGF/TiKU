package com.example.gaokaoaiplanner.core.data

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.AbilityDimension
import com.example.gaokaoaiplanner.data.repository.AbilityDimensionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DimensionInitializer {
    private const val PREFS_NAME = "app_prefs"
    private const val KEY_DIMENSIONS_INITIALIZED = "dimensions_initialized"

    suspend fun initializeIfNeeded(context: Context, repository: AbilityDimensionRepository) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DIMENSIONS_INITIALIZED, false)) return

        withContext(Dispatchers.IO) {
            try {
                // 数学 6 维度
                listOf(
                    AbilityDimension(subject = "数学", dimensionName = "抽象思维", description = "对符号、概念、定义的理解与推理能力", defaultWeight = 0.15f),
                    AbilityDimension(subject = "数学", dimensionName = "逻辑推理", description = "演绎、归纳、反证等严密推导能力", defaultWeight = 0.20f),
                    AbilityDimension(subject = "数学", dimensionName = "运算求解", description = "数值计算、代数变形、方程求解的准确度", defaultWeight = 0.20f),
                    AbilityDimension(subject = "数学", dimensionName = "空间想象", description = "对几何图形、空间关系的感知与转换能力", defaultWeight = 0.15f),
                    AbilityDimension(subject = "数学", dimensionName = "数学建模", description = "将实际问题转化为数学模型的能力", defaultWeight = 0.15f),
                    AbilityDimension(subject = "数学", dimensionName = "数据分析", description = "处理图表、提取信息、预测趋势的能力", defaultWeight = 0.15f)
                ).forEach { repository.insert(it) }

                // 物理 6 维度
                listOf(
                    AbilityDimension(subject = "物理", dimensionName = "概念理解", description = "对物理定律、定义的本质把握", defaultWeight = 0.15f),
                    AbilityDimension(subject = "物理", dimensionName = "规律应用", description = "运用公式、定理解决具体问题的能力", defaultWeight = 0.25f),
                    AbilityDimension(subject = "物理", dimensionName = "模型建构", description = "将实际情景简化为理想物理模型的能力", defaultWeight = 0.20f),
                    AbilityDimension(subject = "物理", dimensionName = "图像分析", description = "解读运动图像、电路图、场线分布的能力", defaultWeight = 0.15f),
                    AbilityDimension(subject = "物理", dimensionName = "实验探究", description = "设计实验、处理数据、误差分析的能力", defaultWeight = 0.15f),
                    AbilityDimension(subject = "物理", dimensionName = "数学工具", description = "运用向量、微元、极值等数学方法的能力", defaultWeight = 0.10f)
                ).forEach { repository.insert(it) }

                // 化学 5 维度
                listOf(
                    AbilityDimension(subject = "化学", dimensionName = "宏观辨识", description = "从宏观角度认识物质及其变化", defaultWeight = 0.20f),
                    AbilityDimension(subject = "化学", dimensionName = "微观探析", description = "从微观层面理解物质结构与性质", defaultWeight = 0.20f),
                    AbilityDimension(subject = "化学", dimensionName = "变化观念", description = "认识化学变化的本质与规律", defaultWeight = 0.20f),
                    AbilityDimension(subject = "化学", dimensionName = "平衡思想", description = "运用平衡原理解释化学现象", defaultWeight = 0.20f),
                    AbilityDimension(subject = "化学", dimensionName = "实验探究", description = "设计并完成化学实验的能力", defaultWeight = 0.20f)
                ).forEach { repository.insert(it) }

                // 生物 4 维度
                listOf(
                    AbilityDimension(subject = "生物", dimensionName = "生命观念", description = "理解生命的本质特征与规律", defaultWeight = 0.25f),
                    AbilityDimension(subject = "生物", dimensionName = "科学思维", description = "运用科学方法分析与解决问题", defaultWeight = 0.25f),
                    AbilityDimension(subject = "生物", dimensionName = "科学探究", description = "设计实验、收集证据、得出结论", defaultWeight = 0.25f),
                    AbilityDimension(subject = "生物", dimensionName = "社会责任", description = "关注生物学相关的社会议题", defaultWeight = 0.25f)
                ).forEach { repository.insert(it) }

                prefs.edit().putBoolean(KEY_DIMENSIONS_INITIALIZED, true).apply()
                android.util.Log.d("DimensionInitializer", "维度定义初始化成功")
            } catch (e: Exception) {
                android.util.Log.e("DimensionInitializer", "维度定义初始化失败: ${e.message}", e)
            }
        }
    }
}
