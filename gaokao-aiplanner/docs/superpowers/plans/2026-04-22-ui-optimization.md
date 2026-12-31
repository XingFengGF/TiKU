# 高考AI学习计划师 - UI优化实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 优化高考AI学习计划师应用的UI和动画，使其更优雅、美观、易用和高效。

**Architecture:** 采用现代Material Design 3设计语言，使用属性动画和Lottie实现流畅动画效果，优化布局结构和交互体验。

**Tech Stack:** Kotlin, Android SDK, Material Components, Lottie, ConstraintLayout

---

## 阶段一：基础优化

### Task 1: 更新颜色方案

**Files:**
- Modify: `app/src/main/res/values/colors.xml`

- [ ] **Step 1: Update color scheme**

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- 主色调 -->
    <color name="primary">#165DFF</color>
    <color name="primary_light">#4080FF</color>
    <color name="primary_dark">#0047CC</color>
    
    <!-- 辅助色 -->
    <color name="success">#36D399</color>
    <color name="warning">#FBBD23</color>
    <color name="error">#F87272</color>
    <color name="info">#6366F1</color>
    
    <!-- 中性色 -->
    <color name="background">#F9FAFB</color>
    <color name="card">#FFFFFF</color>
    <color name="text_primary">#1F2937</color>
    <color name="text_secondary">#6B7280</color>
    <color name="border">#E5E7EB</color>
    
    <!-- 原有颜色（保持兼容性） -->
    <color name="ios_background">#F9FAFB</color>
    <color name="ios_primary">#165DFF</color>
    <color name="ios_primary_light">#4080FF</color>
    <color name="ios_primary_dark">#0047CC</color>
    <color name="ios_success">#36D399</color>
    <color name="ios_warning">#FBBD23</color>
    <color name="ios_error">#F87272</color>
    
    <color name="white">#FFFFFF</color>
    <color name="black">#000000</color>
    
    <color name="text_primary">#1F2937</color>
    <color name="text_secondary">#6B7280</color>
    <color name="text_tertiary">#9CA3AF</color>
    
    <color name="background_page">#F9FAFB</color>
    <color name="background_card">#FFFFFF</color>
</resources>
```

- [ ] **Step 2: Update dark mode colors**

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ios_dark_background">#111827</color>
    <color name="ios_dark_secondary_background">#1F2937</color>
    <color name="ios_dark_tertiary_background">#374151</color>
    <color name="ios_dark_card">#1F2937</color>
    <color name="ios_dark_text_primary">#F9FAFB</color>
    <color name="ios_dark_text_secondary">#E5E7EB</color>
    <color name="ios_dark_text_tertiary">#9CA3AF</color>
</resources>
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/res/values/colors.xml app/src/main/res/values-night/colors.xml
git commit -m "feat: update color scheme for modern design"
```

### Task 2: 优化卡片设计

**Files:**
- Modify: `app/src/main/res/layout/fragment_home.xml`
- Create: `app/src/main/res/drawable/card_shadow.xml`

- [ ] **Step 1: Create card shadow drawable**

```xml
<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="rectangle">
            <solid android:color="#10000000" />
            <corners android:radius="16dp" />
        </shape>
    </item>
    <item android:top="1dp" android:left="1dp" android:right="1dp" android:bottom="2dp">
        <shape android:shape="rectangle">
            <solid android:color="#08000000" />
            <corners android:radius="15dp" />
        </shape>
    </item>
    <item android:top="2dp" android:left="2dp" android:right="2dp" android:bottom="4dp">
        <shape android:shape="rectangle">
            <solid android:color="#04000000" />
            <corners android:radius="14dp" />
        </shape>
    </item>
</layer-list>
```

- [ ] **Step 2: Update card views in home fragment**

```xml
<!-- 更新卡片样式 -->
<androidx.cardview.widget.CardView
    android:id="@+id/card_countdown"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginBottom="12dp"
    app:cardCornerRadius="16dp"
    app:cardElevation="4dp"
    app:cardBackgroundColor="@color/card"
    android:background="@drawable/card_shadow">
```

- [ ] **Step 3: Apply to all cards**

Update all CardView elements in the layout file with the new style.

- [ ] **Step 4: Commit changes**

```bash
git add app/src/main/res/drawable/card_shadow.xml app/src/main/res/layout/fragment_home.xml
git commit -m "feat: optimize card design with shadows and rounded corners"
```

### Task 3: 添加基本过渡动画

**Files:**
- Create: `app/src/main/res/animator/fade_in_up.xml`
- Create: `app/src/main/res/animator/fade_out_down.xml`

- [ ] **Step 1: Create fade in animation**

```xml
<?xml version="1.0" encoding="utf-8"?>
<set xmlns:android="http://schemas.android.com/apk/res/android"
    android:duration="300"
    android:interpolator="@android:anim/decelerate_interpolator">
    <alpha
        android:fromAlpha="0"
        android:toAlpha="1" />
    <translate
        android:fromYDelta="20"
        android:toYDelta="0"
        android:fromXDelta="0"
        android:toXDelta="0" />
    <scale
        android:fromXScale="0.95"
        android:toXScale="1"
        android:fromYScale="0.95"
        android:toYScale="1"
        android:pivotX="50%"
        android:pivotY="50%" />
</set>
```

- [ ] **Step 2: Create fade out animation**

```xml
<?xml version="1.0" encoding="utf-8"?>
<set xmlns:android="http://schemas.android.com/apk/res/android"
    android:duration="200"
    android:interpolator="@android:anim/accelerate_interpolator">
    <alpha
        android:fromAlpha="1"
        android:toAlpha="0" />
    <translate
        android:fromYDelta="0"
        android:toYDelta="20"
        android:fromXDelta="0"
        android:toXDelta="0" />
    <scale
        android:fromXScale="1"
        android:toXScale="0.95"
        android:fromYScale="1"
        android:toYScale="0.95"
        android:pivotX="50%"
        android:pivotY="50%" />
</set>
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/res/animator/fade_in_up.xml app/src/main/res/animator/fade_out_down.xml
git commit -m "feat: add basic transition animations"
```

## 阶段二：动画增强

### Task 4: 实现页面过渡动画

**Files:**
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/MainActivity.kt`

- [ ] **Step 1: Update MainActivity to use transitions**

```kotlin
class MainActivity : AppCompatActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        
        // 启用窗口内容过渡
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.requestFeature(Window.FEATURE_CONTENT_TRANSITIONS)
            window.enterTransition = Fade()
            window.exitTransition = Fade()
            window.sharedElementEnterTransition = ChangeBounds()
            window.sharedElementExitTransition = ChangeBounds()
        }
        
        // 其他初始化代码...
    }
    
    // 其他方法...
}
```

- [ ] **Step 2: Update fragment transitions**

```kotlin
// 在Fragment中添加
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        sharedElementEnterTransition = ChangeBounds().apply {
            duration = 300
        }
        enterTransition = Fade().apply {
            duration = 300
        }
    }
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/java/com/example/gaokaoaiplanner/ui/MainActivity.kt
git commit -m "feat: implement page transition animations"
```

### Task 5: 添加卡片动画

**Files:**
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

- [ ] **Step 1: Add card animation logic**

```kotlin
private fun animateCards() {
    val cards = listOf(
        binding.cardCountdown,
        binding.cardEnergy,
        binding.cardMotivation,
        binding.cardDiagnosis
    )
    
    cards.forEachIndexed { index, card ->
        card.alpha = 0f
        card.translationY = 20f
        card.scaleX = 0.95f
        card.scaleY = 0.95f
        
        card.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(300)
            .setStartDelay((index * 100).toLong())
            .setInterpolator(DecelerateInterpolator())
            .start()
    }
}

private fun setupCardClickListeners() {
    binding.cardCountdown.setOnClickListener {
        animateCardClick(it)
        // 其他点击逻辑...
    }
    
    binding.cardEnergy.setOnClickListener {
        animateCardClick(it)
        // 其他点击逻辑...
    }
    
    binding.cardMotivation.setOnClickListener {
        animateCardClick(it)
        // 其他点击逻辑...
    }
    
    binding.cardDiagnosis.setOnClickListener {
        animateCardClick(it)
        // 其他点击逻辑...
    }
}

private fun animateCardClick(view: View) {
    view.animate()
        .scaleX(0.95f)
        .scaleY(0.95f)
        .setDuration(100)
        .withEndAction {
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(100)
                .start()
        }
        .start()
}
```

- [ ] **Step 2: Call animation in onViewCreated**

```kotlin
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    // 其他初始化...
    animateCards()
    setupCardClickListeners()
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt
git commit -m "feat: add card animations"
```

### Task 6: 优化数据更新动画

**Files:**
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

- [ ] **Step 1: Add number animation utility**

```kotlin
private fun animateNumber(textView: TextView, from: Int, to: Int, duration: Long = 1000) {
    val animator = ValueAnimator.ofInt(from, to)
    animator.duration = duration
    animator.interpolator = AccelerateDecelerateInterpolator()
    animator.addUpdateListener { animation ->
        textView.text = animation.animatedValue.toString()
    }
    animator.start()
}

private fun animateProgress(progressBar: ProgressBar, from: Int, to: Int, duration: Long = 1000) {
    val animator = ValueAnimator.ofInt(from, to)
    animator.duration = duration
    animator.interpolator = AccelerateDecelerateInterpolator()
    animator.addUpdateListener { animation ->
        progressBar.progress = animation.animatedValue as Int
    }
    animator.start()
}
```

- [ ] **Step 2: Use animation in update methods**

```kotlin
private suspend fun loadEnergyData() {
    val currentEnergy = energyManager.getCurrentEnergy()
    val oldEnergy = binding.tvEnergyValue.text.toString().toIntOrNull() ?: 0
    animateNumber(binding.tvEnergyValue, oldEnergy, currentEnergy)
    animateProgress(binding.progressEnergy, binding.progressEnergy.progress, currentEnergy)
    binding.tvEnergyState.text = energyManager.getEnergyStateDescription(currentEnergy)
    
    if (currentEnergy >= 100) {
        binding.tvEnergyValue.setTextColor(resources.getColor(R.color.warning, null))
        Toast.makeText(requireContext(), "🎉 能量已满！今天状态极佳", Toast.LENGTH_SHORT).show()
    } else {
        val color = energyManager.getEnergyColor(currentEnergy)
        binding.tvEnergyValue.setTextColor(color)
    }
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt
git commit -m "feat: optimize data update animations"
```

## 阶段三：布局优化

### Task 7: 重构主页面布局

**Files:**
- Modify: `app/src/main/res/layout/fragment_home.xml`

- [ ] **Step 1: Update home fragment layout**

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:background="@color/background">

    <androidx.swiperefreshlayout.widget.SwipeRefreshLayout
        android:id="@+id/swipe_refresh"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

        <androidx.core.widget.NestedScrollView
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:fillViewport="true">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">

                <!-- 顶部卡片区域 -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:layout_marginBottom="12dp">

                    <!-- 倒计时卡片 -->
                    <androidx.cardview.widget.CardView
                        android:id="@+id/card_countdown"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:layout_marginEnd="8dp"
                        app:cardCornerRadius="16dp"
                        app:cardElevation="4dp"
                        app:cardBackgroundColor="@color/card"
                        android:background="@drawable/card_shadow">
                        <!-- 内容保持不变 -->
                    </androidx.cardview.widget.CardView>

                    <!-- 能量卡片 -->
                    <androidx.cardview.widget.CardView
                        android:id="@+id/card_energy"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:layout_marginStart="8dp"
                        app:cardCornerRadius="16dp"
                        app:cardElevation="4dp"
                        app:cardBackgroundColor="@color/card"
                        android:background="@drawable/card_shadow">
                        <!-- 内容保持不变 -->
                    </androidx.cardview.widget.CardView>

                </LinearLayout>

                <!-- 中部卡片区域 -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:layout_marginBottom="12dp">

                    <!-- 智能励志卡片 -->
                    <androidx.cardview.widget.CardView
                        android:id="@+id/card_motivation"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:layout_marginBottom="12dp"
                        app:cardCornerRadius="16dp"
                        app:cardElevation="4dp"
                        app:cardBackgroundColor="@color/primary_light"
                        android:background="@drawable/card_shadow">
                        <!-- 内容保持不变 -->
                    </androidx.cardview.widget.CardView>

                    <!-- 维度诊断卡片 -->
                    <androidx.cardview.widget.CardView
                        android:id="@+id/card_diagnosis"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:visibility="gone"
                        app:cardCornerRadius="16dp"
                        app:cardElevation="4dp"
                        app:cardBackgroundColor="@color/ios_warning_light"
                        android:background="@drawable/card_shadow">
                        <!-- 内容保持不变 -->
                    </androidx.cardview.widget.CardView>

                </LinearLayout>

                <!-- 任务列表区域 -->
                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="今日任务"
                    android:textSize="18sp"
                    android:textStyle="bold"
                    android:textColor="@color/text_primary"
                    android:layout_marginTop="8dp"
                    android:layout_marginBottom="8dp" />

                <androidx.recyclerview.widget.RecyclerView
                    android:id="@+id/today_tasks_recycler"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:nestedScrollingEnabled="false" />

                <TextView
                    android:id="@+id/tv_empty_task_hint"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="center"
                    android:padding="24dp"
                    android:text="上传试卷自动生成今日3个核心任务"
                    android:textColor="@color/text_tertiary"
                    android:textSize="14sp"
                    android:visibility="gone" />

                <!-- 弱项知识点区域 -->
                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="24dp"
                    android:text="弱项知识点"
                    android:textSize="14sp"
                    android:textColor="@color/text_tertiary"
                    android:layout_marginBottom="8dp"
                    android:layout_marginStart="4dp" />

                <androidx.recyclerview.widget.RecyclerView
                    android:id="@+id/weak_points_recycler"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:nestedScrollingEnabled="false" />

                <!-- 快捷操作区 -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:layout_marginTop="24dp"
                    android:layout_marginBottom="16dp"
                    android:gravity="center">

                    <Button
                        android:id="@+id/btn_upload_exam"
                        style="@style/Widget.Material3.Button.OutlinedButton"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="上传试卷"
                        android:textSize="14sp"
                        android:drawableTop="@android:drawable/ic_menu_camera"
                        android:drawablePadding="4dp"
                        android:layout_marginEnd="4dp" />

                    <Button
                        android:id="@+id/btn_wrong_questions"
                        style="@style/Widget.Material3.Button.OutlinedButton"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="错题本"
                        android:textSize="14sp"
                        android:drawableTop="@drawable/ic_book"
                        android:drawablePadding="4dp"
                        android:layout_marginStart="4dp"
                        android:layout_marginEnd="4dp" />

                    <Button
                        android:id="@+id/btn_export"
                        style="@style/Widget.Material3.Button.OutlinedButton"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="导出"
                        android:textSize="14sp"
                        android:drawableTop="@android:drawable/ic_menu_share"
                        android:drawablePadding="4dp"
                        android:layout_marginStart="4dp" />

                </LinearLayout>

                <!-- 能力分析报告入口 -->
                <androidx.cardview.widget.CardView
                    android:id="@+id/card_analysis"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginBottom="16dp"
                    android:clickable="true"
                    android:focusable="true"
                    android:foreground="?attr/selectableItemBackground"
                    app:cardCornerRadius="16dp"
                    app:cardElevation="4dp"
                    app:cardBackgroundColor="@color/primary_light"
                    android:background="@drawable/card_shadow">
                    <!-- 内容保持不变 -->
                </androidx.cardview.widget.CardView>

            </LinearLayout>
        </androidx.core.widget.NestedScrollView>
    </androidx.swiperefreshlayout.widget.SwipeRefreshLayout>

</LinearLayout>
```

- [ ] **Step 2: Commit changes**

```bash
git add app/src/main/res/layout/fragment_home.xml
git commit -m "feat: refactor home fragment layout"
```

### Task 8: 优化导航体验

**Files:**
- Modify: `app/src/main/res/navigation/nav_graph.xml`
- Modify: `app/src/main/res/menu/bottom_nav_menu.xml`

- [ ] **Step 1: Update bottom navigation menu**

```xml
<?xml version="1.0" encoding="utf-8"?>
<menu xmlns:android="http://schemas.android.com/apk/res/android">
    <item
        android:id="@+id/homeFragment"
        android:icon="@drawable/ic_home"
        android:title="首页"
        android:iconTint="@color/bottom_nav_item_color"
        android:titleCondensed="首页" />
    <item
        android:id="@+id/planFragment"
        android:icon="@drawable/ic_plan"
        android:title="计划"
        android:iconTint="@color/bottom_nav_item_color"
        android:titleCondensed="计划" />
    <item
        android:id="@+id/statsFragment"
        android:icon="@drawable/ic_stats"
        android:title="统计"
        android:iconTint="@color/bottom_nav_item_color"
        android:titleCondensed="统计" />
    <item
        android:id="@+id/settingsFragment"
        android:icon="@drawable/ic_settings"
        android:title="设置"
        android:iconTint="@color/bottom_nav_item_color"
        android:titleCondensed="设置" />
</menu>
```

- [ ] **Step 2: Update navigation graph**

```xml
<?xml version="1.0" encoding="utf-8"?>
<navigation xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:id="@+id/nav_graph"
    app:startDestination="@id/homeFragment">

    <fragment
        android:id="@+id/homeFragment"
        android:name="com.example.gaokaoaiplanner.ui.home.HomeFragment"
        android:label="首页"
        android:enterAnim="@animator/fade_in_up"
        android:exitAnim="@animator/fade_out_down" />

    <!-- 其他fragment配置保持不变，添加动画属性 -->
    <fragment
        android:id="@+id/planFragment"
        android:name="com.example.gaokaoaiplanner.ui.plan.PlanFragment"
        android:label="计划"
        android:enterAnim="@animator/fade_in_up"
        android:exitAnim="@animator/fade_out_down" />

    <!-- 其他fragment... -->
</navigation>
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/res/navigation/nav_graph.xml app/src/main/res/menu/bottom_nav_menu.xml
git commit -m "feat: optimize navigation experience"
```

## 阶段四：交互改进

### Task 9: 增强触摸反馈

**Files:**
- Modify: `app/src/main/res/layout/fragment_home.xml`
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

- [ ] **Step 1: Update button styles**

```xml
<Button
    android:id="@+id/btn_reduce_load"
    android:layout_width="wrap_content"
    android:layout_height="36dp"
    android:text="一键减负"
    android:textSize="12sp"
    android:paddingStart="12dp"
    android:paddingEnd="12dp"
    android:backgroundTint="@color/primary_light"
    android:textColor="@color/white"
    app:cornerRadius="18dp"
    android:foreground="?attr/selectableItemBackgroundBorderless" />
```

- [ ] **Step 2: Add ripple effects**

```kotlin
private fun setupRippleEffects() {
    // 为卡片添加触摸反馈
    binding.cardCountdown.apply {
        isClickable = true
        isFocusable = true
        foreground = ContextCompat.getDrawable(requireContext(), R.attr.selectableItemBackground)
    }
    
    binding.cardEnergy.apply {
        isClickable = true
        isFocusable = true
        foreground = ContextCompat.getDrawable(requireContext(), R.attr.selectableItemBackground)
    }
    
    binding.cardMotivation.apply {
        isClickable = true
        isFocusable = true
        foreground = ContextCompat.getDrawable(requireContext(), R.attr.selectableItemBackground)
    }
    
    binding.cardDiagnosis.apply {
        isClickable = true
        isFocusable = true
        foreground = ContextCompat.getDrawable(requireContext(), R.attr.selectableItemBackground)
    }
}
```

- [ ] **Step 3: Call setupRippleEffects in onViewCreated**

```kotlin
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    // 其他初始化...
    setupRippleEffects()
}
```

- [ ] **Step 4: Commit changes**

```bash
git add app/src/main/res/layout/fragment_home.xml app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt
git commit -m "feat: enhance touch feedback"
```

### Task 10: 添加微交互

**Files:**
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`
- Create: `app/src/main/res/animator/pull_refresh.xml`

- [ ] **Step 1: Create pull refresh animation**

```xml
<?xml version="1.0" encoding="utf-8"?>
<set xmlns:android="http://schemas.android.com/apk/res/android"
    android:duration="500"
    android:interpolator="@android:anim/linear_interpolator">
    <rotate
        android:fromDegrees="0"
        android:toDegrees="360"
        android:pivotX="50%"
        android:pivotY="50%" />
</set>
```

- [ ] **Step 2: Add pull refresh listener**

```kotlin
private fun setupPullRefresh() {
    binding.swipeRefresh.setOnRefreshListener {
        // 添加自定义刷新动画
        val refreshIcon = binding.swipeRefresh.findViewById<View>(androidx.swiperefreshlayout.R.id.swipe_refresh_indicator)
        refreshIcon.animate()
            .rotation(360f)
            .setDuration(500)
            .start()
        
        // 模拟刷新操作
        Handler(Looper.getMainLooper()).postDelayed({
            loadData()
            binding.swipeRefresh.isRefreshing = false
        }, 1000)
    }
    
    // 设置刷新颜色
    binding.swipeRefresh.setColorSchemeColors(
        resources.getColor(R.color.primary, null),
        resources.getColor(R.color.success, null),
        resources.getColor(R.color.warning, null)
    )
}
```

- [ ] **Step 3: Add double tap functionality**

```kotlin
private var lastTapTime = 0L
private val DOUBLE_TAP_TIMEOUT = 300L

private fun setupDoubleTap() {
    binding.cardCountdown.setOnClickListener {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastTapTime < DOUBLE_TAP_TIMEOUT) {
            // 双击操作：快速进入详细倒计时页面
            Toast.makeText(requireContext(), "快速进入倒计时详情", Toast.LENGTH_SHORT).show()
        } else {
            // 单击操作
            animateCardClick(it)
        }
        lastTapTime = currentTime
    }
}
```

- [ ] **Step 4: Call setup methods in onViewCreated**

```kotlin
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    // 其他初始化...
    setupPullRefresh()
    setupDoubleTap()
}
```

- [ ] **Step 5: Commit changes**

```bash
git add app/src/main/res/animator/pull_refresh.xml app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt
git commit -m "feat: add micro-interactions"
```

## 阶段五：其他页面优化

### Task 11: 优化计划页面

**Files:**
- Modify: `app/src/main/res/layout/fragment_plan.xml`
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/plan/PlanFragment.kt`

- [ ] **Step 1: Update plan fragment layout**

```xml
<!-- 更新卡片样式和布局 -->
<androidx.cardview.widget.CardView
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginBottom="12dp"
    app:cardCornerRadius="16dp"
    app:cardElevation="4dp"
    app:cardBackgroundColor="@color/card"
    android:background="@drawable/card_shadow">
```

- [ ] **Step 2: Add task animation**

```kotlin
private fun animateTaskCompletion(taskView: View) {
    taskView.animate()
        .alpha(0f)
        .scaleX(0.9f)
        .scaleY(0.9f)
        .setDuration(300)
        .withEndAction {
            // 从列表中移除任务
            // 然后显示完成动画
            val animSet = AnimatorInflater.loadAnimator(requireContext(), R.animator.scale_feedback) as AnimatorSet
            animSet.setTarget(taskView)
            animSet.start()
        }
        .start()
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/res/layout/fragment_plan.xml app/src/main/java/com/example/gaokaoaiplanner/ui/plan/PlanFragment.kt
git commit -m "feat: optimize plan page"
```

### Task 12: 优化分析页面

**Files:**
- Modify: `app/src/main/res/layout/fragment_analysis.xml`
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/analysis/AnalysisFragment.kt`

- [ ] **Step 1: Update analysis fragment layout**

```xml
<!-- 更新卡片样式和布局 -->
<androidx.cardview.widget.CardView
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginBottom="12dp"
    app:cardCornerRadius="16dp"
    app:cardElevation="4dp"
    app:cardBackgroundColor="@color/card"
    android:background="@drawable/card_shadow">
```

- [ ] **Step 2: Add chart animation**

```kotlin
private fun animateCharts() {
    // 为图表添加加载动画
    val charts = listOf(
        binding.scoreChart,
        binding.abilityChart,
        binding.masteryChart
    )
    
    charts.forEachIndexed { index, chart ->
        chart.alpha = 0f
        chart.translationY = 20f
        
        chart.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(300)
            .setStartDelay((index * 100).toLong())
            .start()
    }
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/res/layout/fragment_analysis.xml app/src/main/java/com/example/gaokaoaiplanner/ui/analysis/AnalysisFragment.kt
git commit -m "feat: optimize analysis page"
```

## 阶段六：性能优化

### Task 13: 优化动画性能

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/GaokaoAIPlannerApp.kt`

- [ ] **Step 1: Enable hardware acceleration**

```xml
<application
    android:hardwareAccelerated="true"
    <!-- 其他属性 -->
>
```

- [ ] **Step 2: Optimize animation performance**

```kotlin
class GaokaoAIPlannerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        
        // 优化动画性能
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            // 启用硬件加速
            applicationContext.setTheme(R.style.AppTheme)
        }
        
        // 其他初始化...
    }
}
```

- [ ] **Step 3: Commit changes**

```bash
git add app/src/main/AndroidManifest.xml app/src/main/java/com/example/gaokaoaiplanner/GaokaoAIPlannerApp.kt
git commit -m "feat: optimize animation performance"
```

### Task 14: 内存管理优化

**Files:**
- Modify: `app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

- [ ] **Step 1: Add memory management**

```kotlin
private var animators = mutableListOf<ValueAnimator>()

private fun animateNumber(textView: TextView, from: Int, to: Int, duration: Long = 1000) {
    val animator = ValueAnimator.ofInt(from, to)
    animator.duration = duration
    animator.interpolator = AccelerateDecelerateInterpolator()
    animator.addUpdateListener { animation ->
        textView.text = animation.animatedValue.toString()
    }
    animator.start()
    animators.add(animator)
}

override fun onDestroyView() {
    super.onDestroyView()
    // 取消所有动画
    animators.forEach { it.cancel() }
    animators.clear()
    _binding = null
}
```

- [ ] **Step 2: Commit changes**

```bash
git add app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt
git commit -m "feat: optimize memory management"
```

## 验证与测试

### Task 15: 测试所有动画和UI效果

**Files:**
- Test: 手动测试所有页面

- [ ] **Step 1: Test home page animations**
  - 验证卡片加载动画
  - 验证数字变化动画
  - 验证下拉刷新动画
  - 验证点击反馈

- [ ] **Step 2: Test navigation animations**
  - 验证页面切换动画
  - 验证导航栏交互

- [ ] **Step 3: Test other pages**
  - 验证计划页面动画
  - 验证分析页面动画
  - 验证知识点页面动画

- [ ] **Step 4: Test performance**
  - 验证动画流畅度
  - 验证内存使用
  - 验证响应速度

- [ ] **Step 5: Test compatibility**
  - 在不同设备上测试
  - 在不同屏幕尺寸上测试
  - 在不同Android版本上测试

- [ ] **Step 6: Commit test results**

```bash
git add docs/superpowers/plans/2026-04-22-ui-optimization.md
git commit -m "test: verify UI optimization implementation"
```

---

## 总结

通过以上任务的实施，高考AI学习计划师应用将获得以下改进：

1. **视觉设计**：现代化的颜色方案、卡片设计和排版系统
2. **动画效果**：流畅的页面过渡、卡片动画和交互反馈
3. **布局优化**：合理的空间利用和响应式设计
4. **交互体验**：丰富的触摸反馈和微交互
5. **性能优化**：流畅的动画性能和合理的内存管理

这些改进将使应用更加优雅、美观、易用和高效，为用户提供更好的学习规划体验。