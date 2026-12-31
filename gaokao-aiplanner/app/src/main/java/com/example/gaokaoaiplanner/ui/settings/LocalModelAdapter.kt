package com.example.gaokaoaiplanner.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.data.local.entity.LocalModel

class LocalModelAdapter(
    private val recommendedModelId: String,
    private val totalRamGB: Int,
    private val onDownloadClick: (LocalModel) -> Unit,
    private val onEnableClick: (LocalModel, Boolean) -> Unit
) : RecyclerView.Adapter<LocalModelAdapter.ModelViewHolder>() {

    private var models: List<LocalModel> = emptyList()

    fun updateModels(newModels: List<LocalModel>) {
        this.models = newModels
        notifyDataSetChanged()
    }

    inner class ModelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvModelName: TextView = itemView.findViewById(R.id.tv_model_name)
        val tvModelSize: TextView = itemView.findViewById(R.id.tv_model_size)
        val tvModelDescription: TextView = itemView.findViewById(R.id.tv_model_description)
        val tvRamRequirement: TextView = itemView.findViewById(R.id.tv_ram_requirement)
        val tvCpuRequirement: TextView = itemView.findViewById(R.id.tv_cpu_requirement)
        val tvPerformanceRating: TextView = itemView.findViewById(R.id.tv_performance_rating)
        val tvDownloadProgress: TextView = itemView.findViewById(R.id.tv_download_progress)
        val btnDownloadEnable: Button = itemView.findViewById(R.id.btn_download_enable)
        val progressDownload: ProgressBar = itemView.findViewById(R.id.progress_download)

        fun bind(model: LocalModel) {
            // 显示模型名称，推荐模型高亮
            if (model.id == recommendedModelId) {
                tvModelName.text = "⭐ ${model.displayName} (推荐)"
                tvModelName.setTextColor(itemView.resources.getColor(R.color.primary))
            } else {
                tvModelName.text = model.displayName
                tvModelName.setTextColor(itemView.resources.getColor(R.color.text_primary))
            }
            
            tvModelSize.text = model.modelSize
            tvModelDescription.text = model.description
            tvRamRequirement.text = "需要 ${model.ramRequirement}MB RAM"
            tvCpuRequirement.text = "需要 ${model.cpuRequirement} 核CPU"
            
            // 显示性能评级
            val performanceRating = com.example.gaokaoaiplanner.core.localai.LocalModelConfig.getPerformanceRating(model, totalRamGB)
            tvPerformanceRating.text = "性能评级: $performanceRating"
            
            when (performanceRating) {
                "Excellent" -> tvPerformanceRating.setTextColor(android.graphics.Color.parseColor("#34C759")) // green
                "Good" -> tvPerformanceRating.setTextColor(android.graphics.Color.parseColor("#007AFF")) // blue
                "Fair" -> tvPerformanceRating.setTextColor(android.graphics.Color.parseColor("#FF9500")) // orange
                "Poor" -> tvPerformanceRating.setTextColor(android.graphics.Color.parseColor("#FF3B30")) // red
            }

            if (model.isDownloaded) {
                btnDownloadEnable.text = if (model.isEnabled) "已启用" else "启用"
                btnDownloadEnable.setOnClickListener {
                    onEnableClick(model, !model.isEnabled)
                }
                progressDownload.visibility = View.GONE
                tvDownloadProgress.visibility = View.GONE
            } else {
                btnDownloadEnable.text = "下载"
                btnDownloadEnable.setOnClickListener {
                    onDownloadClick(model)
                }
                progressDownload.visibility = View.GONE
                tvDownloadProgress.visibility = View.GONE
            }
        }
        
        /**
         * 更新下载进度
         */
        fun updateDownloadProgress(progress: Int, currentSize: Long, totalSize: Long) {
            progressDownload.visibility = View.VISIBLE
            tvDownloadProgress.visibility = View.VISIBLE
            progressDownload.progress = progress
            
            val currentMB = currentSize / (1024 * 1024)
            val totalMB = totalSize / (1024 * 1024)
            tvDownloadProgress.text = "${currentMB}MB / ${totalMB}MB"
        }
        
        /**
         * 隐藏下载进度
         */
        fun hideDownloadProgress() {
            progressDownload.visibility = View.GONE
            tvDownloadProgress.visibility = View.GONE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ModelViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_local_model,
            parent,
            false
        )
        return ModelViewHolder(view)
    }

    override fun onBindViewHolder(holder: ModelViewHolder, position: Int) {
        holder.bind(models[position])
    }

    override fun getItemCount(): Int = models.size
}
