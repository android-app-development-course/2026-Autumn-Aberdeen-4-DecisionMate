package com.decisionmate.app

import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/** 根据已标注的菜名学习字符特征权重，用近邻投票估计陌生菜名的标签。 */
internal class MealClassifier private constructor(samples: Map<String, Set<String>>) {
    private data class Example(val vector: Map<String, Double>, val tags: Set<String>)
    private data class Neighbor(val similarity: Double, val tags: Set<String>)

    private val exact = samples
    private val idf = samples.keys.flatMap { terms(it).keys }.groupingBy { it }.eachCount()
        .mapValues { (_, count) -> inverseFrequency(samples.size, count) }
    private val unknownWeight = inverseFrequency(samples.size, 0)
    private val examples = samples.map { (name, tags) -> Example(vector(name), tags) }

    fun classify(name: String): Set<String> {
        val normalized = normalize(name)
        if (normalized.length < 2) return emptySet()
        val labels = exact[normalized] ?: predict(normalized)
        val explicit = nameTags(normalized)
        val result = labels + explicit
        return result - labelConflicts(normalized)
    }

    private fun predict(name: String): Set<String> {
        val query = vector(name)
        val nearest = examples.map { example ->
            Neighbor(query.entries.sumOf { (term, weight) -> weight * (example.vector[term] ?: 0.0) }, example.tags)
        }.filter { it.similarity >= 0.28 }.sortedByDescending { it.similarity }.take(5)
        if (nearest.isEmpty()) return emptySet()

        val total = nearest.sumOf { it.similarity * it.similarity }
        return mealTags.filterTo(linkedSetOf()) { tag ->
            val matches = nearest.filter { tag in it.tags }
            val weight = matches.sumOf { it.similarity * it.similarity } / total
            val flavor = tag in tasteTags
            val minimumSimilarity = if (flavor) 0.69 else 0.56
            matches.any { it.similarity >= minimumSimilarity } && weight >= 0.58
        }
    }

    private fun vector(name: String): Map<String, Double> {
        val weights = terms(name).mapValues { (term, count) ->
            val lengthWeight = if (term.length == 1) 0.55 else 1.0
            (1.0 + ln(count.toDouble())) * (idf[term] ?: unknownWeight) * lengthWeight
        }
        val norm = sqrt(weights.values.sumOf { it * it })
        return weights.mapValues { (_, weight) -> weight / norm }
    }

    private fun nameTags(name: String): Set<String> = buildSet {
        directTerms.forEach { (tag, words) ->
            if (words.any { it in name }) add(tag)
        }
        if (name.endsWith("面") || name.endsWith("面条")) add("面食")
        if (name.endsWith("饭") || name.endsWith("饭团")) add("米饭")
        if (listOf("汤", "粥", "羹").any(name::endsWith)) add("汤羹")
        if ("微辣" in this) add("辣")
    }

    private fun labelConflicts(name: String): Set<String> = buildSet {
        if (listOf("不辣", "无辣", "免辣", "不要辣", "去辣").any { it in name }) {
            add("辣")
            add("微辣")
        }
        if (listOf("重辣", "特辣", "爆辣", "中辣").any { it in name }) add("微辣")
    }

    companion object {
        private val tasteTags = setOf("辣", "微辣", "清淡")
        private val directTerms = mapOf(
            "面食" to listOf("拉面", "拌面", "凉面", "挂面", "汤面", "刀削面", "炒面", "馒头", "包子", "饺子", "馄饨", "云吞", "意面", "通心粉"),
            "米饭" to listOf("米饭", "盖饭", "拌饭", "炒饭", "焖饭", "寿司", "煲仔饭", "石锅饭"),
            "辣" to listOf("麻辣", "香辣", "酸辣", "微辣", "中辣", "重辣", "特辣", "爆辣", "剁椒", "泡椒", "辣椒"),
            "微辣" to listOf("微辣"),
            "火锅" to listOf("火锅", "涮锅", "涮羊肉"),
            "烧烤" to listOf("烧烤", "烤串", "烤肉", "烤翅", "肉串"),
            "蔬菜" to listOf("蔬菜", "青菜", "油麦菜", "生菜", "空心菜", "娃娃菜", "西兰花", "菠菜"),
            "肉类" to listOf("牛肉", "猪肉", "羊肉", "鸡肉", "鸭肉", "鸡丁", "鸡排", "鸡腿", "鸡翅", "鸡丝", "鸡块", "排骨", "叉烧", "腊肠", "烧鹅", "烤鸭", "五花肉"),
            "海鲜" to listOf("海鲜", "大虾", "虾仁", "明虾", "基围虾", "龙虾", "螃蟹", "梭子蟹", "生蚝", "牡蛎", "鱿鱼", "鲍鱼", "蛤蜊", "扇贝", "鳕鱼", "带鱼"),
            "点心" to listOf("面包", "蛋糕", "饼干", "泡芙", "蛋挞", "桃酥", "布丁", "司康"),
            "水果" to listOf("水果", "鲜果", "果盘", "果切"),
            "饮品" to listOf("奶茶", "咖啡", "拿铁", "美式", "气泡水", "果汁", "奶昔", "豆浆", "柠檬茶", "果茶")
        )

        private fun inverseFrequency(size: Int, count: Int) = ln((size + 1.0) / (count + 1.0)) + 1.0

        private fun normalize(name: String) = name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

        private fun terms(name: String): Map<String, Int> = buildList {
            name.forEachIndexed { index, char ->
                add(char.toString())
                if (index + 1 < name.length) add(name.substring(index, index + 2))
            }
        }.groupingBy { it }.eachCount()

        fun fromLines(lines: List<String>): MealClassifier {
            val entries = lines.filter { it.isNotBlank() && !it.startsWith("#") }.associate { line ->
                val fields = line.split('\t', limit = 2)
                normalize(fields[0]) to fields[1].split('、').toSet()
            }
            require(entries.isNotEmpty() && entries.values.all { mealTags.containsAll(it) })
            return MealClassifier(entries)
        }
    }
}
