package com.decisionmate.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NearbyFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun recommendationsReplaceHistoryTabAndHistoryReturnsToProfile() {
        compose.completeWelcomeIfNeeded()
        compose.onNodeWithText("推荐").performClick()
        compose.onNodeWithText("附近吃什么？").assertIsDisplayed()
        val status = if (BuildConfig.AMAP_WEB_SERVICE_KEY.isEmpty()) "附近搜索暂未启用" else "搜索附近餐厅"
        compose.onNodeWithText(status).assertIsDisplayed()
        compose.onNodeWithText("历史记录").assertDoesNotExist()

        compose.onNodeWithText("我的").performClick()
        compose.onNodeWithText("历史记录").performClick()
        compose.onNodeWithText("选择足迹").assertIsDisplayed()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("查看以往的选择和用餐反馈").assertIsDisplayed()
    }

    @Test fun highPrecisionCoordinatesAreRoundedForNearbySearch() {
        assertEquals("113.329918,23.134604", formatAmapLocation("113.32991847511,23.134604429977"))
        assertNull(formatAmapLocation("181.0,23.134604"))
        assertNull(formatAmapLocation("113.3,23.1;113.4,23.2"))
    }

    @Test fun parserKeepsRealRatingsAndToleratesMissingBusinessFields() {
        val response = JSONObject("""
            {"status":"1","count":"3","pois":[
              {"id":"1","name":"广府餐厅","type":"餐饮服务;中餐厅;广东菜","distance":"680",
               "address":"同福路","business":{"rating":"4.7","tag":"白灼菜心"}},
              {"id":"2","name":"社区食堂","type":[],"address":[],"business":[]},
              {"id":"2","name":"重复的社区食堂"}
            ]}
        """.trimIndent())
        val restaurants = parseRestaurants(response)
        assertEquals(2, restaurants.size)
        assertEquals(4.7, restaurants.first().rating!!, 0.0)
        assertEquals(680, restaurants.first().distanceMeters)
        assertEquals("粤菜", RestaurantRanking.cuisineLabel(restaurants.first().category, restaurants.first().name))
        assertNull(restaurants.last().rating)
        assertNull(restaurants.last().address)
        assertEquals(emptyList<Restaurant>(), parseRestaurants(JSONObject("""{"count":"0","pois":[]}""")))
    }
}
