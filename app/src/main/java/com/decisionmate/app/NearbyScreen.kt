package com.decisionmate.app

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import java.util.Locale

private sealed interface NearbyState {
    data object Idle : NearbyState
    data object Loading : NearbyState
    data object PermissionDenied : NearbyState
    data class Failed(val message: String) : NearbyState
    data class Ready(val restaurants: List<Restaurant>) : NearbyState
}

@Composable
internal fun NearbyScreen(model: DecisionViewModel, active: Boolean, meal: MealOption? = null) {
    val context = LocalContext.current
    val service = remember(context) { NearbyRestaurants(context.applicationContext, BuildConfig.AMAP_WEB_SERVICE_KEY) }
    var radius by rememberSaveable { mutableIntStateOf(3_000) }
    var state by remember { mutableStateOf<NearbyState>(NearbyState.Idle) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        state = if (grants.values.any { it }) NearbyState.Loading else NearbyState.PermissionDenied
    }
    LaunchedEffect(active, state == NearbyState.Loading) {
        if (!active || state != NearbyState.Loading) return@LaunchedEffect
        state = try {
            NearbyState.Ready(service.search(radius, meal))
        } catch (error: NearbySearchException) {
            NearbyState.Failed(error.message.orEmpty())
        }
    }

    meal?.let { SectionTitle("附近哪里能吃到「${it.name}」", "按店名、分类和特色匹配，具体菜单请向门店确认。") }
    val loading = state == NearbyState.Loading
    var adjustingRange by remember { mutableStateOf(false) }
    val compact = state is NearbyState.Ready && !adjustingRange
    Surface(shape = RoundedCornerShape(16.dp), color = Panel, contentColor = Ink) {
        Column(
            Modifier.fillMaxWidth().animateContentSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppIcon(Mark.PIN, tint = Terracotta)
                Text("搜索范围", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (state is NearbyState.Ready) {
                    TextButton(onClick = { adjustingRange = !adjustingRange }) {
                        Text(if (compact) "${radius / 1_000} 公里 · 调整" else "收起", color = Terracotta)
                    }
                }
            }
            if (service.isConfigured && !compact) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper)
                        .padding(3.dp).selectableGroup()
                ) {
                    listOf(1_000, 3_000, 5_000).forEach { meters ->
                        val selected = meters == radius
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                .background(if (selected) Panel else Color.Transparent)
                                .selectable(selected, enabled = !loading, role = Role.RadioButton) {
                                    if (!selected) {
                                        radius = meters
                                        state = NearbyState.Idle
                                    }
                                }.heightIn(min = 48.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("${meters / 1_000} 公里", color = if (selected) Terracotta else Ink) }
                    }
                }
                ActionButton(
                    if (loading) "正在定位并搜索…" else "搜索附近餐厅",
                    onClick = {
                        adjustingRange = false
                        if (context.canUseNearbyLocation()) state = NearbyState.Loading
                        else permission.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
                    },
                    enabled = !loading, mark = Mark.PIN
                )
                Text("搜索时向高德发送位置和本次搜索词。历史和个人偏好仅在本机使用。", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (!service.isConfigured) {
        EmptyCard(Mark.PIN, "附近搜索暂未启用", "当前安装包尚未配置高德地图服务。")
        return
    }

    when (val result = state) {
        NearbyState.Idle -> Unit
        NearbyState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        NearbyState.PermissionDenied -> PanelCard(Blush) {
            SectionTitle("需要位置权限", "允许应用在使用期间获取位置，即可查找附近餐厅。")
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }) { Text("打开权限设置") }
        }
        is NearbyState.Failed -> EmptyCard(Mark.PIN, "暂时无法搜索附近餐厅", result.message)
        is NearbyState.Ready -> {
            val rules = model.rules
            val data = model.data
            val recommendations = remember(result.restaurants, data, rules, meal) {
                RestaurantRanking.rank(result.restaurants, data, rules, meal)
            }
            if (recommendations.isEmpty()) {
                val filtered = result.restaurants.isNotEmpty()
                EmptyCard(
                    Mark.FILTER,
                    if (meal != null) "没有找到符合本次条件的餐厅" else if (filtered) "候选餐厅已按排除条件筛掉" else "这个范围内没有找到餐厅",
                    if (filtered) "可以扩大搜索范围，或在个人用餐中修改筛选条件。" else "可以扩大搜索范围后再试。"
                )
            } else {
                var focusId by rememberSaveable(meal?.id, radius) { mutableStateOf<String?>(null) }
                val index = recommendations.indexOfFirst { it.restaurant.id == focusId }.coerceAtLeast(0)
                val focus = recommendations[index]
                SectionTitle("这家可以试试", "共 ${recommendations.size} 家符合条件")
                if (rules.excludedIds.isNotEmpty() || rules.excludedTags.isNotEmpty() || rules.excludedWords.isNotEmpty()) {
                    Text("已按商家资料筛选。具体食材请向门店核对。", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                val focusCard = remember { BringIntoViewRequester() }
                val scope = rememberCoroutineScope()
                RestaurantCard(focus, modifier = Modifier.bringIntoViewRequester(focusCard),
                    onChoose = { model.chooseRestaurant(focus, meal != null) },
                    onNext = if (recommendations.size == 1) null else ({
                        focusId = recommendations[(index + 1) % recommendations.size].restaurant.id
                    }),
                    openMap = {
                        val target = "https://uri.amap.com/marker".toUri().buildUpon()
                            .appendQueryParameter("poiid", focus.restaurant.id)
                            .appendQueryParameter("src", "DecisionMate").appendQueryParameter("callnative", "1").build()
                        try { context.startActivity(Intent(Intent.ACTION_VIEW, target)) }
                        catch (_: ActivityNotFoundException) { model.notice = "设备上没有可打开高德地图的应用。" }
                    }
                )
                if (recommendations.size > 1) {
                    SectionTitle("其他候选")
                    PanelCard {
                        recommendations.filter { it.restaurant.id != focus.restaurant.id }.forEach { other ->
                            TextButton(onClick = {
                                focusId = other.restaurant.id
                                scope.launch { focusCard.bringIntoView() }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text(other.restaurant.name, color = Ink, style = MaterialTheme.typography.titleMedium)
                                    Text(listOfNotNull(RestaurantRanking.cuisineLabel(other.restaurant.category, other.restaurant.name),
                                        other.restaurant.distanceMeters?.let(::formatDistance)).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                                AppIcon(Mark.NEXT, tint = Muted)
                            }
                        }
                    }
                }
                Text("餐厅信息和评分由高德地图提供。距离以查询时的定位为准。", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RestaurantCard(recommendation: RestaurantRecommendation, modifier: Modifier, onChoose: () -> Unit, onNext: (() -> Unit)?, openMap: () -> Unit) {
    val restaurant = recommendation.restaurant
    Surface(
        modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = Panel, contentColor = Ink
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(restaurant.name, style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val score = restaurant.rating?.let { String.format(Locale.CHINA, "%.1f", it) }
                Pill(score?.let { "★ $it 高德评分" } ?: "暂无高德评分", if (score == null) Paper else Blush, Ink)
                Pill(RestaurantRanking.cuisineLabel(restaurant.category, restaurant.name) ?: "菜系未提供", Paper, Ink)
            }
            Text(recommendation.reason ?: "综合口味匹配和高德评分排序，同分时距离较近的优先。", color = Terracotta, style = MaterialTheme.typography.bodyMedium)
            restaurant.address?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                restaurant.distanceMeters?.let { Text(formatDistance(it), style = MaterialTheme.typography.labelMedium) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = openMap) { Text("在高德查看") }
            }
            ActionButton("就去这家", onChoose, mark = Mark.CHECK)
            onNext?.let { TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("换一家") } }
        }
    }
}

private fun formatDistance(meters: Int): String =
    if (meters < 1_000) "$meters 米" else String.format(Locale.CHINA, "%.1f 公里", meters / 1_000.0)
