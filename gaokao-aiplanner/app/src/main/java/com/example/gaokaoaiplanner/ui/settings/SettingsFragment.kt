package com.example.gaokaoaiplanner.ui.settings

import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.ai.LocalModelManager
import com.example.gaokaoaiplanner.core.theme.ThemeManager
import com.example.gaokaoaiplanner.databinding.FragmentSettingsBinding
import com.example.gaokaoaiplanner.utils.setDebouncedClickListener
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }
    private val themeManager by lazy { ThemeManager(requireContext()) }
    private val localModelManager by lazy { LocalModelManager.getInstance() }
    private lateinit var localModelAdapter: LocalModelAdapter

    private var isPasswordVisible = false
    private var isAiSuggestionEnabled = true
    private var predictionMode = com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS
    private var targetScore = 650
    private var recognitionMode = "ocr"  // 默认为OCR模式

    private val providerOptions = listOf("智谱GLM", "百度文心", "阿里通义", "月之暗面", "小米MiMo", "自定义")

    private val textModelPresets = mapOf(
        "智谱GLM" to "GLM-4.6V-Flash",
        "百度文心" to "ERNIE-Bot-4.0",
        "阿里通义" to "qwen-max",
        "月之暗面" to "moonshot-v1",
        "小米MiMo" to "mimo-v2.5",
        "自定义" to ""
    )

    private val imageModelPresets = mapOf(
        "智谱GLM" to "glm-4v",  // 改用glm-4v，稳定性更好
        "百度文心" to "ernie-bot-4.0-vision",
        "阿里通义" to "qwen-vl-max",
        "月之暗面" to "moonshot-v1-vision",
        "小米MiMo" to "mimo-v2.5",
        "自定义" to ""
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 设置进入和退出动画
        enterTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_in)
        exitTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_out)
        reenterTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_in)
        returnTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_out)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupSpinners()
        setupListeners()
        setupLocalModels()
        loadExistingConfig()
    }

    private fun setupSpinners() {
        val providerAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, providerOptions)
        providerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerApiProvider.adapter = providerAdapter

        val modelAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, emptyList<String>())
        modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerTextModel.adapter = modelAdapter
        binding.spinnerImageModel.adapter = modelAdapter
    }

    private var routingMode = 0 // 0: 始终云端, 1: 优先本地, 2: 仅本地

    private fun setupListeners() {
        binding.switchAiSuggestion.setOnCheckedChangeListener { _, isChecked ->
            isAiSuggestionEnabled = isChecked
        }
        
        // 主题模式选择
        binding.radioGroupTheme.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radio_theme_system -> {
                    themeManager.setThemeMode(ThemeManager.ThemeMode.SYSTEM)
                }
                R.id.radio_theme_light -> {
                    themeManager.setThemeMode(ThemeManager.ThemeMode.LIGHT)
                }
                R.id.radio_theme_dark -> {
                    themeManager.setThemeMode(ThemeManager.ThemeMode.DARK)
                }
            }
        }
        
        // 预测模式选择
        binding.radioGroupPredictionMode.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radio_ai_analysis -> {
                    predictionMode = com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS
                    binding.layoutManualScore.visibility = android.view.View.GONE
                    binding.tvPredictionHint.text = "💡 AI将根据您的各科能力自动预测高考分数，并设定合理目标"
                }
                R.id.radio_manual_set -> {
                    predictionMode = com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.MANUAL_SET
                    binding.layoutManualScore.visibility = android.view.View.VISIBLE
                    binding.tvPredictionHint.text = "✏️ 请手动输入您的目标分数（300-750）"
                }
            }
        }
        
        // 路由模式选择
        binding.radioGroupRoutingMode.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radio_routing_cloud -> {
                    routingMode = 0
                }
                R.id.radio_routing_local -> {
                    routingMode = 1
                }
                R.id.radio_routing_local_only -> {
                    routingMode = 2
                }
            }
        }
        
        // 识别模式选择
        binding.radioGroupRecognitionMode.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radio_mode_ocr -> {
                    recognitionMode = "ocr"
                }
                R.id.radio_mode_ai_direct -> {
                    recognitionMode = "ai_direct"
                }
            }
        }
        
        // 目标分数输入验证
        binding.etTargetScore.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                validateAndSaveTargetScore()
            }
        }

        binding.spinnerApiProvider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selectedProvider = providerOptions[position]
                handleProviderChange(selectedProvider)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.btnSaveConfig.setDebouncedClickListener {
            saveConfiguration()
        }

        binding.btnTogglePassword.setOnClickListener {
            togglePasswordVisibility()
        }

        binding.btnTestConnection.setDebouncedClickListener {
            testTextModelConnection()
        }

        binding.btnTestVisionConnection.setDebouncedClickListener {
            testVisionModelConnection()
        }

        binding.btnFetchModels.setDebouncedClickListener {
            fetchAvailableModels()
        }
        
        // 批量修复科目分类
        binding.btnFixSubjects.setOnClickListener {
            fixAllSubjects()
        }

        // AI 分类测试工具
        binding.btnAiTest.setOnClickListener {
            findNavController().navigate(R.id.action_settings_to_ai_test)
        }

        // 题库服务器测试连接
        binding.btnTestTikuServer.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                if (!isAdded || _binding == null) return@launch
                binding.btnTestTikuServer.isEnabled = false
                binding.btnTestTikuServer.text = "连接中..."
                var url = binding.etTikuServerUrl.text.toString().trim()
                if (url.isBlank()) {
                    Toast.makeText(context, "请输入服务器地址", Toast.LENGTH_SHORT).show()
                } else {
                    // 【修复 A-5】URL格式校验，自动添加http://前缀
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        url = "http://$url"
                        binding.etTikuServerUrl.setText(url)
                    }
                    
                    // 临时保存地址用于测试
                    lifecycleScope.launch {
                        val config = app.systemConfigRepository.getSystemConfigSync()
                            ?: return@launch
                        app.systemConfigRepository.updateConfig(
                            config.copy(tikuServerUrl = url)
                        )
                        val ok = com.example.gaokaoaiplanner.core.network.TikuServerClient.checkHealth()
                        Toast.makeText(
                            context,
                            if (ok) "✅ 连接成功！" else "❌ 连接失败，请检查地址",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                binding.btnTestTikuServer.isEnabled = true
                binding.btnTestTikuServer.text = "测试连接"
            }
        }

        binding.spinnerTextModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val isCustom = binding.spinnerTextModel.selectedItem == "自定义"
                binding.etCustomTextModel.visibility = if (isCustom) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.spinnerImageModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val isCustom = binding.spinnerImageModel.selectedItem == "自定义"
                binding.etCustomImageModel.visibility = if (isCustom) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun handleProviderChange(provider: String) {
        binding.etCustomProvider.visibility = if (provider == "自定义") View.VISIBLE else View.GONE

        updateModelSpinner(binding.spinnerTextModel, textModelPresets[provider] ?: "")
        updateModelSpinner(binding.spinnerImageModel, imageModelPresets[provider] ?: "")

        binding.etCustomTextModel.visibility = if (provider == "自定义") View.VISIBLE else View.GONE
        binding.etCustomImageModel.visibility = if (provider == "自定义") View.VISIBLE else View.GONE
    }

    private fun updateModelSpinner(spinner: android.widget.Spinner, presetValue: String) {
        val items = if (presetValue.isNotEmpty()) {
            listOf(presetValue, "自定义")
        } else {
            listOf("自定义")
        }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, items)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(0)
    }

    private fun loadExistingConfig() {
        // 加载主题模式
        val currentThemeMode = themeManager.getCurrentThemeMode()
        when (currentThemeMode) {
            ThemeManager.ThemeMode.SYSTEM -> binding.radioThemeSystem.isChecked = true
            ThemeManager.ThemeMode.LIGHT -> binding.radioThemeLight.isChecked = true
            ThemeManager.ThemeMode.DARK -> binding.radioThemeDark.isChecked = true
        }
        
        viewLifecycleOwner.lifecycleScope.launch {
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }
            if (!isAdded || _binding == null) return@launch
            config?.let {
                isAiSuggestionEnabled = it.aiSuggestionEnabled
                binding.switchAiSuggestion.isChecked = isAiSuggestionEnabled

                // 加载本地模型设置
                val localModelEnabled = it.localModelEnabled
                binding.switchEnableLocalModel.isChecked = localModelEnabled
                binding.rvLocalModels.visibility = if (localModelEnabled) View.VISIBLE else View.GONE
                
                // 加载路由模式
                routingMode = if (it.localAIOnlyMode) 2 else if (localModelEnabled) 1 else 0
                when (routingMode) {
                    0 -> binding.radioRoutingCloud.isChecked = true
                    1 -> binding.radioRoutingLocal.isChecked = true
                    2 -> binding.radioRoutingLocalOnly.isChecked = true
                }
                
                // 加载预测模式
                predictionMode = it.scorePredictionMode
                when (predictionMode) {
                    com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS -> {
                        binding.radioAiAnalysis.isChecked = true
                        binding.layoutManualScore.visibility = android.view.View.GONE
                    }
                    com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.MANUAL_SET -> {
                        binding.radioManualSet.isChecked = true
                        binding.layoutManualScore.visibility = android.view.View.VISIBLE
                    }
                }
                
                // 加载目标分数
                targetScore = it.targetGaokaoScore
                binding.etTargetScore.setText(targetScore.toString())
                
                // 加载识别模式
                recognitionMode = it.recognitionMode ?: "ocr"
                when (recognitionMode) {
                    "ocr" -> binding.radioModeOcr.isChecked = true
                    "ai_direct" -> binding.radioModeAiDirect.isChecked = true
                }

                val provider = it.apiProvider ?: "智谱GLM"
                val providerIndex = providerOptions.indexOf(provider).takeIf { idx -> idx >= 0 } ?: 0
                binding.spinnerApiProvider.setSelection(providerIndex)

                handleProviderChange(provider)

                it.textModel?.let { model ->
                    if (textModelPresets[provider] != model) {
                        binding.etCustomTextModel.setText(model)
                        binding.etCustomTextModel.visibility = View.VISIBLE
                    }
                }

                it.imageModel?.let { model ->
                    if (imageModelPresets[provider] != model) {
                        binding.etCustomImageModel.setText(model)
                        binding.etCustomImageModel.visibility = View.VISIBLE
                    }
                }

                it.apiKey?.let { key ->
                    binding.etApiKey.setText(key)
                }

                // 加载 API Base URL
                it.apiBaseUrl?.let { url ->
                    binding.etApiBaseUrl.setText(url)
                }
                
                // 加载题库服务器地址
                it.tikuServerUrl?.let { url ->
                    binding.etTikuServerUrl.setText(url)
                }
            }
        }
    }

    private fun saveConfiguration() {
        val provider = if (binding.etCustomProvider.visibility == View.VISIBLE) {
            binding.etCustomProvider.text.toString().trim()
        } else {
            binding.spinnerApiProvider.selectedItem.toString()
        }

        val textModel = if (binding.etCustomTextModel.visibility == View.VISIBLE) {
            binding.etCustomTextModel.text.toString().trim()
        } else {
            binding.spinnerTextModel.selectedItem.toString()
        }

        val imageModel = if (binding.etCustomImageModel.visibility == View.VISIBLE) {
            binding.etCustomImageModel.text.toString().trim()
        } else {
            binding.spinnerImageModel.selectedItem.toString()
        }

        val apiKey = binding.etApiKey.text.toString().trim()
        val apiBaseUrl = binding.etApiBaseUrl.text.toString().trim()
        val tikuServerUrl = binding.etTikuServerUrl.text.toString().trim()

        if (provider.isEmpty() || textModel.isEmpty() || imageModel.isEmpty()) {
            Toast.makeText(requireContext(), "请完整填写API配置", Toast.LENGTH_SHORT).show()
            return
        }
        
        // 验证目标分数
        validateAndSaveTargetScore()

        viewLifecycleOwner.lifecycleScope.launch {
            if (!isAdded || _binding == null) return@launch
            app.systemConfigRepository.updateApiConfig(provider, textModel, imageModel, apiKey)
            app.systemConfigRepository.updateAiSuggestionEnabled(isAiSuggestionEnabled)
            // 保存 API Base URL
            if (apiBaseUrl.isNotEmpty()) {
                app.systemConfigRepository.updateApiBaseUrl(apiBaseUrl)
            }
            // 保存预测模式和目标分数
            app.systemConfigRepository.updateScorePredictionConfig(predictionMode, targetScore)
            // 保存本地模型启用状态
            val localModelEnabled = binding.switchEnableLocalModel.isChecked
            app.systemConfigRepository.updateLocalModelEnabled(localModelEnabled)
            // 保存路由模式
            val localAIOnlyMode = routingMode == 2
            app.systemConfigRepository.updateLocalAIOnlyMode(localAIOnlyMode)
            // 保存识别模式
            app.systemConfigRepository.updateRecognitionMode(recognitionMode)
            // 保存题库服务器地址
            if (tikuServerUrl.isNotEmpty()) {
                lifecycleScope.launch {
                    val config = withContext(Dispatchers.IO) {
                        app.systemConfigRepository.getSystemConfigSync()
                    }
                        ?: return@launch
                    app.systemConfigRepository.updateConfig(
                        config.copy(tikuServerUrl = tikuServerUrl)
                    )
                }
            }
            
            // 【修复】使科目权重缓存失效，确保使用最新配置
            com.example.gaokaoaiplanner.core.analyzer.IRTEbbinghausAnalyzer.invalidateSubjectWeightsCache()
            
            Toast.makeText(requireContext(), "配置已保存", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * 验证并保存目标分数
     */
    private fun validateAndSaveTargetScore() {
        val input = binding.etTargetScore.text.toString().trim()
        if (input.isNotEmpty()) {
            val score = input.toIntOrNull()
            if (score != null && score in 300..750) {
                targetScore = score
            } else {
                // 输入无效，恢复默认值
                targetScore = 650
                binding.etTargetScore.setText("650")
                Toast.makeText(requireContext(), "请输入300-750之间的有效分数", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun togglePasswordVisibility() {
        isPasswordVisible = !isPasswordVisible
        binding.etApiKey.transformationMethod = if (isPasswordVisible) {
            null
        } else {
            PasswordTransformationMethod.getInstance()
        }
        binding.btnTogglePassword.setImageResource(
            if (isPasswordVisible) R.drawable.ic_visibility_on else R.drawable.ic_visibility_off
        )
        binding.etApiKey.setSelection(binding.etApiKey.text.length)
    }

    private fun testTextModelConnection() {
        val apiKey = binding.etApiKey.text.toString().trim()
        val apiBaseUrl = binding.etApiBaseUrl.text.toString().trim()
        val provider = if (binding.etCustomProvider.visibility == View.VISIBLE) {
            binding.etCustomProvider.text.toString().trim()
        } else {
            binding.spinnerApiProvider.selectedItem.toString()
        }
        val textModel = if (binding.etCustomTextModel.visibility == View.VISIBLE) {
            binding.etCustomTextModel.text.toString().trim()
        } else {
            binding.spinnerTextModel.selectedItem.toString()
        }

        if (apiKey.isEmpty()) {
            Toast.makeText(requireContext(), "请先输入API密钥", Toast.LENGTH_SHORT).show()
            return
        }

        if (provider.isEmpty() || textModel.isEmpty()) {
            Toast.makeText(requireContext(), "请先选择API厂商和模型", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnTestConnection.isEnabled = false
        binding.btnTestConnection.text = "测试中..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = com.example.gaokaoaiplanner.core.ai.AIDispatcher.testConnection(
                    provider, apiKey, textModel, apiBaseUrl
                )
                
                activity?.runOnUiThread {
                    if (result.success) {
                        Toast.makeText(requireContext(), "✅ 对话模型连接成功！\n${result.message}", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(requireContext(), "❌ 对话模型连接失败：${result.message}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(requireContext(), "❌ 测试异常：${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                activity?.runOnUiThread {
                    binding.btnTestConnection.isEnabled = true
                    binding.btnTestConnection.text = "测试对话模型连接"
                }
            }
        }
    }

    private fun testVisionModelConnection() {
        val apiKey = binding.etApiKey.text.toString().trim()
        val apiBaseUrl = binding.etApiBaseUrl.text.toString().trim()
        val provider = if (binding.etCustomProvider.visibility == View.VISIBLE) {
            binding.etCustomProvider.text.toString().trim()
        } else {
            binding.spinnerApiProvider.selectedItem.toString()
        }
        val imageModel = if (binding.etCustomImageModel.visibility == View.VISIBLE) {
            binding.etCustomImageModel.text.toString().trim()
        } else {
            binding.spinnerImageModel.selectedItem.toString()
        }

        if (apiKey.isEmpty()) {
            Toast.makeText(requireContext(), "请先输入API密钥", Toast.LENGTH_SHORT).show()
            return
        }

        if (provider.isEmpty() || imageModel.isEmpty()) {
            Toast.makeText(requireContext(), "请先选择API厂商和图像模型", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnTestVisionConnection.isEnabled = false
        binding.btnTestVisionConnection.text = "测试中..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = com.example.gaokaoaiplanner.core.ai.AIDispatcher.testVisionConnection(
                    provider, apiKey, imageModel, apiBaseUrl
                )
                
                activity?.runOnUiThread {
                    if (result.success) {
                        Toast.makeText(requireContext(), "✅ 图像模型连接成功！\n${result.message}", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(requireContext(), "❌ 图像模型连接失败：${result.message}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(requireContext(), "❌ 测试异常：${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                activity?.runOnUiThread {
                    binding.btnTestVisionConnection.isEnabled = true
                    binding.btnTestVisionConnection.text = "测试图像模型连接"
                }
            }
        }
    }

    private fun fetchAvailableModels() {
        val apiKey = binding.etApiKey.text.toString().trim()
        val apiBaseUrl = binding.etApiBaseUrl.text.toString().trim()
        val provider = if (binding.etCustomProvider.visibility == View.VISIBLE) {
            binding.etCustomProvider.text.toString().trim()
        } else {
            binding.spinnerApiProvider.selectedItem.toString()
        }

        if (apiKey.isEmpty()) {
            Toast.makeText(requireContext(), "请先输入API密钥", Toast.LENGTH_SHORT).show()
            return
        }

        if (provider.isEmpty()) {
            Toast.makeText(requireContext(), "请先选择API厂商", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnFetchModels.isEnabled = false
        binding.btnFetchModels.text = "获取中..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val models = com.example.gaokaoaiplanner.core.ai.AIDispatcher.fetchAvailableModels(
                    provider, apiKey, apiBaseUrl
                )
                
                activity?.runOnUiThread {
                    if (models.isNotEmpty()) {
                        // 更新对话模型列表
                        val textAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, models)
                        textAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        binding.spinnerTextModel.adapter = textAdapter
                        
                        // 更新图像模型列表
                        val imageAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, models)
                        imageAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        binding.spinnerImageModel.adapter = imageAdapter
                        
                        Toast.makeText(requireContext(), "✅ 已获取 ${models.size} 个可用模型\n（如未从API获取，将使用预设模型）", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(requireContext(), "❌ 获取失败：${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                activity?.runOnUiThread {
                    binding.btnFetchModels.isEnabled = true
                    binding.btnFetchModels.text = "获取可用模型列表"
                }
            }
        }
    }

    private fun setupLocalModels() {
        // 获取设备内存信息
        val activityManager = requireContext().getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memInfo = android.app.ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalRamGB = (memInfo.totalMem / (1024 * 1024 * 1024)).toInt()
        
        // 推荐模型
        val recommendedModelId = com.example.gaokaoaiplanner.core.localai.LocalModelConfig.recommendForDevice(totalRamGB)
        val recommendationReason = com.example.gaokaoaiplanner.core.localai.LocalModelConfig.getRecommendationReason(recommendedModelId)
        
        // 显示推荐信息
        binding.tvModelRecommendation.text = "📱 根据您的设备（${totalRamGB} GB 内存），推荐使用 **${recommendedModelId}**"
        binding.tvRecommendationReason.text = recommendationReason
        binding.layoutModelRecommendation.visibility = android.view.View.VISIBLE

        localModelAdapter = LocalModelAdapter(
            recommendedModelId = recommendedModelId,
            totalRamGB = totalRamGB,
            onDownloadClick = { model ->
                downloadLocalModel(model)
            },
            onEnableClick = { model, enabled ->
                enableLocalModel(model, enabled)
            }
        )

        binding.rvLocalModels.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        binding.rvLocalModels.adapter = localModelAdapter

        binding.switchEnableLocalModel.setOnCheckedChangeListener { _, isChecked ->
            toggleLocalModels(isChecked)
            if (isChecked) {
                showFirstTimeLocalAIGuide()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            localModelManager.initialize()
            localModelManager.getAllModels().collect { models ->
                // 按推荐排序
                val sortedModels = com.example.gaokaoaiplanner.core.localai.LocalModelConfig.sortModelsByRecommendation(models, recommendedModelId)
                localModelAdapter.updateModels(sortedModels)
            }
        }
    }
    
    /**
     * 显示首次启用本地AI的引导
     */
    private fun showFirstTimeLocalAIGuide() {
        val sharedPreferences = requireContext().getSharedPreferences("gaokao_ai_planner", android.content.Context.MODE_PRIVATE)
        val hasShownGuide = sharedPreferences.getBoolean("local_ai_guide_shown", false)
        
        if (!hasShownGuide) {
            val builder = android.app.AlertDialog.Builder(requireContext())
            builder.setTitle("本地AI功能介绍")
            builder.setMessage("本地AI将下载约 500MB 模型文件，建议在WiFi下进行。\n\n下载后可在飞行模式等离线场景使用，完全免费，隐私安全。")
            builder.setPositiveButton("立即下载") { _, _ ->
                // 跳转到模型下载
                viewLifecycleOwner.lifecycleScope.launch {
                    val models = localModelManager.getAllModels().first()
                    val activityManager = requireContext().getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                    val memInfo = android.app.ActivityManager.MemoryInfo()
                    activityManager.getMemoryInfo(memInfo)
                    val totalRamGB = (memInfo.totalMem / (1024 * 1024 * 1024)).toInt()
                    val recommendedModelId = com.example.gaokaoaiplanner.core.localai.LocalModelConfig.recommendForDevice(totalRamGB)
                    val recommendedModel = models.find { model -> model.id == recommendedModelId }
                    if (recommendedModel != null) {
                        downloadLocalModel(recommendedModel)
                    }
                }
            }
            builder.setNegativeButton("稍后") { _, _ -> }
            builder.show()
            
            // 标记已显示
            sharedPreferences.edit().putBoolean("local_ai_guide_shown", true).apply()
        }
    }

    private fun toggleLocalModels(enabled: Boolean) {
        binding.rvLocalModels.visibility = if (enabled) View.VISIBLE else View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            localModelManager.enableLocalModel(enabled)
        }
    }

    private fun downloadLocalModel(model: com.example.gaokaoaiplanner.data.local.entity.LocalModel) {
        viewLifecycleOwner.lifecycleScope.launch {
            val success = localModelManager.downloadModel(model.id)
            if (success) {
                Toast.makeText(requireContext(), "模型下载成功", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "模型下载失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun enableLocalModel(model: com.example.gaokaoaiplanner.data.local.entity.LocalModel, enabled: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            localModelManager.enableModel(model.id, enabled)
            Toast.makeText(requireContext(), if (enabled) "已启用 ${model.displayName}" else "已禁用 ${model.displayName}", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * 批量修复所有数据的科目分类
     */
    private fun fixAllSubjects() {
        // 显示确认对话框
        val builder = android.app.AlertDialog.Builder(requireContext())
        builder.setTitle("🤖 AI 智能修复科目分类")
        builder.setMessage("将使用大语言模型重新分析所有错题和知识点的科目分类。\n\n• 只修正当前的科目为“其他”的数据\n• AI 会根据知识点内容智能判断学科\n• 修复过程需要联网，请耐心等待\n• 建议 WiFi 环境下进行\n\n是否继续？")
        
        builder.setPositiveButton("开始修复") { _, _ ->
            binding.btnFixSubjects.isEnabled = false
            binding.btnFixSubjects.text = "AI 分析中..."
            
            // 显示进度对话框
            val progressDialog = android.app.ProgressDialog(requireContext()).apply {
                setTitle("AI 正在分析...")
                setMessage("正在使用大模型智能判断每个知识点的学科归属\n这可能需要几分钟时间，请耐心等待")
                setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL)
                isIndeterminate = true
                setCancelable(false)
                show()
            }
            
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val result = com.example.gaokaoaiplanner.core.ai.SubjectFixer.fixAllSubjects()
                    val wrongQuestionFixed = result.first
                    val knowledgePointFixed = result.second
                    
                    progressDialog.dismiss()
                    
                    activity?.runOnUiThread {
                        val message = buildString {
                            appendLine("✅ AI 修复完成！")
                            appendLine("• 错题修复: $wrongQuestionFixed 个")
                            appendLine("• 知识点修复: $knowledgePointFixed 个")
                            appendLine("\n请重启应用以查看效果")
                        }
                        
                        android.app.AlertDialog.Builder(requireContext())
                            .setTitle("修复结果")
                            .setMessage(message)
                            .setPositiveButton("确定", null)
                            .show()
                        
                        binding.btnFixSubjects.isEnabled = true
                        binding.btnFixSubjects.text = "批量修复科目分类"
                    }
                } catch (e: Exception) {
                    progressDialog.dismiss()
                    
                    activity?.runOnUiThread {
                        Toast.makeText(requireContext(), "❌ 修复失败: ${e.message}", Toast.LENGTH_LONG).show()
                        binding.btnFixSubjects.isEnabled = true
                        binding.btnFixSubjects.text = "批量修复科目分类"
                    }
                }
            }
        }
        
        builder.setNegativeButton("取消", null)
        builder.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}