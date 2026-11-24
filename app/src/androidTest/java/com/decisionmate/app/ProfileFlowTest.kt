package com.decisionmate.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    // 单核模拟器上首次计算密码校验值可能超过 12 秒。
    private val accountOperationTimeout = 60_000L

    @Before fun enterMainApp() = compose.completeWelcomeIfNeeded()

    @Test fun loginAndLogoutSwitchWorkspacesAndMealSuggestionsStayEditable() {
        val identifier = newId().take(8)
        val username = "小林${identifier}"
        val password = "localTest123"
        val guestMeal = "现做鱼香肉丝"
        compose.onNodeWithText("帮我决定").performClick()
        compose.onNodeWithText("添加选项").performClick()
        compose.onNodeWithText("餐食名称").performTextInput(guestMeal)
        compose.waitUntil(8000) { compose.onAllNodesWithText("已预选建议标签，请按实际做法核对。").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("肉类").assertIsOn()
        compose.onNodeWithText("肉类").performScrollTo().performClick().assertIsOff()
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText(guestMeal).assertExists()
        compose.onNodeWithText("未添加标签").assertExists()
        back()

        compose.onNodeWithText("我的").performClick()
        compose.onNodeWithText("登录 / 注册").performClick()
        compose.onNodeWithText("注册账号").performClick()
        compose.onNodeWithText("用户名").performTextInput(username)
        compose.onNodeWithText("邮箱").performTextInput("local${identifier}@example.com")
        compose.onNodeWithText("密码（6 至 64 个字符）").performTextInput(password)
        compose.onNodeWithText("确认密码").performTextInput(password)
        compose.onAllNodesWithText("注册").filter(hasClickAction()).onFirst().performScrollTo().performClick()
        compose.waitUntil(accountOperationTimeout) { compose.onAllNodesWithText("注册成功，请登录。").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("密码").performTextInput(password)
        compose.onAllNodesWithText("登录").filter(hasClickAction()).onFirst().performScrollTo().performClick()
        compose.waitUntil(accountOperationTimeout) { compose.onAllNodesWithText("你好，$username").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("首页").performClick()
        compose.onNodeWithText("帮我决定").performClick()
        compose.onNodeWithText(guestMeal).assertDoesNotExist()
        back()
        compose.onNodeWithText("我的").performClick()
        compose.onNodeWithText("退出登录").performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("访客模式").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("首页").performClick()
        compose.onNodeWithText("帮我决定").performClick()
        compose.onNodeWithText(guestMeal).assertExists()
    }

    private fun back() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }
}
