package com.example.gaokaoaiplanner.ui.knowledge

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.databinding.ItemKnowledgeTreeNodeBinding

class KnowledgeTreeAdapter(private val onItemClick: (KnowledgePointAbility) -> Unit) : RecyclerView.Adapter<KnowledgeTreeAdapter.ViewHolder>() {
    
    private var items: List<KnowledgePointAbility> = emptyList()
    private val expandedItems = mutableSetOf<Long>()

    fun submitList(newItems: List<KnowledgePointAbility>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemKnowledgeTreeNodeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item)
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemKnowledgeTreeNodeBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: KnowledgePointAbility) {
            // 设置缩进
            binding.container.setPadding(item.level * 40, 8, 8, 8)
            
            // 设置知识点名称
            binding.tvKnowledgePoint.text = item.knowledgePoint
            
            // 设置能力分
            binding.tvAbilityScore.text = "能力分: ${item.abilityScore}"
            
            // 设置掌握度
            val masteryPercentage = (item.masteryProbability * 100).toInt()
            binding.tvMastery.text = "掌握度: ${masteryPercentage}%"
            
            // 设置重要性
            val importance = when {
                item.importanceFactor >= 0.8f -> "高"
                item.importanceFactor >= 0.5f -> "中"
                else -> "低"
            }
            binding.tvImportance.text = "重要性: ${importance}"
            
            // 显示/隐藏展开按钮
            if (item.children.isNotEmpty()) {
                binding.ivExpand.visibility = View.VISIBLE
                binding.ivExpand.setImageResource(
                    if (expandedItems.contains(item.id)) {
                        android.R.drawable.arrow_down_float
                    } else {
                        android.R.drawable.arrow_up_float
                    }
                )
            } else {
                binding.ivExpand.visibility = View.GONE
            }
            
            // 点击事件
            binding.root.setOnClickListener {
                if (item.children.isNotEmpty()) {
                    toggleExpanded(item.id)
                } else {
                    onItemClick(item)
                }
            }
        }
    }

    private fun toggleExpanded(itemId: Long) {
        if (expandedItems.contains(itemId)) {
            expandedItems.remove(itemId)
        } else {
            expandedItems.add(itemId)
        }
        notifyDataSetChanged()
    }
}