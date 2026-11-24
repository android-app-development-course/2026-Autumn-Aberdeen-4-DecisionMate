package com.decisionmate.app

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DecisionFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before fun enterMainApp() = compose.completeWelcomeIfNeeded()

    @Test fun personalDecisionCanBeAcceptedAndReviewed() {
        compose.onNodeWithText("帮我决定", useUnmergedTree = true).performClick()
        compose.onNodeWithText("添加示例选项").performClick()
        compose.onNodeWithText("下一步：设置条件").performClick()
        compose.onAllNodesWithText("辣").onFirst().performScrollTo().performClick()
        compose.onNodeWithText("帮我决定").performClick()
        compose.onNodeWithText("就选这个，保存到历史").performScrollTo().performClick()
        compose.onNodeWithText("5", useUnmergedTree = true).performClick()
        compose.onNodeWithText("一句反馈（可选，最多 300 字）").performScrollTo().performTextInput("今天的选择不错")
        compose.onNodeWithText("保存反馈").performClick()
        compose.onNodeWithText("已保存，可在历史记录中补充或修改反馈。").assertExists()
    }

    @Test fun groupDecisionEnforcesEveryVeto() {
        compose.onNodeWithText("帮我决定", useUnmergedTree = true).performClick()
        compose.onNodeWithText("添加示例选项").performClick()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("一起决定").performClick()
        compose.onNodeWithText("番茄鸡蛋面").performScrollTo().performClick()
        compose.onNodeWithText("香菇鸡肉饭").performScrollTo().performClick()
        compose.onNodeWithText("开始投票").performScrollTo().assertIsEnabled().performClick()
        compose.onAllNodesWithText("想选")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("可以接受")[1].performScrollTo().performClick()
        compose.onNodeWithText("提交，交给下一位").performScrollTo().performClick()
        compose.onAllNodesWithText("不能接受")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("想选")[1].performScrollTo().performClick()
        compose.onNodeWithText("提交并查看结果").performScrollTo().performClick()
        compose.onNodeWithText("香菇鸡肉饭").assertExists()
        compose.onNodeWithText("番茄鸡蛋面").assertDoesNotExist()
    }

    @Test fun choosingAPlaceUpdatesAnAcceptedMealAndPreservesFeedback() {
        compose.activityRule.scenario.onActivity { activity ->
            val model = androidx.lifecycle.ViewModelProvider(activity)[DecisionViewModel::class.java]
            val meal = MealOption(name = "测试菌菇锅" + newId().take(4), tags = setOf("火锅"))
            assertTrue(model.saveOption(meal))
            var chosen: String? = null
            try {
                model.rules = DecisionRules(excludedIds = model.data.options.map { it.id }.toSet() - meal.id)
                model.startDecision()
                val id = requireNotNull(model.accept())
                chosen = id
                assertTrue(model.feedback(id, 4, "味道不错", emptySet()))
                val size = model.data.history.size
                model.screen = Screen.MEAL_NEARBY
                val place = Restaurant("p", "山间火锅", "火锅店", null, 4.7, 100, null)
                val item = RestaurantRecommendation(place, 2.0, "符合菜品类别")
                assertTrue(model.chooseRestaurant(item, true))
                assertFalse(model.chooseRestaurant(item, true))
                assertEquals(size, model.data.history.size)
                val record = model.data.history.single { it.id == id }
                assertEquals("山间火锅", record.place?.name)
                assertEquals(4.7, requireNotNull(record.place?.mapRating), 0.0)
                assertEquals(4, record.rating)
                assertEquals("味道不错", record.feedback)
            } finally {
                chosen?.let(model::deleteHistory)
                model.deleteOption(meal.id)
                model.resetRules()
            }
        }
    }

    @Test fun upgradedGuestGetsMissingOptionsOnceAndKeepsTheirHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storageName = "guest_seed_test"
        try {
            val store = LocalStore(context, storageName)
            val custom = MealOption(name = "番茄鸡蛋面", tags = setOf("面食", "辣"))
            val record = DecisionRecord(option = custom, reason = "用户记录")
            val previous = AppData(options = listOf(custom), history = listOf(record))
            assertTrue(store.save(previous))
            val seeded = requireNotNull(store.seedGuestOptions(store.load()))
            assertEquals(12, seeded.options.size)
            assertEquals(custom, seeded.options.single { it.name == custom.name })
            assertTrue(seeded.options.drop(1).all { it.isExample })
            assertEquals(previous.history, seeded.history)
            assertEquals(previous.preferences, seeded.preferences)
            val edited = seeded.copy(options = seeded.options.dropLast(1))
            assertTrue(store.save(edited))
            val reopened = LocalStore(context, storageName)
            assertEquals(edited, reopened.seedGuestOptions(reopened.load()))
        } finally {
            context.deleteSharedPreferences(storageName)
        }
    }

    @Test fun storeSurvivesNewRepositoryInstanceAndPreservesSnapshots() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storageName = "decisionmate_test"
        context.getSharedPreferences(storageName, Context.MODE_PRIVATE).edit().clear().commit()
        try {
            val option = MealOption(name = "清汤锅", tags = setOf("清淡"))
            val record = DecisionRecord(option = option, reason = "符合条件", excludedTags = setOf("辣"),
                place = DiningPlace("store-id", "菌菇餐厅", "火锅", 4.8))
            val original = AppData(options = listOf(option), history = listOf(record))
            val data = DecisionEngine.applyFeedback(original, record.id, 5, "很好吃", setOf("清淡"))
            assertTrue(LocalStore(context, storageName).save(data))
            assertEquals(data, LocalStore(context, storageName).load())
            val changed = data.copy(options = listOf(option.copy(name = "新名字")))
            assertTrue(LocalStore(context, storageName).save(changed))
            assertEquals("清汤锅", LocalStore(context, storageName).load().history.first().option.name)
        } finally {
            context.getSharedPreferences(storageName, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }
}

internal fun ComposeTestRule.completeWelcomeIfNeeded() {
    if (onAllNodesWithText("开始使用").fetchSemanticsNodes().isNotEmpty()) {
        onNodeWithText("开始使用").performScrollTo().performClick()
    }
}
