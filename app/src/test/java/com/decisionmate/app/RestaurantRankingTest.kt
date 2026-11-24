package com.decisionmate.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestaurantRankingTest {
    private val hotpot = Restaurant("1", "川味麻辣火锅", "餐饮服务;中餐厅;火锅店", null, 4.9, 300, null)
    private val cantonese = Restaurant("2", "广府小馆", "餐饮服务;中餐厅;广东菜", null, 4.3, 500, "白灼菜心")

    @Test fun customExclusionsApplyToDishesAndRestaurantSpecialties() {
        val meal = MealOption(name = "白灼菜心", tags = setOf("清淡"))
        val rules = DecisionRules(excludedWords = setOf("菜心"))
        assertTrue(DecisionEngine.eligibleOptions(listOf(meal), rules).isEmpty())
        assertEquals(listOf(hotpot), RestaurantRanking.rank(listOf(hotpot, cantonese), AppData(), rules).map { it.restaurant })
    }

    @Test fun personalFeedbackAndHistoryCanOutrankANearerHigherRatedRestaurant() {
        val meal = MealOption(name = "广式清汤", tags = setOf("清淡"))
        val record = DecisionRecord(option = meal, reason = "测试")
        val original = AppData(history = listOf(record))
        val afterFeedback = DecisionEngine.applyFeedback(original, record.id, 5, "", setOf("清淡"))

        assertEquals(cantonese, RestaurantRanking.rank(listOf(hotpot, cantonese), original, DecisionRules()).first().restaurant)
        val winner = RestaurantRanking.rank(listOf(hotpot, cantonese), afterFeedback, DecisionRules()).first()
        assertEquals(cantonese, winner.restaurant)
        assertTrue(winner.reason.orEmpty().contains("清淡"))
        assertEquals(hotpot, RestaurantRanking.rank(
            listOf(hotpot, cantonese), afterFeedback.copy(preferences = emptyList()), DecisionRules()
        ).first().restaurant)
    }

    @Test fun explicitExclusionsWinOverPreferencesAndCanRemoveEveryCandidate() {
        val option = MealOption(name = "火锅", tags = setOf("火锅"))
        val favorite = Preference(kind = PreferenceKind.TAG, value = "火锅", weight = 6)
        val data = AppData(options = listOf(option), preferences = listOf(favorite))
        val byTag = RestaurantRanking.rank(listOf(hotpot, cantonese), data, DecisionRules(excludedTags = setOf("辣")))
        val byName = RestaurantRanking.rank(listOf(hotpot), data, DecisionRules(excludedIds = setOf(option.id)))
        assertEquals(listOf(cantonese), byTag.map { it.restaurant })
        assertTrue(byName.isEmpty())
    }

    @Test fun mealSearchRequiresEvidenceAndStillHonorsVeto() {
        val target = MealOption(name = "菌菇火锅", tags = setOf("火锅", "蔬菜"))
        val list = listOf(hotpot, cantonese)
        val ranked = RestaurantRanking.rank(list, AppData(), DecisionRules(), target)
        assertEquals(listOf(hotpot), ranked.map { it.restaurant })
        assertTrue(ranked.single().reason.orEmpty().contains("同属火锅"))
        assertTrue(RestaurantRanking.rank(list, AppData(), DecisionRules(excludedTags = setOf("辣")), target).isEmpty())
    }

    @Test fun coldStartUsesServiceRatingsThenDistanceAndDoesNotInventTasteReasons() {
        val unrated = cantonese.copy(id = "3", distanceMeters = 50, rating = null)
        val closer = cantonese.copy(id = "4", distanceMeters = 200)
        val ranked = RestaurantRanking.rank(listOf(cantonese, unrated, closer), AppData(), DecisionRules())
        assertEquals(listOf(closer, cantonese, unrated), ranked.map { it.restaurant })
        assertTrue(ranked.all { it.reason == null })
        assertNull(RestaurantRanking.cuisineLabel("餐饮服务", "一家餐厅"))
    }

    @Test fun unfavorablyRatedOrExampleHistoryDoesNotCountAsAnUnratedChoice() {
        val example = MealOption(name = "川味火锅", tags = setOf("火锅"), isExample = true)
        val actual = example.copy(isExample = false)
        val history = listOf(DecisionRecord(option = example, reason = ""), DecisionRecord(option = actual, reason = "", rating = 2))
        val dislike = Preference(kind = PreferenceKind.TAG, value = "火锅", weight = -1)
        val ranked = RestaurantRanking.rank(listOf(hotpot, cantonese), AppData(history = history, preferences = listOf(dislike)), DecisionRules())
        assertEquals(cantonese, ranked.first().restaurant)
        assertTrue(ranked.all { it.reason == null })
    }
}
