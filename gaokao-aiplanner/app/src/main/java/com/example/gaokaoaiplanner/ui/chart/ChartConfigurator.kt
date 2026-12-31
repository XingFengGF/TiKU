package com.example.gaokaoaiplanner.ui.chart

import android.content.Context
import android.graphics.Color
import com.github.mikephil.charting.charts.*
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.utils.ColorTemplate

/**
 * 图表配置工具类 - 统一MPAndroidChart的样式配置
 */
object ChartConfigurator {
    
    // iOS风格配色方案
    private val COLORS = listOf(
        Color.parseColor("#007AFF"),  // 蓝色
        Color.parseColor("#34C759"),  // 绿色
        Color.parseColor("#FF9500"),  // 橙色
        Color.parseColor("#FF3B30"),  // 红色
        Color.parseColor("#AF52DE"),  // 紫色
        Color.parseColor("#5AC8FA"),  // 浅蓝
        Color.parseColor("#FFCC00")   // 黄色
    )
    
    /**
     * 配置雷达图（学科能力对比）
     */
    fun setupRadarChart(chart: RadarChart, labels: List<String>, values: List<Float>) {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            
            // 关键：雷达图的标签是通过 xAxis 的 ValueFormatter 设置的
            // 但需要确保数据已经设置后再配置
            
            // 配置Y轴（径向轴）
            yAxis.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 5
                textSize = 11f
                textColor = Color.parseColor("#666666")
                setDrawLabels(true)
                // 网格线样式
                setDrawGridLines(true)
                gridColor = Color.parseColor("#E0E0E0")
                gridLineWidth = 0.5f
            }
            
            // 配置X轴（角度轴 - 显示学科名称）
            xAxis.apply {
                textSize = 13f
                textColor = Color.parseColor("#333333")
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                // 使用自定义格式化器显示学科名称和分数
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index >= 0 && index < labels.size) {
                            labels[index]
                        } else ""
                    }
                }
            }
            
            // 配置数据
            val entries = values.mapIndexed { index, value ->
                RadarEntry(value)
            }
            
            val dataSet = RadarDataSet(entries, "能力分").apply {
                color = COLORS[0]
                fillColor = COLORS[0]
                fillAlpha = 80
                lineWidth = 2.5f
                setDrawFilled(true)
                valueTextSize = 12f
                valueTextColor = COLORS[0]
                setDrawValues(true)  // 在顶点显示数值
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return "${value.toInt()}"
                    }
                }
                highlightLineWidth = 1.5f
            }
            
            data = RadarData(dataSet)
            
            // 配置图例
            legend.apply {
                isEnabled = true
                textSize = 12f
                textColor = Color.parseColor("#333333")
            }
            
            // 确保图表重新计算布局
            invalidate()
            
            animateXY(1000, 1000)
        }
    }
    
    /**
     * 配置折线图（能力趋势）
     */
    fun setupLineChart(chart: LineChart, dates: List<String>, scores: List<Float>, label: String = "能力分") {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            
            // 配置X轴
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                granularity = 1f
                labelCount = dates.size.coerceAtMost(7)
                textSize = 10f
                textColor = Color.parseColor("#666666")
                valueFormatter = IndexAxisValueFormatter(dates)
            }
            
            // 配置左Y轴
            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 5
                textSize = 10f
                textColor = Color.parseColor("#666666")
            }
            
            // 隐藏右Y轴
            axisRight.isEnabled = false
            
            // 配置图例
            legend.apply {
                isEnabled = true
                textSize = 12f
                textColor = Color.parseColor("#333333")
            }
            
            // 配置数据
            val entries = scores.mapIndexed { index, score ->
                Entry(index.toFloat(), score)
            }
            
            val dataSet = LineDataSet(entries, label).apply {
                color = COLORS[0]
                lineWidth = 2.5f
                setCircleColor(COLORS[0])
                circleRadius = 4f
                circleHoleRadius = 2f
                setDrawCircleHole(true)
                setDrawValues(false)
                mode = LineDataSet.Mode.CUBIC_BEZIER
                cubicIntensity = 0.2f
                setDrawFilled(true)
                fillColor = COLORS[0]
                fillAlpha = 50
            }
            
            data = LineData(dataSet)
            animateX(1000)
        }
    }
    
    /**
     * 配置柱状图（知识点掌握度排名）
     */
    fun setupBarChart(chart: BarChart, labels: List<String>, values: List<Float>, title: String = "掌握程度") {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            
            // 配置X轴
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                granularity = 1f
                labelCount = labels.size.coerceAtMost(10)
                textSize = 9f
                textColor = Color.parseColor("#666666")
                valueFormatter = IndexAxisValueFormatter(labels)
                setLabelRotationAngle(-45f)
            }
            
            // 配置左Y轴
            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 5
                textSize = 10f
                textColor = Color.parseColor("#666666")
            }
            
            // 隐藏右Y轴
            axisRight.isEnabled = false
            
            // 隐藏图例
            legend.isEnabled = false
            
            // 配置数据
            val entries = values.mapIndexed { index, value ->
                BarEntry(index.toFloat(), value)
            }
            
            val dataSet = BarDataSet(entries, title).apply {
                colors = COLORS
                valueTextSize = 9f
                valueTextColor = Color.WHITE
                setDrawValues(true)
            }
            
            data = BarData(dataSet).apply {
                barWidth = 0.6f
            }
            
            animateY(1000)
        }
    }
    
    /**
     * 配置饼图（学习时间分布）
     */
    fun setupPieChart(chart: PieChart, labels: List<String>, values: List<Float>) {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setUsePercentValues(true)
            setDrawHoleEnabled(true)
            holeRadius = 50f
            transparentCircleRadius = 55f
            setHoleColor(Color.WHITE)
            
            // 配置图例
            legend.apply {
                isEnabled = true
                textSize = 11f
                textColor = Color.parseColor("#333333")
                orientation = Legend.LegendOrientation.VERTICAL
                horizontalAlignment = Legend.LegendHorizontalAlignment.RIGHT
                verticalAlignment = Legend.LegendVerticalAlignment.CENTER
            }
            
            // 配置数据
            val entries = values.mapIndexed { index, value ->
                PieEntry(value, labels[index])
            }
            
            val dataSet = PieDataSet(entries, "").apply {
                colors = COLORS
                valueTextSize = 12f
                valueTextColor = Color.WHITE
                sliceSpace = 2f
                selectionShift = 5f
            }
            
            data = PieData(dataSet).apply {
                setValueFormatter(object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return String.format("%.1f%%", value)
                    }
                })
            }
            
            animateY(1000)
        }
    }
    
    /**
     * 生成渐变色
     */
    fun createGradientColors(baseColor: Int): List<Int> {
        return listOf(
            baseColor,
            Color.argb(150, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        )
    }
    
    /**
     * 配置散点图（知识点能力分布）
     */
    fun setupScatterChart(chart: ScatterChart, xValues: List<Float>, yValues: List<Float>, labels: List<String>) {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            
            // 配置X轴
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 6
                textSize = 11f
                textColor = Color.parseColor("#666666")
            }
            
            // 配置左Y轴
            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 6
                textSize = 11f
                textColor = Color.parseColor("#666666")
            }
            
            // 隐藏右Y轴
            axisRight.isEnabled = false
            
            // 配置图例
            legend.apply {
                isEnabled = true
                textSize = 12f
                textColor = Color.parseColor("#333333")
            }
            
            // 配置数据
            val entries = xValues.mapIndexed { index, x ->
                Entry(x, yValues[index])
            }
            
            val dataSet = ScatterDataSet(entries, "知识点能力分布").apply {
                color = COLORS[0]
                scatterShapeSize = 10f
                setDrawValues(false)
                // 添加点击事件提示
            }
            
            data = ScatterData(dataSet)
            
            // 添加标记说明
            description.text = "X轴: 能力分 | Y轴: 掌握概率"
            description.isEnabled = true
            description.textSize = 10f
            
            animateXY(1000, 1000)
        }
    }
    
    /**
     * 配置水平柱状图（知识点掌握度排名）
     */
    fun setupHorizontalBarChart(chart: HorizontalBarChart, labels: List<String>, values: List<Float>, title: String = "掌握程度") {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            
            // 配置Y轴（左侧显示标签）
            axisLeft.apply {
                typeface = android.graphics.Typeface.DEFAULT
                textSize = 9f
                textColor = Color.parseColor("#666666")
                valueFormatter = IndexAxisValueFormatter(labels)
                labelCount = labels.size.coerceAtMost(10)
                // 启用自动换行和截断
                setLabelCount(labels.size.coerceAtMost(10), true)
                granularity = 1f
            }
            
            // 配置X轴
            xAxis.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 5
                textSize = 10f
                textColor = Color.parseColor("#666666")
            }
            
            // 隐藏右Y轴
            axisRight.isEnabled = false
            
            // 隐藏图例
            legend.isEnabled = false
            
            // 配置数据 - 修复BarEntry参数顺序：(x, y) 而非 (y, x)
            val entries = values.mapIndexed { index, value ->
                BarEntry(index.toFloat(), value)  // x=index, y=value
            }
            
            val dataSet = BarDataSet(entries, title).apply {
                colors = COLORS
                valueTextSize = 10f
                valueTextColor = Color.DKGRAY
                setDrawValues(true)
            }
            
            data = BarData(dataSet).apply {
                barWidth = 0.7f
            }
            
            // 增加左边距，防止标签被截断
            setExtraOffsets(10f, 0f, 0f, 0f)
            
            animateX(1000)
        }
    }
    
    /**
     * 配置组合图（同时显示多种数据）
     */
    fun setupCombinedChart(chart: CombinedChart, dates: List<String>, lineValues: List<Float>, barValues: List<Float>) {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            
            // 配置X轴
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                granularity = 1f
                labelCount = dates.size.coerceAtMost(7)
                textSize = 10f
                textColor = Color.parseColor("#666666")
                valueFormatter = IndexAxisValueFormatter(dates)
            }
            
            // 配置左Y轴
            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                labelCount = 5
                textSize = 10f
                textColor = Color.parseColor("#666666")
            }
            
            // 隐藏右Y轴
            axisRight.isEnabled = false
            
            // 配置图例
            legend.apply {
                isEnabled = true
                textSize = 12f
                textColor = Color.parseColor("#333333")
            }
            
            // 配置折线数据
            val lineEntries = lineValues.mapIndexed { index, value ->
                Entry(index.toFloat(), value)
            }
            val lineDataSet = LineDataSet(lineEntries, "能力分").apply {
                color = COLORS[0]
                lineWidth = 2.5f
                setCircleColor(COLORS[0])
                circleRadius = 4f
                setDrawValues(false)
                mode = LineDataSet.Mode.CUBIC_BEZIER
            }
            
            // 配置柱状图数据
            val barEntries = barValues.mapIndexed { index, value ->
                BarEntry(index.toFloat(), value)
            }
            val barDataSet = BarDataSet(barEntries, "任务完成度").apply {
                color = COLORS[1]
                valueTextSize = 9f
                setDrawValues(false)
            }
            
            // 组合数据
            val data = CombinedData()
            data.setData(LineData(lineDataSet))
            data.setData(BarData(barDataSet))
            
            this.data = data
            animateXY(1000, 1000)
        }
    }
    
    /**
     * 配置热力图样式（用于知识点热力图）
     */
    fun setupHeatmapStyle(context: Context, values: List<Float>): List<Int> {
        val colors = mutableListOf<Int>()
        val maxValue = values.maxOrNull() ?: 100f
        val minValue = values.minOrNull() ?: 0f
        
        values.forEach { value ->
            val normalizedValue = (value - minValue) / (maxValue - minValue)
            val color = when {
                normalizedValue > 0.8 -> Color.parseColor("#FF3B30") // 红色
                normalizedValue > 0.6 -> Color.parseColor("#FF9500") // 橙色
                normalizedValue > 0.4 -> Color.parseColor("#FFCC00") // 黄色
                normalizedValue > 0.2 -> Color.parseColor("#34C759") // 绿色
                else -> Color.parseColor("#007AFF") // 蓝色
            }
            colors.add(color)
        }
        return colors
    }
}
