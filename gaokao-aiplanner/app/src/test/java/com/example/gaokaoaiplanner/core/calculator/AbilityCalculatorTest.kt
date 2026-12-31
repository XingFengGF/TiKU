package com.example.gaokaoaiplanner.core.calculator

import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.data.local.entity.UserDimensionAbility
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AbilityCalculatorTest {

    private lateinit var calculator: AbilityCalculator

    @Before
    fun setUp() {
        calculator = AbilityCalculator()
    }

    @Test
    fun `calculateAbilityAfterAnswer should increase score for correct answer`() {
        val result = calculator.calculateAbilityAfterAnswer(
            currentScore = 50,
            currentCorrectRate = 0.5f,
            currentDecayFactor = 1.0f,
            lastUpdateTime = System.currentTimeMillis() - 1000,
            isCorrect = true
        )
        
        assertTrue(result.newScore > 50)
        assertTrue(result.newCorrectRate > 0.5f)
        assertTrue(result.newDecayFactor < 1.0f)
    }

    @Test
    fun `calculateAbilityAfterAnswer should decrease score for wrong answer`() {
        val result = calculator.calculateAbilityAfterAnswer(
            currentScore = 50,
            currentCorrectRate = 0.5f,
            currentDecayFactor = 1.0f,
            lastUpdateTime = System.currentTimeMillis() - 1000,
            isCorrect = false
        )
        
        assertTrue(result.newScore < 50)
        assertTrue(result.newCorrectRate < 0.5f)
        assertTrue(result.newDecayFactor > 1.0f)
    }

    @Test
    fun `calculateTimeDecay should not decay if less than 7 days`() {
        val result = calculator.calculateTimeDecay(
            currentScore = 80,
            lastUpdateTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(6)
        )
        
        assertEquals(80, result.newScore)
        assertEquals(0, result.decayCyclesDays)
    }

    @Test
    fun `calculateTimeDecay should decay after 7 days`() {
        val result = calculator.calculateTimeDecay(
            currentScore = 100,
            lastUpdateTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
        )
        
        assertTrue(result.newScore < 100)
        assertEquals(7, result.decayCyclesDays)
    }

    @Test
    fun `calculateEnergyAfterTaskCompletion should increase energy`() {
        val (newEnergy, log) = calculator.calculateEnergyAfterTaskCompletion(
            currentEnergy = 50,
            taskCompletionRate = 1.0f
        )
        
        assertTrue(newEnergy > 50)
        assertEquals(EnergyLog.TriggerReason.TASK_COMPLETED, log.triggerReason)
    }

    @Test
    fun `calculateEnergyAfterSkip should decrease energy`() {
        val (newEnergy, log) = calculator.calculateEnergyAfterSkip(
            currentEnergy = 50
        )
        
        assertTrue(newEnergy < 50)
        assertEquals(EnergyLog.TriggerReason.TASK_SKIPPED, log.triggerReason)
    }

    @Test
    fun `calculateDailyDecayEnergy should decrease energy`() {
        val (newEnergy, log) = calculator.calculateDailyDecayEnergy(
            currentEnergy = 50
        )
        
        assertTrue(newEnergy < 50)
        assertEquals(EnergyLog.TriggerReason.DAILY_DECAY, log.triggerReason)
    }

    @Test
    fun `calculateEnergyRecovery should increase energy`() {
        val (newEnergy, log) = calculator.calculateEnergyRecovery(
            currentEnergy = 20
        )
        
        assertTrue(newEnergy > 20)
        assertEquals(EnergyLog.TriggerReason.ENERGY_RECOVERY, log.triggerReason)
    }

    @Test
    fun `isLowEnergyMode should return true when energy is low`() {
        assertTrue(calculator.isLowEnergyMode(20))
    }

    @Test
    fun `isLowEnergyMode should return false when energy is not low`() {
        assertFalse(calculator.isLowEnergyMode(40))
    }

    @Test
    fun `shouldTriggerRecovery should return true when energy is below threshold`() {
        assertTrue(calculator.shouldTriggerRecovery(30))
    }

    @Test
    fun `shouldTriggerRecovery should return false when energy is above threshold`() {
        assertFalse(calculator.shouldTriggerRecovery(50))
    }

    @Test
    fun `calculateDimensionScore should update score based on correctness`() {
        val (newScore, confidence) = calculator.calculateDimensionScore(
            current = null,
            isCorrect = true,
            difficulty = 5
        )
        
        assertTrue(newScore > 0)
        assertTrue(confidence > 0)
    }

    @Test
    fun `synthesizeTotalScore should calculate weighted average`() {
        val scores = listOf(80, 70, 90)
        val weights = listOf(0.3f, 0.4f, 0.3f)
        
        val totalScore = calculator.synthesizeTotalScore(scores, weights)
        assertTrue(totalScore in 70..90)
    }

    @Test
    fun `calculateExpectedScoreImprovement should return different values based on task type`() {
        val weaknessImprovement = calculator.calculateExpectedScoreImprovement(
            currentAbilityScore = 30,
            taskType = LearningTask.TaskType.WEAKness_IMPROVEMENT
        )
        
        val practiceImprovement = calculator.calculateExpectedScoreImprovement(
            currentAbilityScore = 30,
            taskType = LearningTask.TaskType.PRACTICE
        )
        
        assertTrue(weaknessImprovement > practiceImprovement)
    }

    @Test
    fun `calculateExpectedScoreImprovementByFrequency should return expected value`() {
        val improvement = calculator.calculateExpectedScoreImprovementByFrequency(
            currentAbility = 50,
            examFrequency = 5,
            taskDifficulty = 1.0f
        )
        
        assertTrue(improvement > 0)
    }

    @Test
    fun `shouldSuggestRecoveryMode should return true when efficiency is low`() {
        val result = calculator.shouldSuggestRecoveryMode(
            lastTwoDaysEfficiency = listOf(0.3f, 0.4f),
            energyHistory = listOf(50, 60)
        )
        
        assertTrue(result)
    }

    @Test
    fun `shouldSuggestRecoveryMode should return true when energy is low`() {
        val result = calculator.shouldSuggestRecoveryMode(
            lastTwoDaysEfficiency = listOf(0.6f, 0.7f),
            energyHistory = listOf(30, 35)
        )
        
        assertTrue(result)
    }

    @Test
    fun `shouldSuggestRecoveryMode should return false when data is insufficient`() {
        val result = calculator.shouldSuggestRecoveryMode(
            lastTwoDaysEfficiency = listOf(0.3f),
            energyHistory = listOf(30)
        )
        
        assertFalse(result)
    }
}
