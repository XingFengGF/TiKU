package com.example.gaokaoaiplanner.ui.plan

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.google.android.material.chip.Chip
import org.json.JSONObject

class TaskAdapter(
    private val context: Context,
    private val onTaskChecked: (LearningTask, Boolean) -> Unit,
    private val onTaskSkipped: (LearningTask) -> Unit,
    private val knowledgePointMap: Map<Long, Pair<String, String>> = emptyMap() // ID -> (学科, 知识点)
) : RecyclerView.Adapter<TaskAdapter.TaskViewHolder>() {

    private val differ = AsyncListDiffer(this, object : DiffUtil.ItemCallback<LearningTask>() {
        override fun areItemsTheSame(oldItem: LearningTask, newItem: LearningTask): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: LearningTask, newItem: LearningTask): Boolean {
            return oldItem == newItem
        }
    })

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.task_item, parent, false)
        return TaskViewHolder(view)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(differ.currentList[position])
    }

    override fun getItemCount(): Int = differ.currentList.size

    fun removeItem(position: Int) {
        if (position in 0 until differ.currentList.size) {
            val task = differ.currentList[position]
            val newList = differ.currentList.toMutableList()
            newList.removeAt(position)
            differ.submitList(newList)
            onTaskSkipped(task)
        }
    }

    fun updateTasks(newTasks: List<LearningTask>) {
        // 排序：未完成的任务在前，已完成的任务在后
        val sortedTasks = newTasks.sortedBy { 
            when (it.completionStatus) {
                LearningTask.CompletionStatus.COMPLETED -> 1
                else -> 0
            }
        }
        differ.submitList(sortedTasks)
    }

    fun completeTask(taskId: Long) {
        val newList = differ.currentList.toMutableList()
        val position = newList.indexOfFirst { it.id == taskId }
        if (position != -1) {
            val task = newList[position]
            // 创建新的任务对象，更新状态
            val updatedTask = task.copy(completionStatus = LearningTask.CompletionStatus.COMPLETED)
            newList[position] = updatedTask
            differ.submitList(newList)
        }
    }

    fun getTaskAt(position: Int): LearningTask = differ.currentList[position]

    inner class TaskViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cbTask: CheckBox = itemView.findViewById(R.id.cb_task)
        private val tvTaskType: TextView = itemView.findViewById(R.id.tv_task_type)
        private val chipHighFreq: Chip = itemView.findViewById(R.id.chip_high_freq)
        private val tvTaskDesc: TextView = itemView.findViewById(R.id.tv_task_desc)
        private val tvTaskQuestions: TextView = itemView.findViewById(R.id.tv_task_questions)
        private val tvTaskImprovement: TextView = itemView.findViewById(R.id.tv_task_improvement)
        private val tvEstimatedTime: TextView = itemView.findViewById(R.id.tv_estimated_time)
        private val taskContainer: ViewGroup = itemView as ViewGroup

        fun bind(task: LearningTask) {
            val isCompleted = task.completionStatus == LearningTask.CompletionStatus.COMPLETED
            
            val taskTypeName = when (task.taskType) {
                LearningTask.TaskType.REVIEW -> "复习"
                LearningTask.TaskType.PRACTICE -> "练习"
                LearningTask.TaskType.TEST -> "测试"
                LearningTask.TaskType.WEAKness_IMPROVEMENT -> "薄弱提升"
            }

            tvTaskType.text = taskTypeName
            
            // 显示学科和知识点名称
            val knowledgePointInfo = knowledgePointMap[task.knowledgePointId]
            if (knowledgePointInfo != null) {
                val (subject, knowledgePoint) = knowledgePointInfo
                tvTaskDesc.text = "$subject · $knowledgePoint"
            } else {
                tvTaskDesc.text = "知识点 #${task.knowledgePointId}"
            }
            
            tvTaskQuestions.text = "${task.recommendedQuestionCount}题"
            tvTaskImprovement.text = "预计+${task.expectedScoreImprovement}分"

            val estimatedMinutes = task.recommendedQuestionCount * 2
            tvEstimatedTime.text = "约${estimatedMinutes}分钟"

            val isExamClose = try {
                val feature = JSONObject(task.questionFeature)
                feature.optBoolean("isExamClose", false)
            } catch (e: Exception) {
                false
            }
            chipHighFreq.visibility = if (isExamClose) View.VISIBLE else View.GONE

            cbTask.isChecked = isCompleted
            cbTask.isEnabled = !isCompleted

            // 应用完成状态样式
            applyCompletionStyle(isCompleted)

            // 【修复】先移除旧监听器，防止RecyclerView复用时误触发
            cbTask.setOnCheckedChangeListener(null)
            cbTask.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked && !isCompleted) {
                    onTaskChecked(task, isChecked)
                }
            }
        }
        
        /**
         * 应用完成状态的样式（变灰、划线）
         */
        private fun applyCompletionStyle(isCompleted: Boolean) {
            val alpha = if (isCompleted) 0.5f else 1.0f
            taskContainer.alpha = alpha
            
            // 为所有TextView添加/移除删除线
            listOf(tvTaskType, tvTaskDesc, tvTaskQuestions, tvTaskImprovement, tvEstimatedTime).forEach { textView ->
                if (isCompleted) {
                    textView.paintFlags = textView.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                } else {
                    textView.paintFlags = textView.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv()
                }
            }
            
            // 禁用Chip
            chipHighFreq.isEnabled = !isCompleted
            chipHighFreq.alpha = if (isCompleted) 0.5f else 1.0f
        }
    }
}
