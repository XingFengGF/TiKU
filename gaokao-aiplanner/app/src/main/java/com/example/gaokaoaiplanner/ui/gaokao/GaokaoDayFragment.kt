package com.example.gaokaoaiplanner.ui.gaokao

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.databinding.FragmentGaokaoDayBinding
import java.util.Date

class GaokaoDayFragment : Fragment() {

    private var _binding: FragmentGaokaoDayBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
    private var countdownRunnable: Runnable? = null
    private var countdownCallback: Choreographer.FrameCallback? = null
    private var lastCountdownUpdateTime = 0L
    private val COUNTDOWN_UPDATE_INTERVAL = 1000L // 1秒更新一次倒计时

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGaokaoDayBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        startCountdownTimer()
        updateExamInfo()
    }

    private fun startCountdownTimer() {
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        
        countdownCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (_binding == null) return
                
                val currentTime = System.currentTimeMillis()
                // 只在间隔时间到了且可见状态下更新
                if (isVisible && currentTime - lastCountdownUpdateTime >= COUNTDOWN_UPDATE_INTERVAL) {
                    updateCountdownDisplay()
                    lastCountdownUpdateTime = currentTime
                }
                
                // 继续注册下一帧回调
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        
        // 启动Choreographer回调
        Choreographer.getInstance().postFrameCallback(countdownCallback!!)
    }

    private fun updateCountdownDisplay() {
        val now = Date()
        val examStart = TimeManager.getGaokaoExamStartTimestamp()
        val diff = examStart - now.time

        if (diff <= 0) {
            binding.tvCountdownTime.text = "00:00:00"
            binding.tvCountdownStatus.text = "考试已开始"
            return
        }

        val secondsTotal = diff / 1000
        val hours = (secondsTotal % 86400) / 3600
        val minutes = (secondsTotal % 3600) / 60
        val seconds = secondsTotal % 60

        binding.tvCountdownTime.text = String.format("%02d:%02d:%02d", hours, minutes, seconds)
        binding.tvCountdownStatus.text = "距离考试开始"
    }

    private fun updateExamInfo() {
        val today = TimeManager.getTodayExamSubject()
        binding.tvExamInfo.text = "今天考试科目：$today"
    }

    override fun onPause() {
        super.onPause()
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            startCountdownTimer()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        countdownRunnable = null
        countdownCallback = null
        _binding = null
    }
}
