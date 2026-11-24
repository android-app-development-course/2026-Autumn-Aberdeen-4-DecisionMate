package com.decisionmate.app

import org.junit.Assert.*
import org.junit.Test

class DecisionEngineTest {
    private val hotpot = MealOption(name = "火锅", tags = setOf("辣", "火锅"))
    private val salad = MealOption(name = "沙拉", tags = setOf("清淡", "蔬菜"))
    @Test fun exclusionAlwaysOverridesPreference() {
        val preference = Preference(kind = PreferenceKind.OPTION, value = "火锅", weight = 5)
        assertEquals(listOf(salad), DecisionEngine.rank(listOf(hotpot, salad), DecisionRules(excludedTags = setOf("辣")), listOf(preference)).map { it.option })
    }
    @Test fun allExcludedReturnsNoResult() {
        assertTrue(DecisionEngine.rank(listOf(hotpot), DecisionRules(excludedIds = setOf(hotpot.id)), emptyList()).isEmpty())
        assertTrue(DecisionEngine.rank(emptyList(), DecisionRules(), emptyList()).isEmpty())
    }
    @Test fun preferencesRankEligibleOptions() {
        assertEquals(salad, DecisionEngine.rank(listOf(hotpot, salad), DecisionRules(preferredTags = setOf("清淡")), emptyList()).first().option)
        val dislike = Preference(kind = PreferenceKind.OPTION, value = "火锅", weight = -2)
        assertEquals(salad, DecisionEngine.rank(listOf(hotpot, salad), DecisionRules(), listOf(dislike)).first().option)
    }
    @Test fun alternativesAreUniqueAndEligible() {
        val ranks = DecisionEngine.rank(listOf(hotpot, salad), DecisionRules(excludedTags = setOf("辣")), emptyList())
        assertEquals(ranks.size, ranks.map { it.option.id }.distinct().size)
        assertFalse(ranks.any { "辣" in it.option.tags })
    }
    @Test fun repeatedFeedbackReplacesContributionAndDoesNotParseText() {
        val record = DecisionRecord(option = hotpot, reason = "测试")
        val first = DecisionEngine.applyFeedback(AppData(history = listOf(record)), record.id, 5, "太辣了", emptySet())
        assertEquals(1, first.preferences.size)
        val second = DecisionEngine.applyFeedback(first, record.id, 1, "不好吃", setOf("辣", "不存在的标签"))
        assertEquals(2, second.preferences.size)
        assertTrue(second.preferences.all { it.weight == -2 })
        assertEquals(setOf("辣"), second.history.first().feedbackTags)
        val neutral = DecisionEngine.applyFeedback(second, record.id, 3, "一般", emptySet())
        assertTrue(neutral.preferences.isEmpty())
    }
    @Test fun unrelatedCategoriesDoNotAffectMeal() {
        val preference = Preference(kind = PreferenceKind.OPTION, value = "火锅", weight = 5, category = "movie")
        assertEquals(0, DecisionEngine.rank(listOf(hotpot), DecisionRules(), listOf(preference)).first().score)
    }
}
