package com.decisionmate.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun ProfileScreen(model: DecisionViewModel) {
    val account = model.account
    Surface(shape = RoundedCornerShape(16.dp), color = Panel, contentColor = Ink) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(Mark.PROFILE, Blush, Terracotta, 52)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        account?.let { "你好，${it.name}" } ?: "访客模式",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        account?.email ?: "登录后可使用独立的本机账号记录。",
                        color = Muted, style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (account == null) {
                ActionButton(
                    "登录 / 注册", { model.openAuth(Screen.LOGIN) },
                    colors = ButtonDefaults.buttonColors(containerColor = Blush, contentColor = Terracotta)
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Pill("邮箱未验证", Blush) }
                    FilledTonalButton(onClick = model::logout, enabled = !model.authBusy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (model.authBusy) "正在退出…" else "退出登录")
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ProfileCount("${model.data.options.size}", "餐食备选", Modifier.weight(1f))
                ProfileCount("${model.data.history.size}", "用餐记录", Modifier.weight(1f))
                ProfileCount("${model.data.preferences.size}", "口味偏好", Modifier.weight(1f))
            }
        }
    }
    Surface(
        onClick = { model.screen = Screen.HISTORY },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Panel,
        contentColor = Ink
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconTile(Mark.HISTORY)
            Column(Modifier.weight(1f)) {
                Text("历史记录", style = MaterialTheme.typography.titleMedium)
                Text("查看以往的选择和用餐反馈", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            AppIcon(Mark.NEXT, tint = Terracotta)
        }
    }
    PreferencesContent(model)
}

@Composable
private fun ProfileCount(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
internal fun LoginScreen(model: DecisionViewModel) {
    var password by remember { mutableStateOf("") }
    val name = model.loginName
    var seconds by remember(name) { mutableIntStateOf(model.lockSeconds(name)) }
    LaunchedEffect(name, model.authBusy) {
        seconds = model.lockSeconds(name)
        while (seconds > 0) {
            delay(1000)
            seconds = model.lockSeconds(name)
        }
    }

    PageHeading("欢迎回来", "登录后查看这个账号的备选、历史和口味。")
    PanelCard {
        AccountInput(name, { model.updateLoginName(it.take(30)) }, "用户名", enabled = !model.authBusy)
        AccountInput(password, { password = it.take(64) }, "密码", KeyboardType.Password, !model.authBusy)
        TextButton(
            onClick = { model.openAuth(Screen.RECOVERY) }, enabled = !model.authBusy,
            modifier = Modifier.align(Alignment.End)
        ) { Text("忘记密码？") }

        if (model.registeredName == name) Text("注册成功，请登录。", color = Terracotta)
        if (model.authError.isNotEmpty() && seconds == 0) AccountError(model.authError)
        if (seconds > 0) AccountError("已输错三次，${seconds} 秒后可以重试。")

        ActionButton(
            if (model.authBusy) "正在登录…" else "登录",
            onClick = {
                model.login(password)
                password = ""
            },
            enabled = name.isNotBlank() && password.isNotEmpty() && !model.authBusy && seconds == 0
        )
    }
    OutlinedButton(
        onClick = { model.openAuth(Screen.REGISTER) }, enabled = !model.authBusy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) { Text("注册账号") }
}

@Composable
internal fun RegisterScreen(model: DecisionViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val complete = name.isNotBlank() && email.isNotBlank() && password.isNotEmpty() && confirmation.isNotEmpty()

    PageHeading("创建本机账号", "访客和各个账号的用餐记录分别保存。")
    PanelCard {
        AccountInput(name, { name = it.take(30) }, "用户名", enabled = !model.authBusy)
        AccountInput(email, { email = it.take(254) }, "邮箱", KeyboardType.Email, !model.authBusy)
        AccountInput(password, { password = it.take(64) }, "密码（6 至 64 个字符）", KeyboardType.Password, !model.authBusy)
        AccountInput(confirmation, { confirmation = it.take(64) }, "确认密码", KeyboardType.Password, !model.authBusy)
        if (model.authError.isNotEmpty()) AccountError(model.authError)
        ActionButton(
            if (model.authBusy) "正在注册…" else "注册",
            { model.register(name, email, password, confirmation) },
            enabled = complete && !model.authBusy
        )
    }
}

@Composable
internal fun RecoveryScreen(model: DecisionViewModel) {
    var email by rememberSaveable { mutableStateOf("") }
    PageHeading("找回密码", "使用注册时登记的邮箱验证身份。")
    PanelCard {
        AccountInput(email, { email = it.take(254) }, "登记邮箱", KeyboardType.Email)
        ActionButton("发送验证码", {}, enabled = false, mark = null)
        Text("本机账号暂不支持邮箱验证和密码重置。", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { model.openAuth(Screen.LOGIN) }) { Text("返回登录") }
}

@Composable
private fun AccountInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true
) {
    val password = keyboardType == KeyboardType.Password
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
    )
}

@Composable
private fun AccountError(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}
