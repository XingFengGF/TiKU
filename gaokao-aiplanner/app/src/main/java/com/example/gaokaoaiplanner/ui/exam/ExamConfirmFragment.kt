package com.example.gaokaoaiplanner.ui.exam

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.ocr.ExamAnalyzer
import com.example.gaokaoaiplanner.databinding.FragmentExamConfirmBinding
import kotlinx.coroutines.launch

class ExamConfirmFragment : Fragment() {

    private var _binding: FragmentExamConfirmBinding? = null
    private val binding get() = _binding!!
    
    private val args: ExamConfirmFragmentArgs by navArgs()
    private val app by lazy { GaokaoAIPlannerApp.instance }
    
    private lateinit var adapter: ExamQuestionAdapter
    private lateinit var imageUri: Uri

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExamConfirmBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        imageUri = Uri.parse(args.imageUri)
        
        setupRecyclerView()
        setupButtons()
    }

    private fun setupRecyclerView() {
        adapter = ExamQuestionAdapter(args.questions.toMutableList())
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
    }

    private fun setupButtons() {
        // 确认入库按钮
        binding.btnConfirm.setOnClickListener {
            val confirmedItems = adapter.getConfirmedItems()
            
            if (confirmedItems.isEmpty()) {
                Toast.makeText(requireContext(), "没有可提交的题目", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            // 显示加载状态
            binding.btnConfirm.isEnabled = false
            binding.progressBar.visibility = View.VISIBLE
            
            lifecycleScope.launch {
                try {
                    val result = ExamAnalyzer.commitConfirmedResults(imageUri, confirmedItems)
                    
                    Toast.makeText(
                        requireContext(),
                        "已入库 ${result.totalQuestions} 题，正确 ${result.correctCount} 题",
                        Toast.LENGTH_LONG
                    ).show()
                    
                    // 【修复】入库成功后直接返回首页，让用户看到更新后的数据
                    // 使用 popBackStack 到首页，清除中间的上传和确认页面
                    findNavController().popBackStack(
                        com.example.gaokaoaiplanner.R.id.homeFragment,
                        inclusive = false
                    )
                } catch (e: IndexOutOfBoundsException) {
                    android.util.Log.e("ExamConfirm", "入库数据异常", e)
                    Toast.makeText(
                        requireContext(),
                        "部分题目数据不完整，请重新拍照识别或跳过该题",
                        Toast.LENGTH_LONG
                    ).show()
                    
                    binding.btnConfirm.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                } catch (e: Exception) {
                    android.util.Log.e("ExamConfirm", "入库失败", e)
                    Toast.makeText(
                        requireContext(),
                        "入库失败，请稍后重试",
                        Toast.LENGTH_LONG
                    ).show()
                    
                    binding.btnConfirm.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
        
        // 取消按钮
        binding.btnCancel.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
