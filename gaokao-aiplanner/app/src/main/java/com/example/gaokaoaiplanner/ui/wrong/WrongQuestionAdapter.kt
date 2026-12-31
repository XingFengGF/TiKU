package com.example.gaokaoaiplanner.ui.wrong

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import com.example.gaokaoaiplanner.databinding.ItemWrongQuestionBinding

class WrongQuestionAdapter(
    private val onItemClick: (WrongQuestion) -> Unit
) : ListAdapter<WrongQuestion, WrongQuestionAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemWrongQuestionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemWrongQuestionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onItemClick(getItem(position))
                }
            }
        }

        fun bind(wrongQuestion: WrongQuestion) {
            binding.tvExamPoint.text = wrongQuestion.examPoint
            binding.tvErrorType.text = getErrorTypeText(wrongQuestion.errorType)
            binding.tvErrorCount.text = "错误${wrongQuestion.errorCount}次"
            binding.chipHighFreq.visibility = if (wrongQuestion.isHighFreq) {
                android.view.View.VISIBLE
            } else {
                android.view.View.GONE
            }
        }

        private fun getErrorTypeText(errorType: WrongQuestion.ErrorType): String {
            return when (errorType) {
                WrongQuestion.ErrorType.MISREAD -> "审题错误"
                WrongQuestion.ErrorType.CALCULATION_ERROR -> "计算错误"
                WrongQuestion.ErrorType.CONCEPT_CONFUSION -> "概念混淆"
                WrongQuestion.ErrorType.METHOD_WRONG -> "方法错误"
                WrongQuestion.ErrorType.OTHER -> "其他"
            }
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<WrongQuestion>() {
        override fun areItemsTheSame(oldItem: WrongQuestion, newItem: WrongQuestion): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: WrongQuestion, newItem: WrongQuestion): Boolean {
            return oldItem == newItem
        }
    }
}