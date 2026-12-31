package com.example.gaokaoaiplanner.ui.tiku

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.collection.LruCache
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.network.TikuServerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 题库题目适配器
 * 展示从服务器获取的题目列表
 */
class TikuQuestionAdapter(
    private val scope: CoroutineScope  // 外部传入，由 Fragment/Activity 管理
) : RecyclerView.Adapter<TikuQuestionAdapter.ViewHolder>() {

    private val questions = mutableListOf<JSONObject>()
    // 记录每个 position 的图片加载 Job，用于滚动时取消
    private val imageLoadJobs = mutableMapOf<Int, Job>()
    
    // 【修复 A-3】图片内存缓存（最多缓存20张图片）
    private val imageCache = LruCache<String, Bitmap>(20)

    fun submitList(jsonArray: org.json.JSONArray) {
        questions.clear()
        imageLoadJobs.values.forEach { it.cancel() }
        imageLoadJobs.clear()
        for (i in 0 until jsonArray.length()) {
            questions.add(jsonArray.getJSONObject(i))
        }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tiku_question, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val question = questions[position]
        holder.tvQuestionNumber.text = "第${question.optInt("question_number", position + 1)}题"
        holder.tvKnowledgePoint.text = question.optString("knowledge_point_name", "未知知识点")
        holder.tvQuestionType.text = question.optString("question_type", "")
        holder.tvDifficulty.text = "难度: ${question.optInt("difficulty", 0)}"

        // 清除旧图片
        holder.ivQuestionImage.setImageBitmap(null)
        holder.ivQuestionImage.visibility = View.GONE

        // 取消该 position 之前的图片加载（防止错位）
        imageLoadJobs[position]?.cancel()

        // 加载题目图片
        val imageUrl = question.optString("question_image_url", "")
        if (imageUrl.isNotBlank()) {
            // 【修复 A-3】先检查缓存
            val cachedBitmap = imageCache.get(imageUrl)
            if (cachedBitmap != null) {
                holder.ivQuestionImage.setImageBitmap(cachedBitmap)
                holder.ivQuestionImage.visibility = View.VISIBLE
            } else {
                // 缓存未命中，从网络下载
                val job = scope.launch {
                    val bitmap = TikuServerClient.downloadQuestionImage(imageUrl)
                    bitmap?.let {
                        // 存入缓存
                        imageCache.put(imageUrl, it)
                        holder.ivQuestionImage.post {
                            // 检查 ViewHolder 是否仍然绑定到同一个 position
                            if (holder.bindingAdapterPosition == position) {
                                holder.ivQuestionImage.setImageBitmap(it)
                                holder.ivQuestionImage.visibility = View.VISIBLE
                            }
                        }
                    }
                }
                imageLoadJobs[position] = job
            }
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        // ViewHolder 被回收时取消图片加载
        val position = holder.bindingAdapterPosition
        imageLoadJobs[position]?.cancel()
        imageLoadJobs.remove(position)
        holder.ivQuestionImage.setImageBitmap(null)
    }

    override fun getItemCount() = questions.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvQuestionNumber: TextView = view.findViewById(R.id.tvQuestionNumber)
        val tvKnowledgePoint: TextView = view.findViewById(R.id.tvKnowledgePoint)
        val tvQuestionType: TextView = view.findViewById(R.id.tvQuestionType)
        val tvDifficulty: TextView = view.findViewById(R.id.tvDifficulty)
        val ivQuestionImage: ImageView = view.findViewById(R.id.ivQuestionImage)
    }
}
