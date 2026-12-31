package com.example.gaokaoaiplanner

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.example.gaokaoaiplanner.data.local.AppDatabase
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class DatabaseMigrationTest {

    private val TEST_DB = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java.canonicalName,
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    @Throws(IOException::class)
    fun migrateAll() {
        // 从版本1开始，然后迁移到最新版本
        helper.createDatabase(TEST_DB, 1).apply {
            // 版本1的数据库初始化
            execSQL("INSERT INTO system_config (id, dailyTaskLimit, dailyImprovementCap, allowHardProblems, autoReduceOnLowEnergy) VALUES (1, 3, 2.5, 1, 1)")
            close()
        }

        // 打开最新版本的数据库，验证迁移是否成功
        helper.runMigrationsAndValidate(TEST_DB, 15, true, AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15)

        // 验证数据库结构
        val db = helper.getDatabase(TEST_DB, 15)
        verifyDatabaseSchema(db)
        db.close()
    }

    private fun verifyDatabaseSchema(db: SupportSQLiteDatabase) {
        // 验证knowledge_point_ability表的字段
        val knowledgePointAbilityColumns = db.query("PRAGMA table_info(knowledge_point_ability)")
        val kpColumnNames = mutableListOf<String>()
        while (knowledgePointAbilityColumns.moveToNext()) {
            kpColumnNames.add(knowledgePointAbilityColumns.getString(knowledgePointAbilityColumns.getColumnIndexOrThrow("name")))
        }
        knowledgePointAbilityColumns.close()
        
        // 验证必要字段是否存在
        assert(kpColumnNames.contains("examFrequency"))
        assert(kpColumnNames.contains("theta"))
        assert(kpColumnNames.contains("itemDifficulty"))
        assert(kpColumnNames.contains("masteryProbability"))
        assert(kpColumnNames.contains("memoryStrength"))
        assert(kpColumnNames.contains("lastReviewTime"))
        assert(kpColumnNames.contains("reviewCount"))
        assert(kpColumnNames.contains("parentId"))
        assert(kpColumnNames.contains("level"))
        assert(kpColumnNames.contains("sortOrder"))
        assert(kpColumnNames.contains("dimensionId"))
        assert(kpColumnNames.contains("examScoreWeight"))
        assert(kpColumnNames.contains("importanceFactor"))

        // 验证learning_task表的字段
        val learningTaskColumns = db.query("PRAGMA table_info(learning_task)")
        val ltColumnNames = mutableListOf<String>()
        while (learningTaskColumns.moveToNext()) {
            ltColumnNames.add(learningTaskColumns.getString(learningTaskColumns.getColumnIndexOrThrow("name")))
        }
        learningTaskColumns.close()
        
        assert(ltColumnNames.contains("questionFeature"))
        assert(ltColumnNames.contains("recommendedQuestionCount"))
        assert(ltColumnNames.contains("isLockedByUser"))
        assert(ltColumnNames.contains("completionStatus"))

        // 验证wrong_question表的字段
        val wrongQuestionColumns = db.query("PRAGMA table_info(wrong_question)")
        val wqColumnNames = mutableListOf<String>()
        while (wrongQuestionColumns.moveToNext()) {
            wqColumnNames.add(wrongQuestionColumns.getString(wrongQuestionColumns.getColumnIndexOrThrow("name")))
        }
        wrongQuestionColumns.close()
        
        assert(wqColumnNames.contains("isHighFreq"))
        assert(wqColumnNames.contains("firstErrorTime"))
        assert(wqColumnNames.contains("lastErrorTime"))
        assert(wqColumnNames.contains("correctCount"))

        // 验证system_config表的字段
        val systemConfigColumns = db.query("PRAGMA table_info(system_config)")
        val scColumnNames = mutableListOf<String>()
        while (systemConfigColumns.moveToNext()) {
            scColumnNames.add(systemConfigColumns.getString(systemConfigColumns.getColumnIndexOrThrow("name")))
        }
        systemConfigColumns.close()
        
        assert(scColumnNames.contains("dailyTaskLimit"))
        assert(scColumnNames.contains("dailyImprovementCap"))
        assert(scColumnNames.contains("allowHardProblems"))
        assert(scColumnNames.contains("autoReduceOnLowEnergy"))
        assert(scColumnNames.contains("apiProvider"))
        assert(scColumnNames.contains("textModel"))
        assert(scColumnNames.contains("imageModel"))
        assert(scColumnNames.contains("aiSuggestionEnabled"))
        assert(scColumnNames.contains("targetGaokaoScore"))
        assert(scColumnNames.contains("scorePredictionMode"))
        assert(scColumnNames.contains("lastPredictedScore"))
        assert(scColumnNames.contains("predictedScoreHistory"))
        assert(scColumnNames.contains("subjectFullScores"))
        assert(scColumnNames.contains("targetProvince"))
        assert(scColumnNames.contains("apiBaseUrl"))

        // 验证新表是否存在
        val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tableNames = mutableListOf<String>()
        while (tables.moveToNext()) {
            tableNames.add(tables.getString(tables.getColumnIndexOrThrow("name")))
        }
        tables.close()
        
        assert(tableNames.contains("ability_dimension"))
        assert(tableNames.contains("user_dimension_ability"))
        assert(tableNames.contains("mock_exam_record"))

        // 验证索引是否存在
        val indexes = db.query("SELECT name FROM sqlite_master WHERE type='index'")
        val indexNames = mutableListOf<String>()
        while (indexes.moveToNext()) {
            indexNames.add(indexes.getString(indexes.getColumnIndexOrThrow("name")))
        }
        indexes.close()
        
        assert(indexNames.contains("index_knowledge_point_ability_parentId"))
        assert(indexNames.contains("index_learning_task_createTime_completionStatus"))
        assert(indexNames.contains("index_knowledge_point_ability_subject_parentId"))
    }
}
