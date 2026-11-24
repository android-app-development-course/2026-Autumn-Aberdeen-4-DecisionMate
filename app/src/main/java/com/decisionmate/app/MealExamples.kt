package com.decisionmate.app

import java.time.Instant

internal const val MAX_MEAL_OPTIONS = 30

private fun example(name: String, vararg tags: String) = MealOption(name = name, tags = tags.toSet(), isExample = true)

private val tomatoNoodles = example("番茄鸡蛋面", "面食", "清淡", "蔬菜")
private val mushroomChicken = example("香菇鸡肉饭", "米饭", "清淡", "肉类")
private val spicyFish = example("香辣酸菜鱼", "辣", "海鲜", "蔬菜")

private val exampleOptions = listOf(
    tomatoNoodles,
    mushroomChicken,
    example("麻辣火锅", "辣", "火锅", "肉类"),
    example("清汤蔬菜锅", "清淡", "火锅", "蔬菜"),
    example("微辣烤肉", "辣", "微辣", "烧烤", "肉类"),
    example("蚝油牛肉饭", "米饭", "肉类"),
    example("鲜虾云吞面", "面食", "清淡", "海鲜"),
    example("皮蛋瘦肉粥", "清淡", "汤羹", "肉类"),
    spicyFish,
    example("西蓝花炒虾仁", "清淡", "蔬菜", "海鲜"),
    example("香煎鸡胸沙拉", "清淡", "蔬菜", "肉类"),
    example("广式萝卜糕", "清淡", "点心", "蔬菜")
)

internal fun missingExampleOptions(options: List<MealOption>): List<MealOption> {
    val existingNames = options.map { it.name }.toSet()
    return exampleOptions
        .filterNot { it.name in existingNames }
        .take((MAX_MEAL_OPTIONS - options.size).coerceAtLeast(0))
        .map { it.copy(id = newId()) }
}

// 访客可浏览这些固定示例。它们独立于本地历史，也不参与偏好计算。
internal val guestExampleHistory = listOf(
    DecisionRecord(
        id = "example-tomato-noodles", option = tomatoNoodles,
        createdAt = Instant.parse("2026-11-23T11:20:00Z").toEpochMilli(),
        reason = "排除辣味后，符合这次想吃清淡面食的偏好。",
        excludedTags = setOf("辣"),
        rating = 5, feedback = "番茄汤很清爽，面条也刚好。", feedbackTags = setOf("清淡", "面食")
    ),
    DecisionRecord(
        id = "example-mushroom-chicken", option = mushroomChicken,
        createdAt = Instant.parse("2026-11-22T04:30:00Z").toEpochMilli(),
        reason = "符合本次想吃米饭的偏好。",
        rating = 4, feedback = "香菇和鸡肉很搭，下次想加份蔬菜。", feedbackTags = setOf("米饭")
    ),
    DecisionRecord(
        id = "example-spicy-fish", option = spicyFish,
        createdAt = Instant.parse("2026-11-21T10:45:00Z").toEpochMilli(),
        reason = "一起决定时，获得 2 票想选、1 票可以接受。",
        rating = 3, feedback = "酸菜很开胃，辣度比预想高一点。"
    )
)
