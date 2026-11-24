package com.decisionmate.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun HomeScreen(model: DecisionViewModel) {
    PageHeading("让每一餐都更好选", "按你的偏好开始，也可以和朋友一起决定。")
    MealHero("今天吃什么？", if (model.data.options.isEmpty()) "添加想吃的，选出这一餐。" else "从 ${model.data.options.size} 个备选中选一餐。") {
        ActionButton("帮我决定", { model.openOptions() }, modifier = Modifier.wrapContentWidth())
    }
    HomeRow(Mark.FILTER, "排除不想要的", "先去掉今天不想吃的口味和食材", Sand) {
        model.openConditions(fromHome = true)
    }
    HomeRow(Mark.GROUP, "一起决定", "邀请朋友加入房间投票", MistBlue) { model.screen = Screen.GROUP }
    val latestExample = if (model.account == null && model.data.history.isEmpty()) guestExampleHistory.first() else null
    val latest = model.data.history.firstOrNull() ?: latestExample
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        SectionTitle("历史记录")
        TextButton({ model.openHistoryFromHome() }) { Text("查看记录") }
    }
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Mark.HISTORY, Blush, Terracotta, 40)
            Column(Modifier.weight(1f)) {
                Text(latest?.option?.name ?: "还没有用餐记录", style = MaterialTheme.typography.titleMedium)
                val detail = if (latest == null) "接受推荐后，你的选择会出现在这里。"
                    else latest.rating?.let { "评分 $it / 5" } ?: "等待评价"
                Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (latestExample != null) Pill("示例", Sand)
        }
    }
}

@Composable
private fun HomeRow(mark: Mark, title: String, detail: String, color: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Outline), color = Panel, contentColor = Ink) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconTile(mark, color, Ink, 40)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            AppIcon(Mark.NEXT, tint = Terracotta)
        }
    }
}

@Composable
private fun PersonalProgress(conditions: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("备选项", if (conditions) Blush else Terracotta, if (conditions) Terracotta else Color.White)
        AppIcon(Mark.NEXT, tint = Terracotta)
        Pill("筛选条件", if (conditions) Terracotta else Blush, if (conditions) Color.White else Terracotta)
    }
}

@Composable
internal fun OptionsScreen(model: DecisionViewModel) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }

    PersonalProgress(conditions = false)
    PageHeading("准备备选项", "添加想比较的餐食，标签用于之后的筛选。")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { adding = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            AppIcon(Mark.PLUS)
            Spacer(Modifier.width(5.dp))
            Text("添加选项")
        }
        OutlinedButton(onClick = model::addExamples, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text("添加示例选项")
        }
    }
    if (model.data.options.isEmpty()) {
        EmptyCard(Mark.BOWL, "还没有备选项", "可以从示例开始，也可以填上自己想吃的。")
    } else {
        SectionTitle("我的备选", "${model.data.options.size} 个选项")
        model.data.options.forEach { option ->
            PanelCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Mark.BOWL, if (option.isExample) Sand else Blush, Terracotta, 40)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(option.name, style = MaterialTheme.typography.titleMedium)
                        Text(option.tags.joinToString(" · ").ifEmpty { "未添加标签" }, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    if (option.isExample) Pill("示例", Sand)
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { editingId = option.id }) { Text("编辑") }
                    TextButton(onClick = { deletingId = option.id }) { Text("删除") }
                }
            }
        }
    }
    val editing = model.data.options.find { it.id == editingId }
    if (adding || editing != null) {
        OptionDialog(editing, model::classifyMeal, onDismiss = { adding = false; editingId = null }) { option ->
            if (model.saveOption(option)) {
                adding = false
                editingId = null
                null
            } else {
                model.notice.also { model.notice = null }
            }
        }
    }
    model.data.options.find { it.id == deletingId }?.let { option ->
        ConfirmDelete("删除这个备选？", option.name, onDismiss = { deletingId = null }) {
            model.deleteOption(option.id)
            deletingId = null
        }
    }
}

@Composable
private fun OptionDialog(
    option: MealOption?,
    classify: suspend (String) -> Set<String>,
    onDismiss: () -> Unit,
    onSave: (MealOption) -> String?
) {
    var name by rememberSaveable(option?.id) { mutableStateOf(option?.name.orEmpty()) }
    var selectedByUser by rememberSaveable(option?.id) { mutableStateOf(ArrayList(option?.tags.orEmpty())) }
    var rejectedByUser by rememberSaveable(option?.id) { mutableStateOf(arrayListOf<String>()) }
    var error by remember { mutableStateOf<String?>(null) }
    val trimmedName = name.trim()
    val shouldClassify = trimmedName.length >= 2 && trimmedName != option?.name
    var classifiedName by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf(emptySet<String>()) }
    var classificationFailed by remember { mutableStateOf(false) }
    val pending = shouldClassify && classifiedName != trimmedName
    val currentSuggestions = if (shouldClassify && !pending) suggestions else emptySet()
    val tags = (currentSuggestions - rejectedByUser.toSet()) + selectedByUser
    LaunchedEffect(trimmedName, shouldClassify) {
        if (shouldClassify) {
            delay(300)
            classificationFailed = false
            suggestions = try {
                classify(trimmedName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                classificationFailed = true
                emptySet()
            }
            classifiedName = trimmedName
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (option == null) "添加用餐选项" else "编辑用餐选项") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name, { name = it.take(30); error = null }, label = { Text("餐食名称") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                val hint = when {
                    pending -> "正在识别餐食标签…"
                    shouldClassify && classificationFailed -> "暂时无法自动识别，可手动选择标签。"
                    shouldClassify && suggestions.isEmpty() -> "仅凭名称无法判断，请手动选择标签。"
                    currentSuggestions.isNotEmpty() -> "已预选建议标签，请按实际做法核对。"
                    option == null -> "输入菜名后自动建议标签。"
                    else -> "按实际做法调整标签。"
                }
                Text(hint, color = Muted)
                TagPicker(mealTags, tags) { next ->
                    val adjusted = when {
                        "辣" in tags && "辣" !in next -> next - "微辣"
                        "微辣" in next -> next + "辣"
                        else -> next
                    }
                    val added = adjusted - tags
                    val removed = tags - adjusted
                    selectedByUser = ArrayList(selectedByUser.toSet() + added - removed)
                    rejectedByUser = ArrayList(rejectedByUser.toSet() + removed - added)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !pending, onClick = {
                error = onSave(MealOption(option?.id ?: newId(), trimmedName, tags, option?.isExample ?: false))
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
internal fun ConditionsScreen(model: DecisionViewModel) {
    val rules = model.rules
    val options = model.data.options
    val eligible = DecisionEngine.eligibleOptions(options, rules).size
    var showOptions by rememberSaveable { mutableStateOf(false) }

    PageHeading("先排除不想要的", "选中今天不想吃的口味、食材或品类。")
    var category by rememberSaveable { mutableIntStateOf(0) }
    var addingWord by rememberSaveable { mutableStateOf(false) }
    var word by rememberSaveable { mutableStateOf("") }
    val taste = listOf("辣", "微辣", "清淡")
    val ingredients = listOf("蔬菜", "肉类", "海鲜", "水果")
    val categories = listOf(taste, ingredients, mealTags - taste.toSet() - ingredients.toSet())
    if (options.isEmpty()) {
        EmptyCard(Mark.BOWL, "还没有备选项", "先添加至少一个选项，筛选才有结果。")
    } else {
        PanelCard(MistBlue) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(Mark.FILTER, tint = Ink)
                AnimatedContent(
                    eligible, transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(100)) },
                    label = "候选数量"
                ) { count -> Text("${options.size} 个备选 · 剩余 $count 个", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
    PanelCard {
        SectionTitle("排除条件", "已选 ${rules.excludedTags.size + rules.excludedIds.size + rules.excludedWords.size} 项")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("口味", "食材", "品类").forEachIndexed { index, label ->
                SegmentedButton(category == index, { category = index }, SegmentedButtonDefaults.itemShape(index, 3)) { Text(label) }
            }
        }
        TagPicker(categories[category], rules.excludedTags) { model.rules = rules.copy(excludedTags = it) }
        if (rules.excludedWords.isNotEmpty()) {
            TagPicker(rules.excludedWords.toList(), rules.excludedWords) { model.rules = rules.copy(excludedWords = it) }
        }
        TextButton({ addingWord = true }) { Text("＋ 自定义排除词") }
        if (addingWord) {
            AlertDialog(onDismissRequest = { addingWord = false }, title = { Text("自定义排除词") }, text = {
                OutlinedTextField(word, { word = it.take(30) }, label = { Text("例如：香菜") }, singleLine = true)
            }, confirmButton = { TextButton({
                model.rules = rules.copy(excludedWords = rules.excludedWords + word.trim())
                word = ""
                addingWord = false
            }, enabled = word.isNotBlank()) { Text("添加") } }, dismissButton = { TextButton({ addingWord = false }) { Text("取消") } })
        }
        if (options.isNotEmpty()) {
            TextButton(onClick = { showOptions = !showOptions }) {
                Text(if (showOptions) "收起备选项" else "排除具体选项" + if (rules.excludedIds.isEmpty()) "" else "（${rules.excludedIds.size}）")
            }
            AnimatedVisibility(showOptions) {
                Column {
                    options.forEach { option ->
                        val checked = option.id in rules.excludedIds
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox) {
                                val ids = model.rules.excludedIds
                                model.rules = model.rules.copy(excludedIds = if (it) ids + option.id else ids - option.id)
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked, onCheckedChange = null)
                            Spacer(Modifier.width(10.dp))
                            Text(option.name)
                        }
                    }
                }
            }
        }
    }
    PanelCard {
        SectionTitle("更想吃什么", "选填。排除条件优先。")
        TagPicker(mealTags, rules.preferredTags) { model.rules = rules.copy(preferredTags = it) }
    }
    if (rules != DecisionRules()) {
        TextButton(onClick = model::resetRules) { Text("清空本次条件") }
    }
}

@Composable
internal fun PersonalFooter(screen: Screen, model: DecisionViewModel) {
    Surface(color = Panel, shadowElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            if (screen == Screen.EDIT) {
                if (model.addingGroupOptions) {
                    ActionButton("返回一起决定", model::finishOptions)
                } else {
                    ActionButton("下一步：设置条件", model::finishOptions, model.data.options.isNotEmpty())
                }
            } else if (model.data.options.isEmpty()) {
                ActionButton("去添加备选项", { model.openOptions() }, mark = Mark.PLUS)
            } else {
                ActionButton("帮我决定", model::startDecision, mark = Mark.SHUFFLE)
            }
        }
    }
}

@Composable
internal fun ResultScreen(model: DecisionViewModel, onFeedback: (String) -> Unit) {
    val result = model.recommendations.getOrNull(model.resultIndex)
    if (result == null) {
        PageHeading("这次没有合适的选项", "所有备选都被当前条件排除了。")
        EmptyCard(Mark.FILTER, "可以再试一次", "增加备选项，或回到筛选页调整排除范围。")
        ActionButton("修改筛选条件", model::goBack)
        OutlinedButton(onClick = { model.openOptions() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("添加备选项")
        }
        return
    }
    PageHeading("我们找到了", "找到 ${model.recommendations.size} 个符合条件的选项")
    val reveal = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = reveal,
        enter = fadeIn(tween(380, delayMillis = 80)) + scaleIn(tween(420, delayMillis = 80), initialScale = 0.92f)
    ) {
        RecommendationCard(result)
    }
    PanelCard {
        SectionTitle("为什么是它？")
        Text(result.reason, color = Muted)
    }
    val acceptedId = model.acceptedId
    AnimatedVisibility(acceptedId != null) {
        PanelCard(MistBlue) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcon(Mark.CHECK, tint = Terracotta)
                Text("已保存，可在历史记录中补充或修改反馈。", fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (acceptedId == null) {
        ActionButton("就选这个，保存到历史", { model.accept()?.let(onFeedback) }, mark = Mark.CHECK)
        OutlinedButton(
            onClick = model::nextResult, enabled = model.resultIndex < model.recommendations.lastIndex,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("换一个合格选项") }
        if (model.resultIndex == model.recommendations.lastIndex) {
            Text("已看完所有合格选项。", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    } else {
        ActionButton("评价这次选择", { onFeedback(acceptedId) }, mark = null)
    }
    FilledTonalButton(onClick = { model.screen = Screen.MEAL_NEARBY }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        AppIcon(Mark.PIN)
        Spacer(Modifier.width(8.dp))
        Text("找附近能吃到的")
    }
}

@Composable
private fun RecommendationCard(result: Recommendation) {
    AnimatedContent(
        targetState = result,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            (fadeIn(tween(280)) + scaleIn(tween(360), initialScale = 0.96f) + slideInVertically(tween(360)) { it / 12 })
                .togetherWith(fadeOut(tween(125)))
        },
        label = "推荐卡片切换"
    ) { current ->
        MealHero(current.option.name, current.option.tags.joinToString(" · "),
            if (current.option.isExample) "符合本次条件 · 示例选项" else "符合本次条件")
    }
}
