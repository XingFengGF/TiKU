package com.example.gaokaoaiplanner.ui.stats

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.MockExamRecord
import com.example.gaokaoaiplanner.databinding.FragmentAddScoreBinding
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

class AddScoreFragment : Fragment() {

    private var _binding: FragmentAddScoreBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddScoreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupSpinner()
        setupDatePicker()
        setupButton()
    }

    private fun setupSpinner() {
        // 科目选项（完整的9科）
        val subjects = listOf("语文", "数学", "英语", "物理", "化学", "生物", "政治", "历史", "地理")
        val subjectAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
        subjectAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerSubject.adapter = subjectAdapter

        // 考试名称选项
        val examNames = listOf("一模", "二模", "三模", "月考", "周测", "其他")
        val examNameAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, examNames)
        examNameAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerExamName.adapter = examNameAdapter
    }

    private fun setupDatePicker() {
        binding.tvDate.text = getCurrentDate()
        binding.tvDate.setOnClickListener {
            showDatePicker()
        }
    }

    private fun setupButton() {
        binding.btnSave.setOnClickListener {
            saveScore()
        }

        binding.btnCancel.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    private fun saveScore() {
        val examName = binding.spinnerExamName.selectedItem.toString()
        val subject = binding.spinnerSubject.selectedItem.toString()
        val scoreStr = binding.etScore.text.toString()
        val totalScoreStr = binding.etTotalScore.text.toString()
        val rankStr = binding.etRank.text.toString()
        val totalRankStr = binding.etTotalRank.text.toString()

        if (scoreStr.isEmpty() || totalScoreStr.isEmpty()) {
            Toast.makeText(requireContext(), "请输入分数和总分", Toast.LENGTH_SHORT).show()
            return
        }

        val score = scoreStr.toFloatOrNull() ?: 0f
        val totalScore = totalScoreStr.toFloatOrNull() ?: 0f
        val rank = rankStr.toIntOrNull()
        val totalRank = totalRankStr.toIntOrNull()

        if (score > totalScore) {
            Toast.makeText(requireContext(), "分数不能超过总分", Toast.LENGTH_SHORT).show()
            return
        }

        val examDate = parseDate(binding.tvDate.text.toString())

        val record = MockExamRecord(
            examName = examName,
            examDate = examDate,
            subject = subject,
            score = score,
            totalScore = totalScore,
            rank = rank,
            totalRank = totalRank
        )

        lifecycleScope.launch {
            try {
                app.mockExamRecordRepository.insertRecord(record)
                Toast.makeText(requireContext(), "成绩已保存", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "保存失败: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun getCurrentDate(): String {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return "$year-$month-$day"
    }

    private fun parseDate(dateStr: String): Long {
        val parts = dateStr.split("-")
        if (parts.size != 3) return System.currentTimeMillis()

        val year = parts[0].toInt()
        val month = parts[1].toInt() - 1
        val day = parts[2].toInt()

        val calendar = Calendar.getInstance()
        calendar.set(year, month, day, 0, 0, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val datePickerDialog = android.app.DatePickerDialog(
            requireContext(),
            { _, selectedYear, selectedMonth, selectedDay ->
                binding.tvDate.text = "$selectedYear-${selectedMonth + 1}-$selectedDay"
            },
            year,
            month,
            day
        )
        datePickerDialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}