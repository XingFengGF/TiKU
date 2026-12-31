package com.example.gaokaoaiplanner.core.animation

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.util.Log
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * 动画性能监控器，用于监控动画执行时间和内存使用情况
 */
object AnimationPerformanceMonitor {
    
    private const val TAG = "AnimationPerformance"
    private val animationStartTimes = ConcurrentHashMap<Animator, Long>()
    private val animationMemoryUsages = ConcurrentHashMap<Animator, Long>()
    
    /**
     * 监控动画性能
     */
    fun monitor(animator: Animator, animationName: String) {
        val animatorRef = WeakReference(animator)
        
        // 记录开始时间和内存使用
        val startTime = System.currentTimeMillis()
        val startMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        
        animationStartTimes[animator] = startTime
        animationMemoryUsages[animator] = startMemory
        
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                val endTime = System.currentTimeMillis()
                val endMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
                
                val duration = endTime - (animationStartTimes[animation] ?: startTime)
                val memoryUsed = endMemory - (animationMemoryUsages[animation] ?: startMemory)
                
                // 清理记录
                animationStartTimes.remove(animation)
                animationMemoryUsages.remove(animation)
                
                // 输出性能数据
                Log.d(TAG, "$animationName - Duration: ${duration}ms, Memory Used: ${memoryUsed / 1024}KB")
                
                // 检测性能问题
                if (duration > 500) {
                    Log.w(TAG, "$animationName 执行时间过长: ${duration}ms")
                }
                
                if (memoryUsed > 1024 * 1024) { // 超过1MB
                    Log.w(TAG, "$animationName 内存使用过高: ${memoryUsed / (1024 * 1024)}MB")
                }
            }
            
            override fun onAnimationCancel(animation: Animator) {
                animationStartTimes.remove(animation)
                animationMemoryUsages.remove(animation)
            }
        })
    }
    
    /**
     * 获取当前内存使用情况
     */
    fun getCurrentMemoryUsage(): String {
        val totalMemory = Runtime.getRuntime().totalMemory()
        val freeMemory = Runtime.getRuntime().freeMemory()
        val usedMemory = totalMemory - freeMemory
        
        return "Memory: ${usedMemory / (1024 * 1024)}MB / ${totalMemory / (1024 * 1024)}MB"
    }
    
    /**
     * 清理所有监控数据
     */
    fun clear() {
        animationStartTimes.clear()
        animationMemoryUsages.clear()
    }
}