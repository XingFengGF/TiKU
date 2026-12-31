package com.example.gaokaoaiplanner.utils

import android.view.View

/**
 * 防抖点击扩展函数
 * @param delayMs 防抖延迟时间（毫秒），默认500ms
 * @param onClick 点击回调
 */
fun View.setDebouncedClickListener(delayMs: Long = 500, onClick: (View) -> Unit) {
    var lastClickTime = 0L
    setOnClickListener { v ->
        val now = System.currentTimeMillis()
        if (now - lastClickTime >= delayMs) {
            lastClickTime = now
            onClick(v)
        }
    }
}
