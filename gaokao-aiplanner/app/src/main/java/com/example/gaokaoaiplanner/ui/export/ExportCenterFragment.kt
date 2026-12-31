package com.example.gaokaoaiplanner.ui.export

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.pdf.PlanPdfBuilder
import com.example.gaokaoaiplanner.core.pdf.PDFGenerator
import com.example.gaokaoaiplanner.core.pdf.StatsPdfBuilder
import com.example.gaokaoaiplanner.core.pdf.WrongQuestionPdfBuilder
import com.example.gaokaoaiplanner.databinding.FragmentExportCenterBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ExportCenterFragment : Fragment() {

    private var _binding: FragmentExportCenterBinding? = null
    private val binding get() = _binding!!

    private val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.CHINA)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(requireContext(), "需要存储权限才能保存文件", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExportCenterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnExportDailyPlan.setOnClickListener { exportDailyPlan() }
        binding.btnExportWeeklyPlan.setOnClickListener { exportWeeklyPlan() }
        binding.btnExportWrongBook.setOnClickListener { exportWrongBook() }
        binding.btnExportStatsReport.setOnClickListener { exportStatsReport() }
        binding.btnOpenFolder.setOnClickListener { openSaveFolder() }
    }

    private fun exportDailyPlan() {
        lifecycleScope.launch {
            binding.progressBar.visibility = View.VISIBLE
            try {
                val app = GaokaoAIPlannerApp.instance
                val startOfDay = com.example.gaokaoaiplanner.core.time.TimeManager.getStartOfDay()
                val tasks = app.learningTaskRepository.getTodayTasks(startOfDay)

                if (tasks.isEmpty()) {
                    Toast.makeText(requireContext(), "今日暂无任务", Toast.LENGTH_SHORT).show()
                    binding.progressBar.visibility = View.GONE
                    return@launch
                }

                val builder = PlanPdfBuilder(app.knowledgePointAbilityRepository)
                val document = withContext(Dispatchers.IO) { builder.generateDailyPlan(tasks) }
                val fileName = "今日计划_${dateFormat.format(Date())}.pdf"
                val file = createOutputFile(fileName)

                if (PDFGenerator.saveDocument(document, file)) {
                    shareFile(file)
                } else {
                    Toast.makeText(requireContext(), "生成失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "错误：${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun exportWeeklyPlan() {
        lifecycleScope.launch {
            binding.progressBar.visibility = View.VISIBLE
            try {
                val app = GaokaoAIPlannerApp.instance
                val now = System.currentTimeMillis()
                val weekAgo = now - 7 * 24 * 60 * 60 * 1000L
                val tasks = app.learningTaskRepository.getTasksSince(weekAgo)

                if (tasks.isEmpty()) {
                    Toast.makeText(requireContext(), "本周暂无任务", Toast.LENGTH_SHORT).show()
                    binding.progressBar.visibility = View.GONE
                    return@launch
                }

                val grouped = tasks.groupBy { task ->
                    val calendar = Calendar.getInstance()
                    calendar.timeInMillis = task.createTime
                    val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                    val dayNames = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
                    dayNames[dayOfWeek - 1]
                }

                val builder = PlanPdfBuilder(app.knowledgePointAbilityRepository)
                val document = withContext(Dispatchers.IO) { builder.generateWeeklyPlan(grouped) }
                val fileName = "本周计划_${dateFormat.format(Date())}.pdf"
                val file = createOutputFile(fileName)

                if (PDFGenerator.saveDocument(document, file)) {
                    shareFile(file)
                } else {
                    Toast.makeText(requireContext(), "生成失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "错误：${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun exportWrongBook() {
        lifecycleScope.launch {
            binding.progressBar.visibility = View.VISIBLE
            try {
                val app = GaokaoAIPlannerApp.instance
                val wrongs = app.wrongQuestionRepository.getAllWrongQuestionsSync()

                if (wrongs.isEmpty()) {
                    Toast.makeText(requireContext(), "暂无错题记录", Toast.LENGTH_SHORT).show()
                    binding.progressBar.visibility = View.GONE
                    return@launch
                }

                val builder = WrongQuestionPdfBuilder()
                val document = withContext(Dispatchers.IO) { builder.generateWrongQuestionBook(wrongs) }
                val fileName = "错题本_${dateFormat.format(Date())}.pdf"
                val file = createOutputFile(fileName)

                if (PDFGenerator.saveDocument(document, file)) {
                    shareFile(file)
                } else {
                    Toast.makeText(requireContext(), "生成失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "错误：${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun exportStatsReport() {
        lifecycleScope.launch {
            binding.progressBar.visibility = View.VISIBLE
            try {
                val app = GaokaoAIPlannerApp.instance
                val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()

                if (abilities.isEmpty()) {
                    Toast.makeText(requireContext(), "暂无能力数据", Toast.LENGTH_SHORT).show()
                    binding.progressBar.visibility = View.GONE
                    return@launch
                }

                val builder = StatsPdfBuilder()
                val document = withContext(Dispatchers.IO) { builder.generateStatsReport(abilities) }
                val fileName = "能力报告_${dateFormat.format(Date())}.pdf"
                val file = createOutputFile(fileName)

                if (PDFGenerator.saveDocument(document, file)) {
                    shareFile(file)
                } else {
                    Toast.makeText(requireContext(), "生成失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "错误：${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun createOutputFile(fileName: String): File {
        val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requireContext().getExternalFilesDir(null) ?: requireContext().filesDir
        } else {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            File(requireContext().getExternalFilesDir(null), "高考AI计划师").apply { mkdirs() }
        }
        return File(dir, fileName)
    }

    private fun shareFile(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            file
        )
        val shareIntent = android.content.Intent().apply {
            action = android.content.Intent.ACTION_SEND
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            type = "application/pdf"
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(android.content.Intent.createChooser(shareIntent, "分享或打印"))
    }

    private fun openSaveFolder() {
        Toast.makeText(requireContext(), "请在文件管理器中查看：/Android/data/.../files/", Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}