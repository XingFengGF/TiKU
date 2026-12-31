package com.example.gaokaoaiplanner.core.network

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 题库服务器客户端
 * 调用树莓派题库服务器的 REST API
 */
object TikuServerClient {

    private const val TAG = "TikuServerClient"
    private const val CONNECT_TIMEOUT = 15000  // 15秒
    private const val READ_TIMEOUT = 60000     // 60秒（上传可能较慢）

    /**
     * 获取服务器地址
     */
    private suspend fun getServerUrl(): String? {
        return withContext(Dispatchers.IO) {
            val config = GaokaoAIPlannerApp.instance
                .systemConfigRepository.getSystemConfigSync()
            config?.tikuServerUrl
        }
    }

    /**
     * 获取题库API Key
     */
    private suspend fun getTikuApiKey(): String? {
        return try {
            GaokaoAIPlannerApp.instance.systemConfigRepository
                .getSystemConfigSync()?.tikuApiKey
        } catch (e: Exception) {
            Log.e(TAG, "获取题库API Key失败: ${e.message}")
            null
        }
    }

    /**
     * 设置通用请求头（包含API Key）
     */
    private suspend fun setCommonHeaders(connection: HttpURLConnection) {
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Connection", "close")
        getTikuApiKey()?.takeIf { it.isNotBlank() }?.let {
            connection.setRequestProperty("X-API-Key", it)
        }
    }

    /**
     * 检查服务器是否可用
     */
    suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl()
            if (serverUrl.isNullOrEmpty()) {
                Log.e(TAG, "健康检查失败: 服务器地址未配置")
                return@withContext false
            }
            
            val healthUrl = "$serverUrl/api/v1/health"
            Log.d(TAG, "开始健康检查: $healthUrl")
            
            connection = URL(healthUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            setCommonHeaders(connection)
            
            val responseCode = connection.responseCode
            Log.d(TAG, "健康检查响应码: $responseCode")
            
            if (responseCode == 200) {
                val responseBody = connection.inputStream.bufferedReader().readText()
                Log.d(TAG, "健康检查成功: $responseBody")
                true
            } else {
                val errorBody = connection.errorStream?.bufferedReader()?.readText() ?: ""
                Log.e(TAG, "健康检查失败: HTTP $responseCode, $errorBody")
                false
            }
        } catch (e: java.net.ConnectException) {
            Log.e(TAG, "健康检查失败: 无法连接到服务器 - ${e.message}")
            Log.e(TAG, "请检查: 1)服务器是否启动 2)IP地址是否正确 3)防火墙是否阻止 4)手机和服务器是否在同一网络")
            false
        } catch (e: java.net.SocketTimeoutException) {
            Log.e(TAG, "健康检查失败: 连接超时 - ${e.message}")
            Log.e(TAG, "请检查: 1)服务器是否正常运行 2)网络是否畅通 3)服务器地址是否正确")
            false
        } catch (e: Exception) {
            Log.e(TAG, "健康检查失败: ${e.message}", e)
            false
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 上传图片到服务器进行AI识别（模式B：大模型识别）
     * 服务器会做区域裁切 + AI标注，返回题目列表
     *
     * @param imageBytes 图片字节数组
     * @param subject 科目（可选）
     * @param fileType 文件类型（mixed/image/pdf，默认mixed）
     * @return 上传任务ID
     */
    suspend fun uploadForRecognition(
        imageBytes: ByteArray,
        subject: String? = null,
        fileType: String = "mixed"
    ): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext null
            val boundary = "----Boundary${System.currentTimeMillis()}"
            val url = URL("$serverUrl/api/v1/upload")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.doOutput = true
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setCommonHeaders(connection)

            // 构建请求体
            val outputStream = connection.outputStream
            val writer = BufferedWriter(OutputStreamWriter(outputStream, "UTF-8"))

            // file_type 参数
            writer.write("--$boundary\r\n")
            writer.write("Content-Disposition: form-data; name=\"file_type\"\r\n\r\n")
            writer.write("$fileType\r\n")
            writer.flush()

            // subject 参数（如果有）
            if (subject != null) {
                writer.write("--$boundary\r\n")
                writer.write("Content-Disposition: form-data; name=\"subject\"\r\n\r\n")
                writer.write("$subject\r\n")
                writer.flush()
            }

            // 文件参数
            writer.write("--$boundary\r\n")
            writer.write("Content-Disposition: form-data; name=\"file\"; filename=\"exam.jpg\"\r\n")
            writer.write("Content-Type: image/jpeg\r\n\r\n")
            writer.flush()
            outputStream.write(imageBytes)
            outputStream.flush()

            // 结束
            writer.write("\r\n--$boundary--\r\n")
            writer.flush()
            writer.close()

            // 读取响应
            val responseCode = connection.responseCode
            val responseBody = if (responseCode == 200) {
                connection.inputStream.bufferedReader().readText()
            } else {
                connection.errorStream?.bufferedReader()?.readText() ?: ""
            }

            if (responseCode == 200) {
                val json = JSONObject(responseBody)
                json.getString("task_id")
            } else {
                Log.e(TAG, "上传失败: $responseCode $responseBody")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "上传异常: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 查询上传任务状态
     */
    suspend fun getUploadStatus(taskId: String): JSONObject? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext null
            val url = URL("$serverUrl/api/v1/upload/$taskId/status")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 10000
            connection.requestMethod = "GET"
            setCommonHeaders(connection)

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val body = connection.inputStream.bufferedReader().readText()
                JSONObject(body)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "查询状态失败: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 从服务器搜索题目
     *
     * @param subject 科目
     * @param knowledgePointId 知识点ID（可选）
     * @param questionType 题型（可选）
     * @param examSkill 考查技能（可选）
     * @param difficultyMin 最低难度（可选）
     * @param difficultyMax 最高难度（可选）
     * @param excludeUuids 排除的题目UUID列表（可选）
     * @param limit 最大返回数量
     * @return 题目列表 JSON
     */
    suspend fun searchQuestions(
        subject: String,
        knowledgePointId: Int? = null,
        questionType: String? = null,
        examSkill: String? = null,
        difficultyMin: Int? = null,
        difficultyMax: Int? = null,
        excludeUuids: List<String>? = null,
        limit: Int = 20
    ): JSONArray? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext null
            val params = mutableListOf("subject=$subject", "limit=$limit")
            knowledgePointId?.let { params.add("knowledge_point_id=$it") }
            questionType?.let { params.add("question_type=$it") }
            examSkill?.let { params.add("exam_skill=${URLEncoder.encode(it, "UTF-8")}") }
            difficultyMin?.let { params.add("difficulty_min=$it") }
            difficultyMax?.let { params.add("difficulty_max=$it") }
            excludeUuids?.let { params.add("exclude_uuids=${it.joinToString(",")}") }

            val queryString = params.joinToString("&")
            val url = URL("$serverUrl/api/v1/questions/search?$queryString")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.requestMethod = "GET"
            setCommonHeaders(connection)

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val body = connection.inputStream.bufferedReader().readText()
                val json = JSONObject(body)
                json.getJSONArray("questions")
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "搜索题目失败: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 智能组卷 - 根据规则从服务器获取题目
     *
     * @param subject 科目
     * @param rules 组卷规则列表
     * @param excludeUuids 排除的题目UUID
     * @param totalMax 最大题目数
     * @param useTemplate 是否使用服务器预置模板（当rules为空时）
     * @return 题目列表 JSON
     */
    suspend fun generateExam(
        subject: String,
        rules: List<ExamRule>,
        excludeUuids: List<String>? = null,
        totalMax: Int = 30,
        useTemplate: Boolean = false  // 新增参数
    ): JSONArray? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext null
            val url = URL("$serverUrl/api/v1/exams/generate")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.doOutput = true
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            setCommonHeaders(connection)

            val body = JSONObject().apply {
                put("subject", subject)
                put("rules", JSONArray().apply {
                    rules.forEach { rule ->
                        put(JSONObject().apply {
                            rule.knowledgePointId?.let { put("knowledge_point_id", it) }
                            rule.questionType?.let { put("question_type", it) }
                            rule.examSkill?.let { put("exam_skill", it) }
                            rule.difficultyMin?.let { put("difficulty_min", it) }
                            rule.difficultyMax?.let { put("difficulty_max", it) }
                            put("count", rule.count)
                        })
                    }
                })
                excludeUuids?.let { put("exclude_uuids", JSONArray(it)) }
                put("total_max", totalMax)
                put("use_template", useTemplate)  // 新增字段
            }

            val outputStream = connection.outputStream
            outputStream.write(body.toString().toByteArray())
            outputStream.flush()
            outputStream.close()

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val responseBody = connection.inputStream.bufferedReader().readText()
                val json = JSONObject(responseBody)
                json.getJSONArray("questions")
            } else {
                val errorBody = connection.errorStream?.bufferedReader()?.readText()
                Log.e(TAG, "组卷失败: $responseCode $errorBody")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "组卷异常: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 获取服务器上的题目图片（下载WebP并转为Bitmap）
     */
    suspend fun downloadQuestionImage(imageUrl: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            // imageUrl 可能是相对路径，需要拼接服务器地址
            val fullUrl = if (imageUrl.startsWith("http")) {
                imageUrl
            } else {
                "${getServerUrl()}$imageUrl"
            }
            val url = URL(fullUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 30000
            connection.requestMethod = "GET"
            setCommonHeaders(connection)

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val inputStream = connection.inputStream
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream.close()
                bitmap
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "下载图片失败: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 同步知识点到服务器
     */
    suspend fun syncKnowledgePoints(knowledgePointsJson: String): Boolean = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext false
            // 修复：api_router已有prefix="/api/v1"，这里只需要"/sync/knowledge_points"
            val url = URL("$serverUrl/api/v1/sync/knowledge_points")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.doOutput = true
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            setCommonHeaders(connection)

            val body = JSONObject().apply {
                put("knowledge_points", JSONArray(knowledgePointsJson))
            }

            val outputStream = connection.outputStream
            outputStream.write(body.toString().toByteArray())
            outputStream.flush()
            outputStream.close()

            val responseCode = connection.responseCode
            responseCode == 200
        } catch (e: Exception) {
            Log.e(TAG, "同步知识点失败: ${e.message}")
            false
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 获取复核队列
     */
    suspend fun getReviewQueue(page: Int = 1, pageSize: Int = 20): JSONObject? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext null
            val url = URL("$serverUrl/api/v1/review/queue?page=$page&page_size=$pageSize")
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 10000
            connection.requestMethod = "GET"
            setCommonHeaders(connection)

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val body = connection.inputStream.bufferedReader().readText()
                JSONObject(body)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "获取复核队列失败: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 提交复核结果
     * @param uuid 题目UUID
     * @param subject 科目
     * @param knowledgePointName 知识点名称
     * @param knowledgePointId 知识点ID（可选）
     * @param questionType 题型
     * @param difficulty 难度 (1-5)
     * @param answerUuid 答案UUID（可选，用于关联答案图片）
     * @return true=成功, false=失败
     */
    suspend fun resolveReview(
        uuid: String,
        subject: String,
        knowledgePointName: String,
        knowledgePointId: Int? = null,
        questionType: String,
        difficulty: Int,
        answerUuid: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val serverUrl = getServerUrl() ?: return@withContext false
            val url = URL("$serverUrl/api/v1/review/$uuid/resolve")

            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.connectTimeout = 10000
            connection.readTimeout = 30000
            connection.doOutput = true
            setCommonHeaders(connection)
            connection.setRequestProperty("Content-Type", "application/json")

            // 构建请求体
            val requestBody = JSONObject().apply {
                put("subject", subject)
                put("knowledge_point_name", knowledgePointName)
                knowledgePointId?.let { put("knowledge_point_id", it) }
                put("question_type", questionType)
                put("difficulty", difficulty)
                answerUuid?.let { put("answer_uuid", it) }
            }.toString()

            Log.d(TAG, "提交复核: uuid=$uuid, body=$requestBody")

            connection.outputStream.use { os ->
                os.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                Log.d(TAG, "复核提交成功: $uuid")
                true
            } else {
                val errorBody = connection.errorStream?.bufferedReader()?.readText() ?: ""
                Log.e(TAG, "复核提交失败: $responseCode $errorBody")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "复核提交异常: ${e.message}")
            false
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 组卷规则数据类
     */
    data class ExamRule(
        val knowledgePointId: Int? = null,
        val questionType: String? = null,
        val examSkill: String? = null,
        val difficultyMin: Int? = null,
        val difficultyMax: Int? = null,
        val count: Int = 5
    )
}
