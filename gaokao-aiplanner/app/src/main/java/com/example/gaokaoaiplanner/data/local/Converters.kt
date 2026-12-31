package com.example.gaokaoaiplanner.data.local

import androidx.room.TypeConverter
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import com.example.gaokaoaiplanner.data.local.entity.ExamRecord
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.data.local.entity.LocalModel
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion

class Converters {

    @TypeConverter
    fun fromTaskType(value: LearningTask.TaskType): String = value.name

    @TypeConverter
    fun toTaskType(value: String): LearningTask.TaskType =
        LearningTask.TaskType.valueOf(value)

    @TypeConverter
    fun fromCompletionStatus(value: LearningTask.CompletionStatus): String = value.name

    @TypeConverter
    fun toCompletionStatus(value: String): LearningTask.CompletionStatus =
        LearningTask.CompletionStatus.valueOf(value)

    @TypeConverter
    fun fromModelType(value: LocalModel.ModelType): String = value.name

    @TypeConverter
    fun toModelType(value: String): LocalModel.ModelType =
        LocalModel.ModelType.valueOf(value)

    @TypeConverter
    fun fromMirrorSource(value: LocalModel.MirrorSource): String = value.name

    @TypeConverter
    fun toMirrorSource(value: String): LocalModel.MirrorSource =
        LocalModel.MirrorSource.valueOf(value)

    // === ExamRecord.JudgmentResult ===
    @TypeConverter
    fun fromJudgmentResult(value: ExamRecord.JudgmentResult): String = value.name

    @TypeConverter
    fun toJudgmentResult(value: String): ExamRecord.JudgmentResult =
        ExamRecord.JudgmentResult.valueOf(value)

    // === WrongQuestion.ErrorType ===
    @TypeConverter
    fun fromErrorType(value: WrongQuestion.ErrorType): String = value.name

    @TypeConverter
    fun toErrorType(value: String): WrongQuestion.ErrorType =
        WrongQuestion.ErrorType.valueOf(value)

    // === WrongQuestion.InputMethod ===
    @TypeConverter
    fun fromInputMethod(value: WrongQuestion.InputMethod): String = value.name

    @TypeConverter
    fun toInputMethod(value: String): WrongQuestion.InputMethod =
        WrongQuestion.InputMethod.valueOf(value)

    // === EnergyLog.TriggerReason ===
    @TypeConverter
    fun fromTriggerReason(value: EnergyLog.TriggerReason): String = value.name

    @TypeConverter
    fun toTriggerReason(value: String): EnergyLog.TriggerReason =
        EnergyLog.TriggerReason.valueOf(value)

    // === SystemConfig.UIMode ===
    @TypeConverter
    fun fromUIMode(value: SystemConfig.UIMode): String = value.name

    @TypeConverter
    fun toUIMode(value: String): SystemConfig.UIMode =
        SystemConfig.UIMode.valueOf(value)

    // === SystemConfig.TimeScene ===
    @TypeConverter
    fun fromTimeScene(value: SystemConfig.TimeScene): String = value.name

    @TypeConverter
    fun toTimeScene(value: String): SystemConfig.TimeScene =
        SystemConfig.TimeScene.valueOf(value)

    // === SystemConfig.ScorePredictionMode ===
    @TypeConverter
    fun fromScorePredictionMode(value: SystemConfig.ScorePredictionMode): String = value.name

    @TypeConverter
    fun toScorePredictionMode(value: String): SystemConfig.ScorePredictionMode =
        SystemConfig.ScorePredictionMode.valueOf(value)
}
