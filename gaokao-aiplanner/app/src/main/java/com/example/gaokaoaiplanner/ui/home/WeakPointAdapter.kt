package com.example.gaokaoaiplanner.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility

class WeakPointAdapter(
    private val weakPoints: List<KnowledgePointAbility>
) : RecyclerView.Adapter<WeakPointAdapter.WeakPointViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WeakPointViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_weak_point, parent, false)
        return WeakPointViewHolder(view)
    }

    override fun onBindViewHolder(holder: WeakPointViewHolder, position: Int) {
        holder.bind(weakPoints[position])
    }

    override fun getItemCount(): Int = weakPoints.size

    inner class WeakPointViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSubject: TextView = itemView.findViewById(R.id.tv_subject)
        private val tvKnowledgePoint: TextView = itemView.findViewById(R.id.tv_knowledge_point)
        private val tvScore: TextView = itemView.findViewById(R.id.tv_score)
        private val progressAbility: ProgressBar = itemView.findViewById(R.id.progress_ability)

        fun bind(knowledgePoint: KnowledgePointAbility) {
            tvSubject.text = knowledgePoint.subject
            tvKnowledgePoint.text = knowledgePoint.knowledgePoint
            tvScore.text = "${knowledgePoint.abilityScore}分"
            progressAbility.progress = knowledgePoint.abilityScore
        }
    }
}
