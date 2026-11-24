package com.decisionmate.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun GroupSetupScreen(model: DecisionViewModel) {
    val options = model.data.options
    var pickedIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var participantCount by rememberSaveable { mutableIntStateOf(2) }
    val picked = options.filter { it.id in pickedIds }
    PageHeading("今天一起选", "各自在手机上投票，或使用一台手机轮流选。")
    ActionButton(if (model.room.view == null) "跨手机房间" else "返回我的房间", { model.screen = Screen.ROOM }, mark = Mark.GROUP)
    SectionTitle("同屏轮流投票")

    PanelCard(Blush) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Mark.GROUP, Panel)
            Column(Modifier.weight(1f)) {
                Text("参与人数", style = MaterialTheme.typography.titleMedium)
                Text("每人对所有选项表态", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = { participantCount-- }, enabled = participantCount > 2, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("−") }
            Text("$participantCount", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { participantCount++ }, enabled = participantCount < 8, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) { Text("+") }
        }
    }

    SectionTitle("本次备选", "至少选择两个选项。")
    if (options.size < 2) {
        EmptyCard(Mark.BOWL, "备选项还不够", "先添加两种餐食，再发起投票。")
        ActionButton("去添加备选项", { model.openOptions(forGroup = true) }, mark = Mark.PLUS)
    } else {
        TextButton(onClick = { model.openOptions(forGroup = true) }) { Text("管理备选") }
        PanelCard {
            options.forEach { option ->
                val checked = option.id in pickedIds
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox) {
                        pickedIds = ArrayList(if (it) pickedIds + option.id else pickedIds - option.id)
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Spacer(Modifier.width(10.dp))
                    Text(option.name, Modifier.weight(1f))
                    if (option.isExample) Pill("示例", Sand)
                }
            }
        }
        ActionButton("开始投票", { model.startGroup(picked, participantCount) }, enabled = picked.size >= 2)
    }
}

@Composable
internal fun GroupVoteScreen(model: DecisionViewModel) {
    val voterIndex = model.ballots.size
    if (voterIndex == model.groupSize) {
        PageHeading("投票已完成", "你可以查看结果，或请最后一位参与者重新投票。")
        ActionButton("查看共同结果", { model.screen = Screen.GROUP_RESULT })
        OutlinedButton(onClick = model::reviseLastBallot, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("最后一位重新投票")
        }
        return
    }
    LinearProgressIndicator(
        progress = { voterIndex.toFloat() / model.groupSize },
        modifier = Modifier.fillMaxWidth(),
        color = Terracotta,
        trackColor = Blush
    )
    AnimatedContent(
        targetState = voterIndex,
        transitionSpec = {
            (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { it / 10 }).togetherWith(fadeOut(tween(110)))
        },
        label = "投票交接"
    ) { index ->
        if (index < model.groupSize) {
            Ballot(
                round = model.groupRound,
                voterIndex = index,
                participantCount = model.groupSize,
                options = model.groupOptions,
                onSubmit = { votes -> if (index == model.ballots.size) model.submitBallot(votes) }
            )
        }
    }
}

@Composable
private fun Ballot(round: Int, voterIndex: Int, participantCount: Int, options: List<MealOption>, onSubmit: (Map<String, Vote>) -> Unit) {
    var choices by rememberSaveable(round, voterIndex) {
        mutableStateOf(arrayListOf<String>())
    }
    val votes = choices.associate { it.substringBefore(':') to Vote.valueOf(it.substringAfter(':')) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeading(
            "请第 ${voterIndex + 1} 位投票",
            "已提交 $voterIndex / $participantCount 人。请为每个选项选一个态度。"
        )
        options.forEach { option ->
            PanelCard {
                Text(option.name, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Vote.entries.forEach { vote ->
                        FilterChip(
                            selected = votes[option.id] == vote,
                            onClick = { choices = ArrayList(choices.filterNot { it.startsWith(option.id + ":") } + "${option.id}:${vote.name}") },
                            label = { Text(vote.label) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
        ActionButton(
            if (voterIndex == participantCount - 1) "提交并查看结果" else "提交，交给下一位",
            { onSubmit(votes) },
            enabled = votes.size == options.size
        )
    }
}

@Composable
internal fun GroupResultScreen(model: DecisionViewModel, onFeedback: (String) -> Unit) {
    val ranked = DecisionEngine.rankGroup(model.groupOptions, model.ballots)
    val best = ranked.firstOrNull()
    if (best == null) {
        PageHeading("暂时没有共同选项", "每个备选都至少有一票不能接受。")
        EmptyCard(Mark.GROUP, "增加备选，再一起选", "也可以请最后一位主动重新投票。")
        ActionButton("重新设置备选", { model.screen = Screen.GROUP })
        OutlinedButton(onClick = model::reviseLastBallot, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("最后一位重新投票")
        }
        return
    }

    val winners = ranked.takeWhile { it.score == best.score }
    PageHeading("我们找到了", "${model.ballots.size} 人已投票，${ranked.size} 个选项获得全员接受。")
    winners.forEach { choice ->
        val reason = "${choice.preferredCount} 人想选 · ${model.groupSize - choice.preferredCount} 人可以接受"
        MealHero(choice.option.name, reason, "全员可接受 · ${choice.score} 分") {
            ActionButton("确认这餐", {
                model.saveGroupChoice(model.groupSessionId, choice.option, reason)?.let(onFeedback)
            }, modifier = Modifier.wrapContentWidth(), mark = Mark.CHECK)
        }
    }
    if (winners.size > 1) Text("这些选项并列第一，可以由大家确认最后选哪一个。", color = Muted)
    PanelCard {
        SectionTitle("计分规则")
        Text("想选得 2 分，可以接受得 1 分。收到一票不能接受的选项会被排除。", color = Muted)
    }
    ActionButton("返回首页", { model.screen = Screen.HOME })
}
