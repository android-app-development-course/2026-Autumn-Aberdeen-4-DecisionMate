package com.decisionmate.app

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

@Composable
internal fun RoomScreen(model: DecisionViewModel, onFeedback: (String) -> Unit) {
    val session = model.room
    val room = session.view
    val context = LocalContext.current
    if (room == null) {
        var joining by rememberSaveable { mutableStateOf(false) }
        var nickname by rememberSaveable { mutableStateOf(model.account?.name.orEmpty()) }
        var code by rememberSaveable { mutableStateOf("") }
        var capacity by rememberSaveable { mutableIntStateOf(2) }
        var list by rememberSaveable { mutableStateOf(model.data.options.take(3).joinToString("\n") { it.name }) }
        val options = list.lineSequence().map(String::trim).filter(String::isNotBlank).distinct().toList()
        PageHeading("朋友一起选", "所有手机连同一 Wi-Fi，房主在投票期间保持应用运行。")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!joining, { joining = false }, { Text("创建房间") }, enabled = !session.busy)
            FilterChip(joining, { joining = true }, { Text("加入房间") }, enabled = !session.busy)
        }
        PanelCard {
            OutlinedTextField(nickname, { nickname = it.take(16) }, label = { Text("你的称呼（选填）") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            if (joining) {
                OutlinedTextField(code, { code = it.trim().take(40) }, label = { Text("房间码") },
                    singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.fillMaxWidth())
                ActionButton("加入并投票", { session.join(code, nickname) }, enabled = !session.busy && code.isNotBlank())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("参与人数（含房主）", Modifier.weight(1f))
                    TextButton({ capacity-- }, enabled = capacity > 2) { Text("−") }
                    Text("$capacity")
                    TextButton({ capacity++ }, enabled = capacity < 8) { Text("＋") }
                }
                OutlinedTextField(list, { list = it.take(960) }, label = { Text("本次备选，每行一个") },
                    supportingText = { Text("2 至 30 个不同选项，每项最多 30 字。") }, minLines = 2,
                    modifier = Modifier.fillMaxWidth())
                ActionButton("创建并邀请朋友", { session.create(nickname, options, capacity) },
                    enabled = !session.busy && options.size in 2..30 && options.all { it.length <= 30 })
            }
        }
    } else {
        var leaving by remember { mutableStateOf(false) }
        PageHeading("邀请大家选一餐", "在同一 Wi-Fi 下分享房间码，一人一票。")
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = Cocoa, contentColor = Panel) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("决策房间", style = MaterialTheme.typography.labelMedium)
                Text(session.code, style = MaterialTheme.typography.titleLarge)
                FilledTonalButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("房间码", session.code))
                    model.notice = "已复制房间码。"
                }, colors = ButtonDefaults.filledTonalButtonColors(containerColor = Panel, contentColor = Cocoa)) { Text("复制房间码") }
            }
        }
        PanelCard {
            SectionTitle("参与成员", "已加入 ${room.members.size} / ${room.capacity} 人 · 已提交 ${room.members.count { it.submitted }} 人")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                room.members.forEach { member ->
                    Pill("${member.name} · ${if (member.submitted) "已提交" else "待投票"}", if (member.submitted) Powder else Sand, Cocoa)
                }
            }
        }
        if (room.finished) {
            if (room.winners.isEmpty()) {
                EmptyCard(Mark.GROUP, "暂时没有共同选项", "每个选项都有人否决。可以增加备选，或主动调整自己的意见。")
            } else {
                PageHeading("我们找到了", if (room.winners.size > 1) "以下选项并列第一。" else "按全员可接受的最高分选出。")
                val eligible = room.tallies.filter { it.vetoes == 0 }
                if (eligible.isEmpty()) {
                    room.winners.forEach { winner -> PanelCard { Text(winner) } }
                } else {
                    val top = eligible.maxOf { it.score }
                    eligible.filter { it.score == top }.forEach { tally ->
                        val reason = "${tally.preferred} 人想选 · ${tally.accepted} 人可以接受"
                        MealHero(tally.option, reason, "全员可接受 · ${tally.score} 分") {
                            ActionButton("确认这餐", {
                                val meal = model.data.options.firstOrNull { it.name == tally.option }
                                    ?: MealOption(name = tally.option, tags = emptySet())
                                model.saveGroupChoice("${session.code}/${room.round}", meal, reason)?.let(onFeedback)
                            }, modifier = Modifier.wrapContentWidth(), mark = Mark.CHECK)
                        }
                    }
                }
            }
            if (room.tallies.isNotEmpty()) {
                PanelCard {
                    SectionTitle("本轮计票")
                    room.tallies.forEach { tally ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tally.option, Modifier.weight(1f))
                            Pill(if (tally.vetoes > 0) "${tally.vetoes} 票否决 · 已排除" else "${tally.score} 分", if (tally.vetoes > 0) Blush else MistBlue)
                        }
                    }
                }
            }
        }
        key(session.code, room.round) {
            var editing by rememberSaveable { mutableStateOf(false) }
            var submittedBefore by remember { mutableStateOf(room.myVotes) }
            LaunchedEffect(room.myVotes) {
                if (submittedBefore != room.myVotes) editing = false
                submittedBefore = room.myVotes
            }
            if (room.myVotes.isEmpty() || editing) {
                SectionTitle("我的意见", "想选得 2 分，可以接受得 1 分，不能接受会排除该项。")
                val choices = remember { mutableStateMapOf<String, Vote>().apply { putAll(room.myVotes) } }
                room.options.forEach { option ->
                    PanelCard {
                        Text(option, style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Vote.entries.forEach { vote ->
                                FilterChip(choices[option] == vote, { choices[option] = vote }, { Text(vote.label) })
                            }
                        }
                    }
                }
                ActionButton("提交我的投票", { session.vote(room.round, choices.toMap()) },
                    enabled = !session.busy && choices.size == room.options.size && choices.toMap() != room.myVotes)
            } else {
                if (!room.finished) Text("你的投票已提交，等大家到齐并提交后自动显示结果。")
                OutlinedButton({ editing = true }) { Text("调整我的投票") }
            }
        }
        if (session.isHost) {
            var newOption by rememberSaveable(room.round) { mutableStateOf("") }
            PanelCard {
                OutlinedTextField(newOption, { newOption = it.take(30) }, label = { Text("增加备选") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { session.add(newOption.trim()) }, enabled = !session.busy && newOption.isNotBlank()) {
                    Text("添加并请全员重新投票")
                }
            }
        }
        TextButton({ leaving = true }, enabled = !session.busy) { Text(if (session.isHost) "结束房间" else "退出房间") }
        if (leaving) ConfirmDelete(if (session.isHost) "结束本次房间？" else "退出本次房间？",
            if (session.isHost) "房间将关闭，所有成员的本轮选票会清除。" else "你的席位和选票将移除。",
            { leaving = false }, actionLabel = "确定") { leaving = false; session.leave() }
    }
    if (session.error.isNotBlank()) Text(session.error, color = MaterialTheme.colorScheme.error)
}
