package com.decisionmate.app

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
val mealTags = listOf(
    "面食", "米饭", "辣", "微辣", "清淡", "火锅", "烧烤",
    "蔬菜", "肉类", "海鲜", "汤羹", "点心", "水果", "饮品"
)

data class MealOption(val id: String = newId(), val name: String, val tags: Set<String>, val isExample: Boolean = false)
enum class PreferenceKind { OPTION, TAG }
data class Preference(
    val id: String = newId(), val kind: PreferenceKind, val value: String, val weight: Int,
    val sourceHistoryId: String? = null, val category: String = "meal"
)
data class DecisionRules(val excludedTags: Set<String> = emptySet(), val excludedIds: Set<String> = emptySet(), val preferredTags: Set<String> = emptySet(), val excludedWords: Set<String> = emptySet())
data class Recommendation(val option: MealOption, val score: Int, val reason: String)
data class DiningPlace(val id: String, val name: String, val cuisine: String?, val mapRating: Double?)
data class DecisionRecord(
    val id: String = newId(), val option: MealOption, val reason: String, val createdAt: Long = System.currentTimeMillis(),
    val excludedTags: Set<String> = emptySet(), val excludedNames: Set<String> = emptySet(),
    val rating: Int? = null, val feedback: String = "", val feedbackTags: Set<String> = emptySet(), val category: String = "meal",
    val place: DiningPlace? = null
)
data class AppData(val options: List<MealOption> = emptyList(), val preferences: List<Preference> = emptyList(), val history: List<DecisionRecord> = emptyList())

enum class Vote(val label: String, val points: Int) {
    PREFER("想选", 2), ACCEPT("可以接受", 1), VETO("不能接受", 0)
}

data class GroupChoice(val option: MealOption, val score: Int, val preferredCount: Int)

object DecisionEngine {
    fun eligibleOptions(options: List<MealOption>, rules: DecisionRules): List<MealOption> =
        options.filter { option ->
            option.id !in rules.excludedIds && option.tags.intersect(rules.excludedTags).isEmpty() &&
                rules.excludedWords.none { word -> option.name.contains(word, ignoreCase = true) || option.tags.any { it.contains(word, ignoreCase = true) } }
        }

    fun rank(options: List<MealOption>, rules: DecisionRules, preferences: List<Preference>): List<Recommendation> =
        eligibleOptions(options, rules).map { option ->
            val matching = preferences.filter { it.category == "meal" && when (it.kind) {
                PreferenceKind.OPTION -> it.value == option.name
                PreferenceKind.TAG -> it.value in option.tags
            } }
            val currentTags = option.tags.intersect(rules.preferredTags)
            val score = currentTags.size * 3 + matching.sumOf { it.weight }
            val details = buildList {
                add("符合本次排除条件")
                if (currentTags.isNotEmpty()) add("符合本次偏好：${currentTags.joinToString("、")}")
                if (matching.isNotEmpty()) add("已参考 ${matching.size} 条偏好记录")
                add("规则得分 $score，同分随机排序")
            }
            Recommendation(option, score, details.joinToString("。"))
        }.shuffled().sortedByDescending { it.score }

    // 每位参与者必须提交意见，有一票否决就不纳入推荐。
    fun rankGroup(options: List<MealOption>, ballots: List<Map<String, Vote>>): List<GroupChoice> {
        if (ballots.isEmpty()) return emptyList()
        return options.mapNotNull { option ->
            val votes = ballots.mapNotNull { it[option.id] }
            if (votes.size != ballots.size || Vote.VETO in votes) return@mapNotNull null
            GroupChoice(option, votes.sumOf { it.points }, votes.count { it == Vote.PREFER })
        }.sortedByDescending { it.score }
    }

    // 文字反馈只保存；仅根据明确评分和用户勾选的标签更新偏好。
    fun applyFeedback(data: AppData, recordId: String, rating: Int, feedback: String, tags: Set<String>): AppData {
        require(rating in 1..5)
        val record = data.history.first { it.id == recordId }
        val confirmedTags = tags.intersect(record.option.tags)
        val updated = record.copy(rating = rating, feedback = feedback.take(300), feedbackTags = confirmedTags)
        val weight = rating - 3
        val contributions = if (weight == 0) emptyList() else listOf(
            Preference(kind = PreferenceKind.OPTION, value = record.option.name, weight = weight, sourceHistoryId = recordId)
        ) + confirmedTags.map { Preference(kind = PreferenceKind.TAG, value = it, weight = weight, sourceHistoryId = recordId) }
        return data.copy(
            history = data.history.map { if (it.id == recordId) updated else it },
            preferences = data.preferences.filterNot { it.sourceHistoryId == recordId } + contributions
        )
    }
}
