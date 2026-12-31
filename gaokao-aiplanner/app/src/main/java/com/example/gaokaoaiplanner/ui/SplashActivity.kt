package com.example.gaokaoaiplanner.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.example.gaokaoaiplanner.core.theme.ThemeManager
import com.example.gaokaoaiplanner.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private val splashRunnable = Runnable { 
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 更新状态栏图标颜色
        ThemeManager(this).updateStatusBarIconsColor(window)

        // 立即启动MainActivity，不设置固定延迟
        handler.postDelayed(splashRunnable, 500) // 只保留500ms的最小延迟，确保动画有足够时间显示
    }

    override fun onDestroy() {
        super.onDestroy()
        // 【修复】取消延迟任务，防止内存泄漏
        handler.removeCallbacks(splashRunnable)
    }
}