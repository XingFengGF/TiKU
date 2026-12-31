package com.example.gaokaoaiplanner.data.cache

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.*
import java.util.concurrent.TimeUnit

class StatisticsCache {
    
    private val cache = mutableMapOf<String, CacheEntry<Any>>()
    private val mutex = Mutex()
    private val DEFAULT_TTL = TimeUnit.MINUTES.toMillis(5)
    
    data class CacheEntry<T>(
        val value: T,
        val timestamp: Long,
        val ttl: Long
    )
    
    suspend fun <T> getOrCompute(key: String, compute: suspend () -> T, ttl: Long = DEFAULT_TTL): T {
        mutex.withLock {
            val now = System.currentTimeMillis()
            
            // 检查缓存是否有效
            @Suppress("UNCHECKED_CAST")
            val entry = cache[key] as? CacheEntry<T>
            if (entry != null && now - entry.timestamp < entry.ttl) {
                return entry.value
            }
            
            // 计算新值并缓存
            val value = compute()
            @Suppress("UNCHECKED_CAST")
            cache[key] = CacheEntry(value as Any, now, ttl)
            
            // 清理过期缓存
            cleanupExpired()
            
            return value
        }
    }
    
    suspend fun invalidate(key: String) {
        mutex.withLock {
            cache.remove(key)
        }
    }
    
    suspend fun invalidateAll() {
        mutex.withLock {
            cache.clear()
        }
    }
    
    private fun cleanupExpired() {
        val now = System.currentTimeMillis()
        cache.entries.removeIf { (_, entry) ->
            now - entry.timestamp >= entry.ttl
        }
    }
    
    companion object {
        @Volatile
        private var instance: StatisticsCache? = null
        
        fun getInstance(): StatisticsCache {
            return instance ?: synchronized(this) {
                instance ?: StatisticsCache().also { instance = it }
            }
        }
    }
}