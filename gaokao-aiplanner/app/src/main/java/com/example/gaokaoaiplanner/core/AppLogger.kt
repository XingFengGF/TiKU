package com.example.gaokaoaiplanner.core

import android.util.Log

/**
 * 统一的日志管理工具
 * Release 模式下自动禁用详细日志，仅保留错误日志
 */
object AppLogger {
    
    private const val TAG_PREFIX = "GaokaoAI"
    
    // 是否启用调试日志（根据 BuildConfig.DEBUG 自动判断）
    private var isDebugMode: Boolean = true
    
    /**
     * 初始化日志模式
     * @param isDebug 是否为调试模式
     */
    fun init(isDebug: Boolean) {
        isDebugMode = isDebug
    }
    
    /**
     *  verbose 级别日志（仅在 Debug 模式输出）
     */
    fun v(tag: String, message: String) {
        if (isDebugMode) {
            Log.v("$TAG_PREFIX-$tag", message)
        }
    }
    
    /**
     * debug 级别日志（仅在 Debug 模式输出）
     */
    fun d(tag: String, message: String) {
        if (isDebugMode) {
            Log.d("$TAG_PREFIX-$tag", message)
        }
    }
    
    /**
     * info 级别日志（仅在 Debug 模式输出）
     */
    fun i(tag: String, message: String) {
        if (isDebugMode) {
            Log.i("$TAG_PREFIX-$tag", message)
        }
    }
    
    /**
     * warn 级别日志（始终输出）
     */
    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.w("$TAG_PREFIX-$tag", message, throwable)
        } else {
            Log.w("$TAG_PREFIX-$tag", message)
        }
    }
    
    /**
     * error 级别日志（始终输出）
     */
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e("$TAG_PREFIX-$tag", message, throwable)
        } else {
            Log.e("$TAG_PREFIX-$tag", message)
        }
    }
}
