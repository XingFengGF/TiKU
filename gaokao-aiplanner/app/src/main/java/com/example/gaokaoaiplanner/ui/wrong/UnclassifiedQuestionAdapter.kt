package com.example.gaokaoaiplanner.ui.wrong

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion

class UnclassifiedQuestionAdapter(
    private val onItemClick: (WrongQuestion) -> Unit
) : ListAdapter<WrongQuestion, UnclassifiedQuestionAdapter.ViewHolder>(DiffCallback()) {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvExamPoint: TextView = view.findViewById(R.id.tv_exam_point)
        val tvErrorType: TextView = view.findViewById(R.id.tv_error_type)
        val tvErrorCount: TextView = view.findViewById(R.id.tv_error_count)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_unclassified_question, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val question = getItem(position)
        
        holder.tvExamPoint.text = question.examPoint
        
        val errorTypeText = when (question.errorType) {
            WrongQuestion.ErrorType.MISREAD -> "审题错误"
            WrongQuestion.ErrorType.CALCULATION_ERROR -> "计算错误"
            WrongQuestion.ErrorType.CONCEPT_CONFUSION -> "概念混淆"
            WrongQuestion.ErrorType.METHOD_WRONG -> "方法错误"
            WrongQuestion.ErrorType.OTHER -> "其他"
        }
        holder.tvErrorType.text = "错误类型: $errorTypeText"
        holder.tvErrorCount.text = "错误次数: ${question.errorCount}"

        holder.itemView.setOnClickListener {
            onItemClick(question)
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
