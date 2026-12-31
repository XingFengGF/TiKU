package com.example.gaokaoaiplanner.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.gaokaoaiplanner.data.local.dao.*
import com.example.gaokaoaiplanner.data.local.entity.*

@Database(
    entities = [
        KnowledgePointAbility::class,
        LearningTask::class,
        WrongQuestion::class,
        ExamRecord::class,
        SystemConfig::class,
        EnergyLog::class,
        AbilityDimension::class,
        UserDimensionAbility::class,
        MockExamRecord::class,
        LocalModel::class,
        UserPersonaSnapshot::class
    ],
    version = 28,  // 版本28，更新数据库schema
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun knowledgePointAbilityDao(): KnowledgePointAbilityDao
    abstract fun learningTaskDao(): LearningTaskDao
    abstract fun wrongQuestionDao(): WrongQuestionDao
    abstract fun examRecordDao(): ExamRecordDao
    abstract fun systemConfigDao(): SystemConfigDao
    abstract fun energyLogDao(): EnergyLogDao
    abstract fun abilityDimensionDao(): AbilityDimensionDao
    abstract fun userDimensionAbilityDao(): UserDimensionAbilityDao
    abstract fun mockExamRecordDao(): MockExamRecordDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun userPersonaSnapshotDao(): UserPersonaSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        private const val DATABASE_NAME = "gaokao_ai_planner_db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN examFrequency INTEGER NOT NULL DEFAULT 3")
                database.execSQL("ALTER TABLE learning_task ADD COLUMN questionFeature TEXT")
                database.execSQL("ALTER TABLE learning_task ADD COLUMN recommendedQuestionCount INTEGER NOT NULL DEFAULT 10")
                database.execSQL("ALTER TABLE learning_task ADD COLUMN isLockedByUser INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE system_config ADD COLUMN dailyTaskLimit INTEGER NOT NULL DEFAULT 3")
                database.execSQL("ALTER TABLE system_config ADD COLUMN dailyImprovementCap REAL NOT NULL DEFAULT 2.5")
                database.execSQL("ALTER TABLE system_config ADD COLUMN allowHardProblems INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE system_config ADD COLUMN autoReduceOnLowEnergy INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE system_config ADD COLUMN apiProvider TEXT")
                database.execSQL("ALTER TABLE system_config ADD COLUMN textModel TEXT")
                database.execSQL("ALTER TABLE system_config ADD COLUMN imageModel TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE learning_task ADD COLUMN completionStatus TEXT NOT NULL DEFAULT 'PENDING'")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE wrong_question ADD COLUMN isHighFreq INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE wrong_question ADD COLUMN firstErrorTime INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE wrong_question ADD COLUMN lastErrorTime INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE system_config ADD COLUMN aiSuggestionEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }
        
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // KnowledgePointAbility表新增IRT模型和艾宾浩斯遗忘曲线字段
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN theta REAL NOT NULL DEFAULT 0.0")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN itemDifficulty REAL NOT NULL DEFAULT 0.0")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN masteryProbability REAL NOT NULL DEFAULT 0.5")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN memoryStrength REAL NOT NULL DEFAULT 1.0")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN lastReviewTime INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN reviewCount INTEGER NOT NULL DEFAULT 0")
                
                // SystemConfig表新增预测功能字段
                database.execSQL("ALTER TABLE system_config ADD COLUMN targetGaokaoScore INTEGER NOT NULL DEFAULT 650")
                database.execSQL("ALTER TABLE system_config ADD COLUMN scorePredictionMode TEXT NOT NULL DEFAULT 'AI_ANALYSIS'")
                database.execSQL("ALTER TABLE system_config ADD COLUMN lastPredictedScore REAL")
                database.execSQL("ALTER TABLE system_config ADD COLUMN predictedScoreHistory TEXT")
                database.execSQL("ALTER TABLE system_config ADD COLUMN subjectFullScores TEXT")
                database.execSQL("ALTER TABLE system_config ADD COLUMN targetProvince TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 安全地添加apiBaseUrl字段（如果不存在）
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN apiBaseUrl TEXT")
                } catch (e: Exception) {
                    // 字段已存在，忽略错误
                    android.util.Log.w("AppDatabase", "apiBaseUrl column already exists, skipping")
                }
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // KnowledgePointAbility表新增树形结构字段
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN parentId INTEGER")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN level INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                // 手动创建索引，名称必须与 Room 自动生成的名称一致
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_parentId ON knowledge_point_ability(parentId)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建维度定义表
                database.execSQL("""
                    CREATE TABLE ability_dimension (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        subject TEXT NOT NULL,
                        dimensionName TEXT NOT NULL,
                        description TEXT NOT NULL,
                        defaultWeight REAL NOT NULL
                    )
                """)
                // 创建用户维度分表
                database.execSQL("""
                    CREATE TABLE user_dimension_ability (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dimensionId INTEGER NOT NULL,
                        abilityScore INTEGER NOT NULL,
                        confidenceLevel REAL NOT NULL,
                        sampleCount INTEGER NOT NULL,
                        lastUpdated INTEGER NOT NULL
                    )
                """)
                // 为知识点表添加维度关联字段（不添加外键约束，由应用层维护）
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN dimensionId INTEGER")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建模拟考试记录表
                database.execSQL("""
                    CREATE TABLE mock_exam_record (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        examName TEXT NOT NULL,
                        examDate INTEGER NOT NULL,
                        subject TEXT NOT NULL,
                        score REAL NOT NULL,
                        totalScore REAL NOT NULL,
                        rank INTEGER,
                        totalRank INTEGER
                    )
                """)
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为知识点表添加考纲分值权重字段
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN examScoreWeight REAL NOT NULL DEFAULT 1.0")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为知识点表添加重要性因子字段
                database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN importanceFactor REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为learning_task表添加createTime和completionStatus的复合索引
                database.execSQL("CREATE INDEX IF NOT EXISTS index_learning_task_createTime_completionStatus ON learning_task(createTime, completionStatus)")
                // 为knowledge_point_ability表添加subject和parentId的复合索引
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_subject_parentId ON knowledge_point_ability(subject, parentId)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为wrong_question表添加correctCount字段
                database.execSQL("ALTER TABLE wrong_question ADD COLUMN correctCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 确保system_config表中有默认的高考日期记录
                // 2026年6月7日 09:00:00 的时间戳
                val defaultGaokaoTimestamp = 1780794000000L
                
                // 检查是否有记录，如果没有则插入默认记录
                val cursor = database.query("SELECT COUNT(*) FROM system_config")
                cursor.moveToFirst()
                val count = cursor.getLong(0)
                cursor.close()
                
                if (count == 0L) {
                    // 插入默认的系统配置记录
                    database.execSQL("""
                        INSERT INTO system_config (
                            id, gaokaoDate, uiMode, timeScene, energyThreshold,
                            userAbilityBaseline, lastUpdateTime, dailyTaskLimit,
                            dailyImprovementCap, allowHardProblems, autoReduceOnLowEnergy,
                            aiSuggestionEnabled, targetGaokaoScore, scorePredictionMode,
                            localModelEnabled, localAIOnlyMode
                        ) VALUES (
                            1, $defaultGaokaoTimestamp, 'LIGHT', 'DAY', 30,
                            50, ${System.currentTimeMillis()}, 3,
                            2.5, 1, 1,
                            1, 650, 'AI_ANALYSIS',
                            0, 0
                        )
                    """)
                } else {
                    // 更新现有记录中gaokaoDate为0的记录
                    database.execSQL("UPDATE system_config SET gaokaoDate = $defaultGaokaoTimestamp WHERE gaokaoDate = 0 OR gaokaoDate IS NULL")
                }
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为knowledge_point_ability表添加questionType和examSkill字段
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN questionType TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "questionType column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN examSkill TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "examSkill column already exists")
                }
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 【修复】为knowledge_point_ability表添加isPlateau字段
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN is_plateau INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "is_plateau column already exists")
                }
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为system_config表添加tikuApiKey字段
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN tikuApiKey TEXT")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "tikuApiKey column already exists")
                }
            }
        }

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为knowledge_point_ability表添加examTrend字段
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN examTrend TEXT NOT NULL DEFAULT 'stable'")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "examTrend column already exists")
                }
            }
        }

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为wrong_question表添加详细分析字段
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN errorReason TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "errorReason column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN difficulty INTEGER NOT NULL DEFAULT 3")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "difficulty column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN knowledgeTags TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "knowledgeTags column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN questionContent TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "questionContent column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN userAnswer TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "userAnswer column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN correctAnswer TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "correctAnswer column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN analysisText TEXT NOT NULL DEFAULT ''")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "analysisText column already exists")
                }
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建用户画像快照表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS user_persona_snapshot (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        learningStyle TEXT NOT NULL DEFAULT '',
                        peakStudyHours TEXT NOT NULL DEFAULT '',
                        optimalSessionLength INTEGER NOT NULL DEFAULT 45,
                        fatiguePattern TEXT NOT NULL DEFAULT '',
                        subjectProfile TEXT NOT NULL DEFAULT '',
                        strongSubjects TEXT NOT NULL DEFAULT '',
                        weakSubjects TEXT NOT NULL DEFAULT '',
                        crossSubjectInsight TEXT NOT NULL DEFAULT '',
                        errorPatterns TEXT NOT NULL DEFAULT '',
                        errorTrend TEXT NOT NULL DEFAULT '',
                        conceptualGaps TEXT NOT NULL DEFAULT '',
                        overallProgress REAL NOT NULL DEFAULT 0,
                        predictedGaokaoScore REAL NOT NULL DEFAULT 0,
                        scoreTrend TEXT NOT NULL DEFAULT 'stable',
                        daysToGaokao INTEGER NOT NULL DEFAULT 0,
                        personalizedStrategy TEXT NOT NULL DEFAULT '',
                        priorityKnowledgePoints TEXT NOT NULL DEFAULT '',
                        riskWarnings TEXT NOT NULL DEFAULT '',
                        snapshotVersion INTEGER NOT NULL DEFAULT 1,
                        dataPointsUsed INTEGER NOT NULL DEFAULT 0,
                        aiConfidence REAL NOT NULL DEFAULT 0,
                        createTime INTEGER NOT NULL,
                        updateTime INTEGER NOT NULL
                    )
                """)
            }
        }

        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Schema update migration - adjust based on actual changes made
                android.util.Log.i("AppDatabase", "Migrating from version 27 to 28")
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为system_config表添加题库服务器相关字段
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN tikuServerUrl TEXT")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "tikuServerUrl column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN recognitionMode TEXT")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "recognitionMode column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN useTikuServer INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "useTikuServer column already exists")
                }
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 为wrong_question表添加subject字段
                try {
                    database.execSQL("ALTER TABLE wrong_question ADD COLUMN subject TEXT NOT NULL DEFAULT '其他'")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "subject column already exists")
                }
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 添加缺失的localAIOnlyMode字段
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN localAIOnlyMode INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "localAIOnlyMode column already exists")
                }
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 添加缺失的字段
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN averageLearningHours REAL NOT NULL DEFAULT 0.0")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "averageLearningHours column already exists")
                }
                
                try {
                    database.execSQL("ALTER TABLE knowledge_point_ability ADD COLUMN boxLevel INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    android.util.Log.w("AppDatabase", "boxLevel column already exists")
                }
                
                // 创建缺失的索引
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_subject ON knowledge_point_ability(subject)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_updateTime ON knowledge_point_ability(updateTime)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_examFrequency ON knowledge_point_ability(examFrequency)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_point_ability_abilityScore ON knowledge_point_ability(abilityScore)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建local_models表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS local_models (
                        id TEXT PRIMARY KEY NOT NULL,
                        name TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        description TEXT NOT NULL,
                        modelSize TEXT NOT NULL,
                        modelType TEXT NOT NULL,
                        modelPath TEXT,
                        isDownloaded INTEGER NOT NULL DEFAULT 0,
                        isEnabled INTEGER NOT NULL DEFAULT 0,
                        downloadUrl TEXT NOT NULL,
                        mirrorSource TEXT NOT NULL,
                        ramRequirement INTEGER NOT NULL,
                        cpuRequirement INTEGER NOT NULL,
                        lastUsed INTEGER NOT NULL DEFAULT 0
                    )
                """)

                // 为system_config表添加localModelEnabled字段
                try {
                    database.execSQL("ALTER TABLE system_config ADD COLUMN localModelEnabled INTEGER NOT NULL DEFAULT 0")
                } catch (e: Exception) {
                    // 忽略字段已存在错误
                }

                // 插入预设模型数据
                insertPresetModels(database)
            }

            private fun insertPresetModels(database: SupportSQLiteDatabase) {
                // Qwen 0.6B
                database.execSQL("""
                    INSERT OR REPLACE INTO local_models (
                        id, name, displayName, description, modelSize, modelType, 
                        downloadUrl, mirrorSource, ramRequirement, cpuRequirement
                    ) VALUES (
                        'qwen-3.5-0.6b',
                        'Qwen3.5-0.6B-Instruct',
                        '通义千问轻量版',
                        '0.6B 参数，INT4 量化后约 500MB，任意手机流畅运行，中文语义理解同级顶尖',
                        '500MB',
                        'QWEN_0_6B',
                        'https://modelscope.cn/api/v1/models/Qwen/Qwen3.5-0.6B-Instruct/repo',
                        'MODEL_SCOPE',
                        1024,
                        2
                    )
                """)

                // MiniCPM 0.5B
                database.execSQL("""
                    INSERT OR REPLACE INTO local_models (
                        id, name, displayName, description, modelSize, modelType, 
                        downloadUrl, mirrorSource, ramRequirement, cpuRequirement
                    ) VALUES (
                        'minicpm-4.0-0.5b',
                        'MiniCPM4.0-0.5B',
                        '面壁智能轻量版',
                        '0.5B 参数，INT4 量化后约 450MB，极致轻量化，基准测试全面超越同级',
                        '450MB',
                        'MINICPM_0_5B',
                        'https://modelscope.cn/api/v1/models/OpenBMB/MiniCPM4.0-0.5B/repo',
                        'MODEL_SCOPE',
                        1024,
                        2
                    )
                """)

                // Gemma 4 E2B
                database.execSQL("""
                    INSERT OR REPLACE INTO local_models (
                        id, name, displayName, description, modelSize, modelType, 
                        downloadUrl, mirrorSource, ramRequirement, cpuRequirement
                    ) VALUES (
                        'gemma-4-e2b',
                        'Gemma 4-E2B',
                        'Gemma理科版',
                        '2B 参数，INT4 量化后约 1.5GB，理科/英文题目理解能力极强，幻觉率极低',
                        '1.5GB',
                        'GEMMA_4_E2B',
                        'https://modelscope.cn/api/v1/models/gemma/Gemma-4-E2B/repo',
                        'MODEL_SCOPE',
                        4096,
                        4
                    )
                """)

                // Qwen 3.5 2B
                database.execSQL("""
                    INSERT OR REPLACE INTO local_models (
                        id, name, displayName, description, modelSize, modelType, 
                        downloadUrl, mirrorSource, ramRequirement, cpuRequirement
                    ) VALUES (
                        'qwen-3.5-2b',
                        'Qwen3.5-2B-Instruct',
                        '通义千问教育版',
                        '2B 参数，INT4 量化后约 1.8GB，中文教育场景优化标杆，题目批改、正误判断首选',
                        '1.8GB',
                        'QWEN_3_5_2B',
                        'https://modelscope.cn/api/v1/models/Qwen/Qwen3.5-2B-Instruct/repo',
                        'MODEL_SCOPE',
                        4096,
                        4
                    )
                """)

                // MiniCPM 4.0 2B
                database.execSQL("""
                    INSERT OR REPLACE INTO local_models (
                        id, name, displayName, description, modelSize, modelType, 
                        downloadUrl, mirrorSource, ramRequirement, cpuRequirement
                    ) VALUES (
                        'minicpm-4.0-2b',
                        'MiniCPM4.0-2B',
                        '面壁智能均衡版',
                        '2B 参数，INT4 量化后约 1.7GB，自研推理框架，端侧速度快 5 倍，长文本理解能力突出',
                        '1.7GB',
                        'MINICPM_4_0_2B',
                        'https://modelscope.cn/api/v1/models/OpenBMB/MiniCPM4.0-2B/repo',
                        'MODEL_SCOPE',
                        4096,
                        4
                    )
                """)
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val isDebug = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
                
                try {
                    val builder = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        DATABASE_NAME
                    )
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28)
                    
                    // 仅在 Debug 模式下使用 fallbackToDestructiveMigration
                    if (isDebug) {
                        builder.fallbackToDestructiveMigration()
                    }
                    
                    val instance = builder.build()
                    INSTANCE = instance
                    instance
                } catch (e: Exception) {
                    // 如果迁移失败，删除数据库文件并重新创建（仅 Debug 模式）
                    android.util.Log.e("AppDatabase", "Migration failed, deleting database: ${e.message}")
                    if (isDebug) {
                        try {
                            context.deleteDatabase(DATABASE_NAME)
                            val instance = Room.databaseBuilder(
                                context.applicationContext,
                                AppDatabase::class.java,
                                DATABASE_NAME
                            )
                                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28)
                                .fallbackToDestructiveMigration()
                                .build()
                            INSTANCE = instance
                            instance
                        } catch (e2: Exception) {
                            android.util.Log.e("AppDatabase", "Failed to recreate database: ${e2.message}")
                            throw e2
                        }
                    } else {
                        // Release 模式下直接抛出异常，不自动删除数据
                        throw e
                    }
                }
            }
        }
    }
}