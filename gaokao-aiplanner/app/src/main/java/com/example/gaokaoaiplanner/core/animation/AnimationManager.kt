package com.example.gaokaoaiplanner.core.animation

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import java.util.concurrent.ConcurrentHashMap

/**
 * 动画管理器，负责动画的创建、缓存和管理
 */
object AnimationManager {
    
    private val animationCache = ConcurrentHashMap<String, Animator>()
    private val runningAnimations = ConcurrentHashMap<View, MutableList<Animator>>()
    
    /**
     * 获取或创建缩放反馈动画
     */
    fun getScaleFeedbackAnimation(): AnimatorSet {
        val scaleUpX = ObjectAnimator.ofFloat(null, "scaleX", 1f, 1.05f, 1f)
        val scaleUpY = ObjectAnimator.ofFloat(null, "scaleY", 1f, 1.05f, 1f)
        
        val animatorSet = AnimatorSet()
        animatorSet.playTogether(scaleUpX, scaleUpY)
        animatorSet.duration = 300
        return animatorSet
    }
    
    /**
     * 获取或创建卡片加载动画
     */
    fun getCardLoadAnimation(): AnimatorSet {
        val fadeIn = ObjectAnimator.ofFloat(null, "alpha", 0f, 1f)
        val scaleX = ObjectAnimator.ofFloat(null, "scaleX", 0.9f, 1f)
        val scaleY = ObjectAnimator.ofFloat(null, "scaleY", 0.9f, 1f)
        
        val animatorSet = AnimatorSet()
        animatorSet.playTogether(fadeIn, scaleX, scaleY)
        animatorSet.duration = 300
        return animatorSet
    }
    
    /**
     * 获取或创建按下动画
     */
    fun getPressAnimation(): AnimatorSet {
        val scaleX = ObjectAnimator.ofFloat(null, "scaleX", 1f, 0.95f)
        val scaleY = ObjectAnimator.ofFloat(null, "scaleY", 1f, 0.95f)
        
        val animatorSet = AnimatorSet()
        animatorSet.playTogether(scaleX, scaleY)
        animatorSet.duration = 75
        return animatorSet
    }
    
    /**
     * 获取或创建释放动画
     */
    fun getReleaseAnimation(): AnimatorSet {
        val scaleX = ObjectAnimator.ofFloat(null, "scaleX", 0.95f, 1f)
        val scaleY = ObjectAnimator.ofFloat(null, "scaleY", 0.95f, 1f)
        
        val animatorSet = AnimatorSet()
        animatorSet.playTogether(scaleX, scaleY)
        animatorSet.duration = 75
        return animatorSet
    }
    
    /**
     * 执行动画并管理生命周期
     */
    fun runAnimation(view: View, animator: Animator) {
        // 取消之前的动画
        cancelAnimations(view)
        
        // 设置目标
        if (animator is AnimatorSet) {
            animator.childAnimations.forEach {
                if (it is ObjectAnimator) {
                    it.target = view
                }
            }
        } else if (animator is ObjectAnimator) {
            animator.target = view
        }
        
        // 记录运行中的动画
        val animations = runningAnimations.getOrPut(view) { mutableListOf() }
        animations.add(animator)
        
        // 动画结束时清理
        animator.addListener(object : Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {}
            override fun onAnimationEnd(animation: Animator) {
                animations.remove(animation)
                if (animations.isEmpty()) {
                    runningAnimations.remove(view)
                }
            }
            override fun onAnimationCancel(animation: Animator) {
                animations.remove(animation)
                if (animations.isEmpty()) {
                    runningAnimations.remove(view)
                }
            }
            override fun onAnimationRepeat(animation: Animator) {}
        })
        
        animator.start()
    }
    
    /**
     * 取消视图的所有动画
     */
    fun cancelAnimations(view: View) {
        runningAnimations[view]?.forEach { it.cancel() }
        runningAnimations.remove(view)
    }
    
    /**
     * 清理所有动画缓存
     */
    fun clearCache() {
        animationCache.clear()
        runningAnimations.forEach { (_, animations) ->
            animations.forEach { it.cancel() }
        }
        runningAnimations.clear()
    }
}