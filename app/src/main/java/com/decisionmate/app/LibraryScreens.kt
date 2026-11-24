package com.decisionmate.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun HistoryScreen(model: DecisionViewModel, onFeedback: (String) -> Unit) {
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    PageHeading("选择足迹", "回看选过什么，也可以补上用餐感受。")
    if (model.data.history.isEmpty() && model.account != null) {
        EmptyCard(Mark.HISTORY, "还没有选择记录", "接受推荐后，这一餐就会记录在这里。")
        ActionButton("做一次选择", { model.openOptions() })
    }
    model.data.history.forEach { record ->
        HistoryRecordCard(record) {
            Row {
                TextButton(onClick = { onFeedback(record.id) }) { Text(if (record.rating == null) "留下反馈" else "修改反馈") }
                TextButton(onClick = { deletingId = record.id }) { Text("删除记录") }
            }
        }
    }
    if (model.account == null) {
        SectionTitle("示例历史")
        guestExampleHistory.forEach { record -> HistoryRecordCard(record, isExample = true) }
    }
    model.data.history.find { it.id == deletingId }?.let { record ->
        ConfirmDelete("删除这条历史？", "这条反馈产生的偏好也会一起删除。", onDismiss = { deletingId = null }) {
            model.deleteHistory(record.id)
            deletingId = null
        }
    }
}

@Composable
private fun HistoryRecordCard(record: DecisionRecord, isExample: Boolean = false, actions: (@Composable () -> Unit)? = null) {
    PanelCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Mark.BOWL, Sand)
            Column(Modifier.weight(1f)) {
                Text(record.option.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    SimpleDateFormat("MM月dd日 HH:mm", Locale.SIMPLIFIED_CHINESE).format(Date(record.createdAt)),
                    color = Muted, style = MaterialTheme.typography.bodySmall
                )
            }
            val ratingLabel = record.rating?.let { if (isExample) "示例评分 $it / 5" else "我的评价 $it / 5" } ?: "待评价"
            Pill(ratingLabel, if (record.rating == null) Blush else MistBlue)
        }
        record.place?.let { place ->
            if (place.name != record.option.name) Text(place.name, style = MaterialTheme.typography.titleMedium)
            Text(listOfNotNull(place.cuisine, place.mapRating?.let { "高德评分 $it" } ?: "暂无高德评分")
                .joinToString(" · "), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Text(record.reason, color = Muted)
        val exclusions = record.excludedTags + record.excludedNames
        if (exclusions.isNotEmpty()) Text("当时排除 ${exclusions.joinToString("、")}", style = MaterialTheme.typography.bodySmall, color = Muted)
        if (record.feedback.isNotBlank()) Text(record.feedback)
        if (record.feedbackTags.isNotEmpty()) Pill(record.feedbackTags.joinToString(" · "))
        actions?.invoke()
    }
}

@Composable
internal fun FeedbackDialog(record: DecisionRecord, onDismiss: () -> Unit, onSave: (Int, String, Set<String>) -> Unit) {
    var rating by rememberSaveable(record.id) { mutableIntStateOf(record.rating ?: 0) }
    var text by rememberSaveable(record.id) { mutableStateOf(record.feedback) }
    var tags by rememberSaveable(record.id) { mutableStateOf(ArrayList(record.feedbackTags)) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { AppIcon(Mark.BACK, "返回") }
                    Text("反馈与偏好", style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PageHeading("这次合口味吗？", record.option.name)
                    PanelCard {
                        SectionTitle("用餐感受")
                        val sentiment = when (rating) { 4, 5 -> "喜欢"; 3 -> "一般"; 1, 2 -> "不喜欢"; else -> null }
                        val values = linkedMapOf("喜欢" to 5, "一般" to 3, "不喜欢" to 1)
                        TagPicker(values.keys.toList(), setOfNotNull(sentiment)) { next ->
                            (next - setOfNotNull(sentiment)).firstOrNull()?.let { rating = values.getValue(it) }
                        }
                        Text("评分（1 至 5 分）", style = MaterialTheme.typography.bodySmall, color = Muted)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            (1..5).forEach { score ->
                                SegmentedButton(rating == score, { rating = score },
                                    SegmentedButtonDefaults.itemShape(score - 1, 5), icon = {}) { Text(score.toString()) }
                            }
                        }
                    }
                    OutlinedTextField(text, { text = it.take(300) }, label = { Text("一句反馈（可选，最多 300 字）") },
                        minLines = 2, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                    PanelCard(Blush) {
                        SectionTitle("更新口味偏好")
                        val description = when (rating) {
                            1, 2 -> "以后会降低这道菜和所选标签的推荐权重。"
                            3 -> "这次只记录感受，偏好权重保持中立。"
                            4, 5 -> "以后会优先推荐这道菜和所选标签。"
                            else -> "选择评分后，可以查看它对推荐的影响。"
                        }
                        Text(description, color = Muted)
                        if (record.option.tags.isNotEmpty()) {
                            TagPicker(record.option.tags.toList(), tags.toSet()) { tags = ArrayList(it) }
                        }
                    }
                }
                ActionButton("保存反馈", { onSave(rating, text, tags.toSet()) }, enabled = rating in 1..5, mark = Mark.CHECK)
                TextButton(onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("稍后评价") }
            }
        }
    }
}

@Composable
internal fun PreferencesContent(model: DecisionViewModel) {
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    SectionTitle("口味偏好", "分数越高越喜欢。筛选时，明确排除优先。")
    ActionButton("添加偏好标签", { showAdd = true }, mark = Mark.PLUS)
    if (model.data.preferences.isEmpty()) {
        EmptyCard(Mark.SETTINGS, "还没有口味偏好", "手动添加标签，或在历史记录里为选过的餐食评分。")
    }
    model.data.preferences.forEach { preference ->
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preference.value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                val weight = if (preference.weight > 0) "+${preference.weight}" else preference.weight.toString()
                Pill(weight, if (preference.weight >= 0) MistBlue else Sand)
            }
            Text(
                "${if (preference.kind == PreferenceKind.TAG) "标签" else "餐食"} · ${if (preference.sourceHistoryId == null) "手动设置" else "用餐反馈"}",
                color = Muted, style = MaterialTheme.typography.bodySmall
            )
            Row {
                TextButton(onClick = { model.savePreference(preference.copy(weight = preference.weight - 1)) }, enabled = preference.weight > -5) { Text("降低") }
                TextButton(onClick = { model.savePreference(preference.copy(weight = preference.weight + 1)) }, enabled = preference.weight < 5) { Text("提高") }
                TextButton(onClick = { model.deletePreference(preference.id) }) { Text("删除") }
            }
        }
    }
    if (model.data.preferences.isNotEmpty()) TextButton(onClick = { clearing = true }) { Text("清空全部偏好") }
    PanelCard {
        SectionTitle("关于与数据")
        Text("DecisionMate · 第四组。用餐记录及口味偏好保存在这台设备上。", color = Muted)
    }
    if (showAdd) {
        var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("添加喜欢的标签") },
            text = { TagPicker(mealTags, selected.toSet()) { selected = ArrayList(it) } },
            confirmButton = {
                TextButton(onClick = {
                    if (model.addPreferences(selected.toSet())) showAdd = false
                }, enabled = selected.isNotEmpty()) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("取消") } }
        )
    }
    if (clearing) {
        ConfirmDelete("清空全部偏好？", "修改并重新保存用餐反馈时，会重新计算对应偏好。", onDismiss = { clearing = false }, actionLabel = "清空") {
            model.clearPreferences()
            clearing = false
        }
    }
}

@Composable
internal fun ConfirmDelete(title: String, detail: String, onDismiss: () -> Unit, actionLabel: String = "删除", onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(actionLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
