package com.example.gaokaoaiplanner.ui.exam

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.Switch
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.model.ExamQuestionItem

class ExamQuestionAdapter(
    private val items: MutableList<ExamQuestionItem>
) : RecyclerView.Adapter<ExamQuestionAdapter.QuestionViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QuestionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_exam_question, parent, false)
        return QuestionViewHolder(view)
    }

    override fun onBindViewHolder(holder: QuestionViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    fun getConfirmedItems(): List<ExamQuestionItem> = items.toList()

    inner class QuestionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvQuestionNumber: TextView = itemView.findViewById(R.id.tvQuestionNumber)
        private val tvKnowledgePoint: TextView = itemView.findViewById(R.id.tvKnowledgePoint)
        private val tvConfidence: TextView = itemView.findViewById(R.id.tvConfidence)
        private val tvUserAnswer: TextView = itemView.findViewById(R.id.tvUserAnswer)
        private val tvStandardAnswer: TextView = itemView.findViewById(R.id.tvStandardAnswer)
        private val tvAiJudgment: TextView = itemView.findViewById(R.id.tvAiJudgment)
        private val switchCorrect: Switch = itemView.findViewById(R.id.switchCorrect)

        private var onCheckedChangeListener: CompoundButton.OnCheckedChangeListener? = null

        fun bind(item: ExamQuestionItem) {
            // 移除旧的监听器，避免复用时的冲突
            switchCorrect.setOnCheckedChangeListener(null)
            
            tvQuestionNumber.text = "第 ${item.questionNumber} 题"
            tvKnowledgePoint.text = "知识点: ${item.knowledgePoint}"
            tvConfidence.text = "识别置信度: ${String.format("%.1f%%", item.confidence * 100)}"
            tvUserAnswer.text = "你的答案: ${item.userAnswer}"
            tvStandardAnswer.text = "标准答案: ${item.standardAnswer}"
            
            // 显示 AI 原始判断
            val aiText = if (item.aiJudgedCorrect) "✅ AI 判定：正确" else "❌ AI 判定：错误"
            tvAiJudgment.text = aiText
            tvAiJudgment.setTextColor(
                if (item.aiJudgedCorrect) 
                    itemView.resources.getColor(R.color.ios_success, null)
                else 
                    itemView.resources.getColor(R.color.ios_error, null)
            )
            
            // 设置 Switch 状态（用户确认后的正误）
            switchCorrect.isChecked = item.userConfirmedCorrect
            
            // 设置监听器
            switchCorrect.setOnCheckedChangeListener { _, isChecked ->
                item.userConfirmedCorrect = isChecked
            }
        }
    }
}
