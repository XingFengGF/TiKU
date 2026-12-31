package com.example.gaokaoaiplanner.ui

import android.content.Intent
import android.os.Bundle
import android.transition.Fade
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.theme.ThemeManager
import com.example.gaokaoaiplanner.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isObservingWork = false  // 标记是否正在观察 Worker 状态

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 更新状态栏图标颜色
        ThemeManager(this).updateStatusBarIconsColor(window)

        // 立即设置导航（关键功能）
        setupNavigation()
        
        // 处理通知跳转（如果有）
        handleNotificationNavigation()
        
        // 延迟启动全局进度监听（非关键功能）
        window.decorView.postDelayed({
            startGlobalProgressObserver()
        }, 1000)
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationNavigation()
    }
    
    private fun handleNotificationNavigation() {
        val navigateTo = intent.getStringExtra("navigate_to")
        if (navigateTo == "wrong_list") {
            // 延迟执行，等待 NavHostFragment 初始化完成
            window.decorView.post {
                try {
                    val navHostFragment = supportFragmentManager
                        .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                    val navController = navHostFragment.navController
                    
                    // 导航到错题列表（不操作底部导航，因为错题不在底部导航中）
                    if (navController.currentDestination?.id != R.id.wrongQuestionListFragment) {
                        navController.navigate(R.id.wrongQuestionListFragment)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun setupNavigation() {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        // 自动绑定底部导航和 NavController
        binding.bottomNavigation.setupWithNavController(navController)
    }
    
    /**
     * 启动全局进度观察者
     */
    private fun startGlobalProgressObserver() {
        if (isObservingWork) return
        
        WorkManager.getInstance(this).getWorkInfosByTagLiveData("exam_analysis")
            .observe(this) { workInfos ->
                if (workInfos.isNullOrEmpty()) {
                    // 没有正在运行的任务，隐藏进度条
                    hideGlobalProgress()
                    return@observe
                }
                
                // 找到正在运行的任务
                val runningWork = workInfos.find { it.state == WorkInfo.State.RUNNING }
                val succeededWork = workInfos.find { it.state == WorkInfo.State.SUCCEEDED }
                
                if (runningWork != null) {
                    // 有任务正在运行，显示进度条
                    showGlobalProgress(runningWork)
                } else if (succeededWork != null) {
                    // 任务刚完成，延迟隐藏进度条
                    hideGlobalProgressDelayed()
                } else {
                    hideGlobalProgress()
                }
            }
        
        isObservingWork = true
    }
    
    /**
     * 显示全局进度条
     */
    private fun showGlobalProgress(workInfo: WorkInfo) {
        binding.globalProgressContainer.visibility = View.VISIBLE
        binding.tvProgressTitle.text = "正在后台分析试卷..."
        binding.tvProgressDetail.text = "处理中... (${workInfo.progress.getInt("current", 0)}/${workInfo.progress.getInt("total", 0)})"
        
        // 如果有进度信息，更新进度条
        val current = workInfo.progress.getInt("current", 0)
        val total = workInfo.progress.getInt("total", 1)
        if (total > 0) {
            binding.progressBarGlobal.isIndeterminate = false
            binding.progressBarGlobal.progress = (current * 100 / total)
        } else {
            binding.progressBarGlobal.isIndeterminate = true
        }
    }
    
    /**
     * 隐藏全局进度条
     */
    private fun hideGlobalProgress() {
        binding.globalProgressContainer.visibility = View.GONE
    }
    
    /**
     * 延迟隐藏进度条（给用户看到完成状态）
     */
    private fun hideGlobalProgressDelayed() {
        binding.tvProgressTitle.text = "✅ 分析完成！"
        binding.tvProgressDetail.text = "数据已保存，点击通知查看详情"
        binding.progressBarGlobal.isIndeterminate = false
        binding.progressBarGlobal.progress = 100
        
        // 2秒后隐藏
        window.decorView.postDelayed({
            hideGlobalProgress()
        }, 2000)
    }
}