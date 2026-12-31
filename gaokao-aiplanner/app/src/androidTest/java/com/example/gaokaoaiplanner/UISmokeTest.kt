package com.example.gaokaoaiplanner

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UISmokeTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun testMainActivityLaunches() {
        // 验证主Activity是否正常启动
        onView(withId(R.id.bottom_nav_view)).check(matches(isDisplayed()))
    }

    @Test
    fun testHomeFragmentDisplayed() {
        // 验证首页Fragment是否显示
        onView(withId(R.id.home_fragment)).check(matches(isDisplayed()))
    }

    @Test
    fun testNavigationToPlanFragment() {
        // 点击计划tab
        onView(withId(R.id.planFragment)).perform(click())
        // 验证计划Fragment是否显示
        onView(withId(R.id.plan_fragment)).check(matches(isDisplayed()))
    }

    @Test
    fun testNavigationToStatsFragment() {
        // 点击统计tab
        onView(withId(R.id.statsFragment)).perform(click())
        // 验证统计Fragment是否显示
        onView(withId(R.id.stats_fragment)).check(matches(isDisplayed()))
    }

    @Test
    fun testNavigationToAnalysisFragment() {
        // 点击分析tab
        onView(withId(R.id.analysisFragment)).perform(click())
        // 验证分析Fragment是否显示
        onView(withId(R.id.analysis_fragment)).check(matches(isDisplayed()))
    }

    @Test
    fun testNavigationToSettingsFragment() {
        // 点击设置tab
        onView(withId(R.id.settingsFragment)).perform(click())
        // 验证设置Fragment是否显示
        onView(withId(R.id.settings_fragment)).check(matches(isDisplayed()))
    }
}
