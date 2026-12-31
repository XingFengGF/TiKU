package com.example.gaokaoaiplanner.ui.exam

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.databinding.FragmentExamUploadBinding
import com.example.gaokaoaiplanner.model.ExamMode
import com.example.gaokaoaiplanner.model.ExamQuestionItem
import com.example.gaokaoaiplanner.core.ocr.ExamAnalyzer
import com.example.gaokaoaiplanner.core.ai.AIDispatcher
import com.example.gaokaoaiplanner.ui.adapter.ExamImagePreviewAdapter
import com.example.gaokaoaiplanner.utils.setDebouncedClickListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ExamUploadFragment : Fragment() {

    private var _binding: FragmentExamUploadBinding? = null
    private val binding: FragmentExamUploadBinding
        get() = _binding ?: throw IllegalStateException("Fragment view is destroyed")

    private inline fun <T> withBinding(block: FragmentExamUploadBinding.() -> T): T? {
        return _binding?.block()
    }

    private val app by lazy { requireActivity().application as GaokaoAIPlannerApp }

    // 试卷图片列表
    private val examImages = mutableListOf<Uri>()
    private lateinit var examAdapter: ExamImagePreviewAdapter

    // 答题卡图片列表
    private val answerImages = mutableListOf<Uri>()
    private lateinit var answerAdapter: ExamImagePreviewAdapter

    // 选项
    private var selectedSubject: String? = null
    private var examMode: ExamMode = ExamMode.HOMEWORK
    private var isBackgroundAnalysisEnabled: Boolean = false
    private var isConfirmModeEnabled: Boolean = true
    private var recognitionMode: String = "ocr"

    // ========== 后台排队分析 ==========
    private val analysisQueue = mutableListOf<PendingAnalysis>()
    private var isProcessingQueue = false

    data class PendingAnalysis(
        val examImages: List<Uri>,
        val answerImages: List<Uri>,
        val subject: String,
        val mode: ExamMode
    )

    // ========== 试卷图片选择 ==========
    private val examCameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            examTempUri?.let { uri ->
                examImages.add(uri)
                updateExamUI()
            }
        }
    }
    private var examTempUri: Uri? = null

    private val examGalleryLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        examImages.addAll(uris)
        updateExamUI()
        Toast.makeText(requireContext(), "已添加 ${uris.size} 张试卷图片", Toast.LENGTH_SHORT).show()
    }

    // ========== 答题卡图片选择 ==========
    private val answerCameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            answerTempUri?.let { uri ->
                answerImages.add(uri)
                updateAnswerUI()
            }
        }
    }
    private var answerTempUri: Uri? = null

    private val answerGalleryLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        answerImages.addAll(uris)
        updateAnswerUI()
        Toast.makeText(requireContext(), "已添加 ${uris.size} 张答题卡图片", Toast.LENGTH_SHORT).show()
    }

    // 权限请求
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchExamCamera()
        } else {
            Toast.makeText(requireContext(), "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExamUploadBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupAdapters()
        setupSubjectSpinner()
        setupButtons()
        setupSwitches()
        setupRecognitionMode()
        initUIState()
    }

    private fun initUIState() {
        withBinding {
            examMode = ExamMode.HOMEWORK
            cardAnswerSheet.visibility = View.GONE
            tvExamHint.text = "💡 请上传作业图片，系统将识别题目并分析"
            updateAnalyzeButton()
        }
    }

    private fun setupAdapters() {
        withBinding {
            // 试卷图片适配器
            examAdapter = ExamImagePreviewAdapter { position ->
                examImages.removeAt(position)
                updateExamUI()
            }
            rvExamImages.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            rvExamImages.adapter = examAdapter

            // 答题卡图片适配器
            answerAdapter = ExamImagePreviewAdapter { position ->
                answerImages.removeAt(position)
                updateAnswerUI()
            }
            rvAnswerImages.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            rvAnswerImages.adapter = answerAdapter
        }
    }

    private fun setupSubjectSpinner() {
        withBinding {
            val subjects = arrayOf("数学", "物理", "化学", "生物", "语文", "英语")
            val adapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spSubject.adapter = adapter
            spSubject.setSelection(0)
            selectedSubject = subjects[0]
            spSubject.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    selectedSubject = subjects[position]
                }
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {
                    selectedSubject = null
                }
            }
        }
    }

    private fun setupButtons() {
        withBinding {
            // 试卷按钮
            btnExamCamera.setOnClickListener {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchExamCamera()
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            btnExamGallery.setOnClickListener {
                examGalleryLauncher.launch("image/*")
            }

            btnExamClear.setOnClickListener {
                examImages.clear()
                updateExamUI()
            }

            // 答题卡按钮
            btnAnswerCamera.setOnClickListener {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchAnswerCamera()
                } else {
                    Toast.makeText(requireContext(), "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
                }
            }

            btnAnswerGallery.setOnClickListener {
                answerGalleryLauncher.launch("image/*")
            }

            btnAnswerClear.setOnClickListener {
                answerImages.clear()
                updateAnswerUI()
            }

            // 开始分析
            btnAnalyze.setDebouncedClickListener {
                startAnalysis()
            }

            // 返回
            btnBack.setOnClickListener {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    private fun setupSwitches() {
        withBinding {
            switchExamMode.setOnCheckedChangeListener { _, isChecked ->
                examMode = if (isChecked) ExamMode.EXAM else ExamMode.HOMEWORK
                cardAnswerSheet.visibility = if (isChecked) View.VISIBLE else View.GONE
                tvExamHint.text = if (isChecked) {
                    "💡 请先上传试卷图片，再上传答题卡图片，系统会自动匹配"
                } else {
                    "💡 请上传作业图片，系统将识别题目并分析"
                }
                updateAnalyzeButton()
            }

            switchBackgroundAnalysis.setOnCheckedChangeListener { _, isChecked ->
                isBackgroundAnalysisEnabled = isChecked
            }

            switchConfirmMode.setOnCheckedChangeListener { _, isChecked ->
                isConfirmModeEnabled = isChecked
            }
        }
    }

    private fun setupRecognitionMode() {
        lifecycleScope.launch {
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }
            recognitionMode = config?.recognitionMode ?: "ocr"
            withBinding {
                if (recognitionMode == "ai_direct") {
                    rbModeAiDirect.isChecked = true
                    tvModeHint.text = "💡 AI全模态模式：直接识别图片内容，智能分析"
                } else {
                    rbModeOcr.isChecked = true
                    tvModeHint.text = "💡 OCR模式：先提取文本，再进行分析"
                }
            }
        }

        withBinding {
            rgRecognitionMode.setOnCheckedChangeListener { _, checkedId ->
                when (checkedId) {
                    R.id.rbModeOcr -> {
                        recognitionMode = "ocr"
                        tvModeHint.text = "💡 OCR模式：先提取文本，再进行分析"
                        saveRecognitionMode("ocr")
                    }
                    R.id.rbModeAiDirect -> {
                        recognitionMode = "ai_direct"
                        tvModeHint.text = "💡 AI全模态模式：直接识别图片内容，智能分析"
                        saveRecognitionMode("ai_direct")
                    }
                }
            }
        }
    }

    private fun saveRecognitionMode(mode: String) {
        lifecycleScope.launch {
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }
            config?.let {
                app.systemConfigRepository.updateConfig(it.copy(recognitionMode = mode))
            }
        }
    }

    private fun launchExamCamera() {
        examTempUri = createTempImageUri("exam")
        examTempUri?.let { examCameraLauncher.launch(it) }
    }

    private fun launchAnswerCamera() {
        answerTempUri = createTempImageUri("answer")
        answerTempUri?.let { answerCameraLauncher.launch(it) }
    }

    private fun createTempImageUri(prefix: String): Uri {
        val tempFile = File(requireContext().cacheDir, "${prefix}_${System.currentTimeMillis()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            tempFile
        )
    }

    private fun updateExamUI() {
        examAdapter.submitList(examImages.toList())
        withBinding {
            tvExamCount.text = "已选 ${examImages.size} 张"
            btnExamClear.visibility = if (examImages.isNotEmpty()) View.VISIBLE else View.GONE
        }
        updateAnalyzeButton()
    }

    private fun updateAnswerUI() {
        answerAdapter.submitList(answerImages.toList())
        withBinding {
            tvAnswerCount.text = "已选 ${answerImages.size} 张"
            btnAnswerClear.visibility = if (answerImages.isNotEmpty()) View.VISIBLE else View.GONE
        }
        updateAnalyzeButton()
    }

    private fun updateUI() {
        updateExamUI()
        updateAnswerUI()
    }

    private fun updateAnalyzeButton() {
        val needsAnswerSheet = examMode == ExamMode.EXAM
        val hasAnswer = if (needsAnswerSheet) answerImages.isNotEmpty() else true
        withBinding {
            btnAnalyze.isEnabled = examImages.isNotEmpty() && hasAnswer

            val status = when {
                examImages.isEmpty() -> "请上传试卷图片"
                needsAnswerSheet && answerImages.isEmpty() -> "请上传答题卡图片"
                needsAnswerSheet -> "🚀 开始考试分析"
                else -> "🚀 开始作业分析"
            }
            btnAnalyze.text = status
        }
    }

    private fun startAnalysis() {
        val needsAnswerSheet = examMode == ExamMode.EXAM
        
        if (examImages.isEmpty()) {
            Toast.makeText(requireContext(), "请上传试卷图片", Toast.LENGTH_SHORT).show()
            return
        }
        if (needsAnswerSheet && answerImages.isEmpty()) {
            Toast.makeText(requireContext(), "请上传答题卡图片", Toast.LENGTH_SHORT).show()
            return
        }

        if (isBackgroundAnalysisEnabled) {
             // 后台模式：加入队列，立即返回
             val pending = PendingAnalysis(
                 examImages = examImages.toList(),
                 answerImages = answerImages.toList(),
                 subject = selectedSubject ?: "数学",
                 mode = examMode
             )
             analysisQueue.add(pending)

             // 清空当前图片
             examImages.clear()
             answerImages.clear()
             updateUI()

             // 显示提示
             Toast.makeText(requireContext(), "✅ 已加入队列，当前队列: ${analysisQueue.size} 个任务", Toast.LENGTH_SHORT).show()

             // 开始处理队列
             processQueue()
         } else {
             // 普通模式：立即分析
             lifecycleScope.launch {
                 performAnalysis()
             }
         }
    }

    private fun processQueue() {
        if (isProcessingQueue || analysisQueue.isEmpty()) return
        
        isProcessingQueue = true
        
        lifecycleScope.launch {
            while (analysisQueue.isNotEmpty()) {
                val pending = analysisQueue.removeAt(0)
                
                withBinding {
                    tvProgress.visibility = View.VISIBLE
                    tvProgress.text = "队列处理中 (${analysisQueue.size + 1}个任务)..."
                }
                
                try {
                    // 临时设置当前分析任务
                    val tempExamImages = pending.examImages.toMutableList()
                    val tempAnswerImages = pending.answerImages.toMutableList()
                    
                    // 分析
                    val questions = analyzeImages(tempExamImages, tempAnswerImages, pending.mode)
                    
                    if (questions.isNotEmpty()) {
                        withBinding {
                            tvProgress.text = "分析完成！跳转到确认页面..."
                        }
                        
                        // 导航到确认页面
                        navigateToConfirm(questions)
                        
                        // 清空队列，因为导航会离开页面
                        analysisQueue.clear()
                        break
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ExamUpload", "队列任务失败: ${e.message}", e)
                    withBinding {
                        Toast.makeText(requireContext(), "任务失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
                
                // 每处理完一个任务后短暂等待
                if (analysisQueue.isNotEmpty()) {
                    kotlinx.coroutines.delay(500)
                }
            }
            
            withBinding {
                tvProgress.visibility = View.GONE
                btnAnalyze.isEnabled = true
                btnAnalyze.text = "🚀 开始分析"
            }
            isProcessingQueue = false
        }
    }

    private suspend fun performAnalysis() {
        try {
            withBinding {
                btnAnalyze.isEnabled = false
                btnAnalyze.text = "分析中..."
                tvProgress.visibility = View.VISIBLE
            }

            val questions = analyzeImages(examImages, answerImages, examMode)

            if (questions.isEmpty()) {
                withBinding {
                    Toast.makeText(requireContext(), "❌ 未能识别到题目，请检查图片质量", Toast.LENGTH_LONG).show()
                    tvProgress.visibility = View.GONE
                }
                return
            }

            withBinding { tvProgress.text = "分析完成！" }
            navigateToConfirm(questions)

        } catch (e: Exception) {
            android.util.Log.e("ExamUpload", "分析失败: ${e.message}", e)
            withBinding {
                Toast.makeText(requireContext(), "分析失败: ${e.message}", Toast.LENGTH_SHORT).show()
                tvProgress.visibility = View.GONE
            }
        } finally {
            withBinding {
                btnAnalyze.isEnabled = true
                btnAnalyze.text = "🚀 开始分析"
            }
        }
    }

    private suspend fun analyzeImages(
        examImgList: List<Uri>,
        answerImgList: List<Uri>,
        mode: ExamMode
    ): List<ExamQuestionItem> {
        // 1. 识别试卷图片 → 得到题目列表
        withBinding { tvProgress.text = "正在识别试卷图片 (1/${examImgList.size})..." }
        val questions = analyzeExamImagesWithList(examImgList)

        if (questions.isEmpty()) {
            return emptyList()
        }

        // 2. 仅考试模式需要识别答题卡
        return if (mode == ExamMode.EXAM) {
            withBinding { tvProgress.text = "正在识别答题卡图片 (2/2)..." }
            val answers = analyzeAnswerImagesWithList(answerImgList)
            matchQuestionsAndAnswers(questions, answers)
        } else {
            questions
        }
    }

    private suspend fun analyzeExamImagesWithList(examImgList: List<Uri>): List<ExamQuestionItem> = withContext(Dispatchers.IO) {
        val allQuestions = mutableListOf<ExamQuestionItem>()

        for ((index, uri) in examImgList.withIndex()) {
            try {
                android.util.Log.d("ExamUpload", "开始识别试卷图片 ${index + 1}/${examImgList.size}")
                val base64 = uriToBase64(uri)
                val prompt = """请分析这张试卷图片，识别所有题目信息。

【重要】你必须严格按照以下JSON格式返回，不要有任何解释、分析或额外文字。只返回JSON数组！

JSON格式：
[
  {"questionNumber": "1", "questionType": "选择题", "studentAnswer": "B", "standardAnswer": "A", "knowledgePoint": "知识点", "difficulty": 2},
  {"questionNumber": "2", "questionType": "填空题", "studentAnswer": "3.14", "standardAnswer": "3.14", "knowledgePoint": "知识点", "difficulty": 3}
]

要求：
1. 识别每道题的题号（只写数字，如"1"、"2"）
2. 判断题目类型（选择题/填空题/解答题/判断题）
3. 识别学生手写的答案（studentAnswer）- 即使模糊也要尽量识别
4. 提取标准答案（如果有标注的话）
5. 标注考点/知识点
6. 评估难度（1-5，1最简单，5最难）

直接返回JSON数组，不要写任何其他内容！"""
                val response = AIDispatcher.callDirectAnalysis(base64, prompt)

                if (response.isNullOrEmpty()) {
                    android.util.Log.w("ExamUpload", "试卷图片 ${index + 1} 识别返回为空")
                    continue
                }

                android.util.Log.d("ExamUpload", "试卷图片 ${index + 1} 识别成功，响应长度: ${response.length}")
                val questions = ExamAnalyzer.parseExamResponse(response)
                if (questions.isNotEmpty()) {
                    val markedQuestions = questions.map { q: ExamQuestionItem -> q.copy(sourceImageIndex = index) }
                    allQuestions.addAll(markedQuestions)
                    android.util.Log.d("ExamUpload", "试卷图片 ${index + 1} 解析出 ${questions.size} 个题目")
                } else {
                    android.util.Log.w("ExamUpload", "试卷图片 ${index + 1} 解析题目为空，原始响应: ${response.take(500)}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ExamUpload", "识别试卷图片 ${index + 1} 失败: ${e.message}", e)
            }
        }

        val result = allQuestions.distinctBy { it.questionNumber }.toMutableList()
        android.util.Log.d("ExamUpload", "试卷识别完成，共 ${result.size} 个题目")
        result
    }

    private suspend fun analyzeAnswerImagesWithList(answerImgList: List<Uri>): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val answers = mutableListOf<Pair<String, String>>()

        for ((index, uri) in answerImgList.withIndex()) {
            try {
                val base64 = uriToBase64(uri)
                val answerResponse = recognizeAnswersOnAnswerSheet(base64)
                
                if (answerResponse.isNotEmpty()) {
                    val parsed = parseAnswerSheet(answerResponse)
                    answers.addAll(parsed)
                }
            } catch (e: Exception) {
                android.util.Log.e("ExamUpload", "识别答题卡图片 ${index + 1} 失败: ${e.message}")
            }
        }
        answers
    }

    private suspend fun recognizeAnswersOnAnswerSheet(base64: String): String = withContext(Dispatchers.IO) {
        val prompt = """请识别这张答题卡图片，提取学生填写的答案。

【重要】你必须严格按照以下JSON格式返回，不要有任何解释、分析或额外文字。只返回JSON数组！

JSON格式：
[
  {"questionNumber": "1", "studentAnswer": "A"},
  {"questionNumber": "2", "studentAnswer": "B"},
  {"questionNumber": "3", "studentAnswer": ""}
]

要求：
1. 题号只写数字（如："1"、"2"、"3"）
2. 选择题只需要返回选项字母（如：A, B, C, D）
3. 填空题和解答题返回实际填写的答案
4. 如果某题没有填写，studentAnswer 设为空字符串
5. 注意识别学生的手写答案，即使模糊也要尽量识别

直接返回JSON数组，不要写任何其他内容！"""

        AIDispatcher.callDirectAnalysis(base64, prompt)
    }

    private fun parseAnswerSheet(response: String): List<Pair<String, String>> {
        val answers = mutableListOf<Pair<String, String>>()
        try {
            val jsonArray = org.json.JSONArray(response)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val qNum = obj.optString("questionNumber", "").replace("第", "").replace("题", "")
                val answer = obj.optString("studentAnswer", "")
                if (qNum.isNotEmpty()) {
                    answers.add(qNum to answer)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ExamUpload", "解析答题卡失败: ${e.message}")
        }
        return answers
    }

    private fun matchQuestionsAndAnswers(
        questions: List<ExamQuestionItem>,
        answers: List<Pair<String, String>>
    ): List<ExamQuestionItem> {
        val answerMap = answers.toMap()
        return questions.map { question ->
            val qNum = question.questionNumber.replace("第", "").replace("题", "").trim()
            val studentAnswer = answerMap[qNum] ?: ""
            question.withStudentAnswer(studentAnswer)
        }
    }

    private fun navigateToConfirm(questions: List<ExamQuestionItem>) {
        val questionsArray = questions.toTypedArray()
        val imageUri = examImages.firstOrNull()?.toString() ?: ""
        val bundle = Bundle().apply {
            putString("imageUri", imageUri)
            putParcelableArray("questions", questionsArray)
            putString("subject", selectedSubject ?: "数学")
            putString("recognitionMode", recognitionMode)
        }
        findNavController().navigate(R.id.examConfirmFragment, bundle)
    }

    private suspend fun uriToBase64(uri: Uri): String = withContext(Dispatchers.IO) {
        val inputStream = requireContext().contentResolver.openInputStream(uri)
        val bytes = inputStream?.readBytes() ?: throw Exception("无法读取图片")
        inputStream.close()
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}