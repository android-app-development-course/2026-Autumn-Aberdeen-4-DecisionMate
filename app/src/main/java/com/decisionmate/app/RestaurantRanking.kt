package com.decisionmate.app

internal data class Restaurant(
    val id: String,
    val name: String,
    val category: String?,
    val address: String?,
    val rating: Double?,
    val distanceMeters: Int?,
    val specialties: String?
)

internal data class RestaurantRecommendation(val restaurant: Restaurant, val score: Double, val reason: String?)

internal object RestaurantRanking {
    private val cuisineTerms = mapOf(
        "粤菜" to listOf("粤菜", "广东菜", "粤式", "广式", "广府", "顺德菜", "潮汕菜", "潮汕", "粤港"),
        "川菜" to listOf("川菜", "四川菜", "川味", "川式"),
        "湘菜" to listOf("湘菜", "湖南菜", "湘味"),
        "东北菜" to listOf("东北菜", "东北风味", "东北饺子"),
        "江浙菜" to listOf("江浙菜", "杭帮菜", "上海菜", "本帮菜", "苏浙菜"),
        "西北菜" to listOf("西北菜", "新疆菜", "西北风味"),
        "淮扬菜" to listOf("淮扬菜"),
        "日料" to listOf("日本料理", "日本菜", "日料", "日式", "寿司", "刺身"),
        "韩餐" to listOf("韩国料理", "韩国菜", "韩餐", "韩式"),
        "东南亚菜" to listOf("东南亚菜", "泰国菜", "泰式", "越南菜"),
        "西餐" to listOf("西餐", "意大利菜", "法餐", "披萨", "牛排")
    )
    private val foodTerms = mapOf(
        "面食" to listOf("面食", "面馆", "拉面", "拌面", "汤面", "刀削面", "意面", "饺子", "米粉", "米线"),
        "米饭" to listOf("米饭", "盖饭", "煲仔饭", "炒饭", "焖饭", "寿司", "拌饭", "石锅饭"),
        "辣" to listOf("麻辣", "香辣", "酸辣", "微辣", "中辣", "重辣", "特辣", "爆辣", "剁椒", "辣椒"),
        "微辣" to listOf("微辣"),
        "清淡" to listOf("清淡", "清汤", "白灼"),
        "火锅" to listOf("火锅", "涮锅", "涮羊肉"),
        "烧烤" to listOf("烧烤", "烤串", "烤肉"),
        "蔬菜" to listOf("蔬菜", "素食", "素菜"),
        "肉类" to listOf("肉类", "烤肉", "牛肉", "羊肉", "鸡肉", "猪肉", "牛排", "烧鹅", "烤鸭"),
        "海鲜" to listOf("海鲜", "海产", "龙虾", "生蚝"),
        "汤羹" to listOf("汤羹", "煲汤", "炖汤", "粥铺"),
        "点心" to listOf("点心", "茶点", "烘焙", "面包", "糕点"),
        "水果" to listOf("水果", "鲜果"),
        "饮品" to listOf("饮品", "咖啡", "奶茶", "果汁")
    )

    fun cuisineLabel(category: String?, name: String): String? {
        val text = listOfNotNull(category, name).joinToString(" ")
        val cuisine = matchingTerms(text, cuisineTerms).take(2)
        if (cuisine.isNotEmpty()) return cuisine.joinToString(" · ")
        return category?.split(';', '|', '；')?.map(String::trim)
            ?.lastOrNull { it.isNotEmpty() && it != "餐饮服务" && it != "餐饮相关场所" }
    }

    private val mealTypes = listOf("火锅", "烧烤", "面食", "米饭", "汤羹", "点心", "饮品", "水果", "海鲜")
    fun mealType(meal: MealOption): String? =
        mealTypes.firstOrNull { it in matchingTerms(meal.name, foodTerms) }
            ?: mealTypes.firstOrNull { it in meal.tags }

    fun rank(restaurants: List<Restaurant>, data: AppData, rules: DecisionRules, meal: MealOption? = null): List<RestaurantRecommendation> {
        val preferences = data.preferences.filter { it.category == "meal" }
            .groupBy { it.kind to it.value }
            .mapValues { (_, entries) -> entries.sumOf { it.weight }.coerceIn(-6, 6) }
        val excludedNames = data.options.filter { it.id in rules.excludedIds }.map { it.name }
        val recentMeals = data.history.asSequence().filter { it.category == "meal" && it.rating == null && !it.option.isExample }
            .take(20).map { it.option }.distinctBy { it.name }.toList()

        return restaurants.mapNotNull { restaurant ->
            val menuHints = listOfNotNull(restaurant.name, restaurant.category, restaurant.specialties).joinToString(" ")
            val tags = matchingTerms(menuHints, foodTerms)
            val cuisines = matchingTerms(menuHints, cuisineTerms)
            if (rules.excludedWords.any { menuHints.contains(it, ignoreCase = true) } || tags.any { it in rules.excludedTags } || excludedNames.any { matchesName(it, menuHints) }) {
                return@mapNotNull null
            }

            val type = meal?.let(::mealType)
            val mealReason = when {
                meal == null -> null
                meal.name in menuHints -> "商家资料中提到「${meal.name}」"
                type != null && type in tags -> "餐厅类别与「${meal.name}」同属$type"
                else -> return@mapNotNull null
            }
            val matches = preferences.filter { (key, _) ->
                val (kind, value) = key
                when (kind) {
                    PreferenceKind.TAG -> value in tags || value in cuisines
                    PreferenceKind.OPTION -> matchesName(value, menuHints) ||
                        matchingTerms(value, cuisineTerms).any { it in cuisines }
                }
            }
            val liked = matches.filterValues { it > 0 }.keys.map { it.second }.distinct().take(2)
            val preferredTags = tags.intersect(rules.preferredTags)
            val historicalMatch = recentMeals.firstOrNull { meal ->
                matchesName(meal.name, menuHints) || meal.tags.any { it in tags } ||
                    matchingTerms(meal.name, cuisineTerms).any { it in cuisines }
            }
            val reason = when {
                mealReason != null -> mealReason
                liked.isNotEmpty() -> "符合你的偏好：${liked.joinToString("、")}"
                preferredTags.isNotEmpty() -> "符合本次偏好：${preferredTags.joinToString("、")}"
                historicalMatch != null -> "与你选过的「${historicalMatch.name}」口味或类别相近"
                else -> null
            }

            val tasteScore = matches.values.sum() * 2 + preferredTags.size * 2 +
                if (historicalMatch != null) 1 else 0
            val score = tasteScore + (restaurant.rating?.div(2.0) ?: 0.0)
            RestaurantRecommendation(restaurant, score, reason)
        }.sortedWith(compareByDescending<RestaurantRecommendation> { it.score }
            .thenBy { it.restaurant.distanceMeters ?: Int.MAX_VALUE }
            .thenBy { it.restaurant.name })
    }

    private fun matchingTerms(text: String, terms: Map<String, List<String>>): Set<String> =
        terms.keys.filterTo(linkedSetOf()) { label -> terms.getValue(label).any { it in text } }

    private fun matchesName(name: String, text: String): Boolean {
        val value = name.trim()
        return value.isNotEmpty() && value in text
    }
}
