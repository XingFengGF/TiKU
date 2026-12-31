package com.example.gaokaoaiplanner.ui.knowledge

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.databinding.FragmentKnowledgeTreeBinding
import kotlinx.coroutines.launch

class KnowledgeTreeFragment : Fragment() {
    private var _binding: FragmentKnowledgeTreeBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: KnowledgeTreeAdapter
    private val app get() = GaokaoAIPlannerApp.instance
    private var currentSubject: String = "全部学科"

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentKnowledgeTreeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupSubjectSpinner()
        loadData()
    }

    private fun setupRecyclerView() {
        adapter = KnowledgeTreeAdapter {
            // 点击叶子节点可查看详情或加入任务
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
    }

    private fun setupSubjectSpinner() {
        val subjects = resources.getStringArray(R.array.subject_array)
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerSubject.adapter = adapter

        binding.spinnerSubject.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                currentSubject = subjects[position]
                loadData()
            }

            override fun onNothingSelected(parent: AdapterView<*>) {
            }
        }
    }

    private fun loadData() {
        lifecycleScope.launch {
            val allPoints = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            val filteredPoints = if (currentSubject == "全部学科") {
                allPoints
            } else {
                allPoints.filter { it.subject == currentSubject }
            }
            val tree = buildTree(filteredPoints)
            adapter.submitList(tree)
        }
    }

    private fun buildTree(list: List<KnowledgePointAbility>): List<KnowledgePointAbility> {
        val map = list.associateBy { it.id }
        val roots = mutableListOf<KnowledgePointAbility>()
        list.forEach {
            if (it.parentId == null) {
                roots.add(it)
            } else {
                map[it.parentId]?.children?.add(it)
            }
        }
        return roots.sortedBy { it.sortOrder }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}