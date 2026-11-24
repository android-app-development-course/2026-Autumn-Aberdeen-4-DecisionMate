package com.decisionmate.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MealClassifierTest {
    private val classifier = MealClassifier.fromLines(File("src/main/assets/meal_categories.tsv").readLines())

    @Test fun recognizesKnownMealsAndCategories() {
        assertEquals(setOf("面食", "清淡", "蔬菜"), classifier.classify("番茄鸡蛋面"))
        assertEquals(setOf("点心"), classifier.classify("草莓蛋糕"))
        assertEquals(setOf("海鲜", "米饭"), classifier.classify("虾仁炒饭"))
    }

    @Test fun generalizesFromAnExampleToAnUnseenName() {
        assertEquals(setOf("肉类"), classifier.classify("现做鱼香肉丝"))
    }

    @Test fun supportsExplicitFlavorsAndTheirNegation() {
        assertTrue(classifier.classify("微辣鸡腿饭").containsAll(setOf("米饭", "肉类", "微辣", "辣")))
        assertFalse(classifier.classify("香辣鸡排饭不辣").any { it in setOf("辣", "微辣") })
    }

    @Test fun leavesAmbiguousNamesUnclassified() {
        assertTrue(classifier.classify("今日限定").isEmpty())
    }
}
