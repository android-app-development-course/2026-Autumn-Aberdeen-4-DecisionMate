package com.decisionmate.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Paper = Color(0xFFF7F2EA)
internal val Panel = Color(0xFFFFFCF7)
internal val Ink = Color(0xFF241F1F)
internal val Muted = Color(0xFF70665F)
internal val Terracotta = Color(0xFF913A33)
internal val Blush = Color(0xFFF1DFD6)
internal val MistBlue = Color(0xFFDFEAF1)
internal val Sand = Color(0xFFEFE8DE)
internal val Cocoa = Color(0xFF342323)
internal val Powder = Color(0xFFA8C4D9)
internal val designEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal val Outline = Color(0xFFE2D5C9)

private val typography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 35.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 35.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 17.sp)
)

@Composable
internal fun DecisionMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Terracotta, onPrimary = Color.White, secondary = Color(0xFF475D78),
            secondaryContainer = Blush, onSecondaryContainer = Ink, tertiaryContainer = MistBlue,
            onTertiaryContainer = Ink, background = Paper, onBackground = Ink, surface = Panel,
            onSurface = Ink, onSurfaceVariant = Muted, outline = Color(0xFF897970),
            surfaceContainer = Panel, surfaceContainerHigh = Panel, surfaceContainerHighest = Paper,
            primaryContainer = Blush, onPrimaryContainer = Ink, outlineVariant = Outline
        ),
        typography = typography,
        content = content
    )
}

internal enum class Mark { HOME, PIN, HISTORY, SETTINGS, PROFILE, BACK, NEXT, PLUS, FILTER, GROUP, CHECK, SHUFFLE, BOWL }

@Composable
internal fun AppIcon(mark: Mark, description: String? = null, tint: Color = LocalContentColor.current) {
    val modifier = Modifier.size(22.dp)
    Canvas(if (description == null) modifier else modifier.semantics { contentDescription = description }) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            fun line(x: Float, y: Float, tx: Float, ty: Float) =
                drawLine(tint, Offset(x, y), Offset(tx, ty), 1.75f, StrokeCap.Round)
            fun path(vararg points: Pair<Float, Float>) {
                val outline = Path()
                outline.moveTo(points[0].first, points[0].second)
                points.drop(1).forEach { outline.lineTo(it.first, it.second) }
                drawPath(outline, tint, style = Stroke(1.75f, cap = StrokeCap.Round))
            }
            fun ring(x: Float, y: Float, radius: Float) =
                drawCircle(tint, radius, Offset(x, y), style = Stroke(1.65f))
            when (mark) {
                Mark.HOME -> path(3f to 11f, 12f to 3.5f, 21f to 11f, 19f to 11f, 19f to 20f, 5f to 20f, 5f to 11f)
                Mark.PIN -> {
                    drawArc(tint, 158f, 224f, false, Offset(5f, 3f), Size(14f, 14f), style = Stroke(1.75f))
                    path(5.5f to 12.6f, 12f to 21f, 18.5f to 12.6f)
                    ring(12f, 10f, 2.5f)
                }
                Mark.HISTORY -> {
                    ring(12f, 12f, 8.5f)
                    path(12f to 7f, 12f to 12f, 15.5f to 14f)
                }
                Mark.PROFILE -> {
                    ring(12f, 7.5f, 3.5f)
                    drawArc(tint, 180f, 180f, false, Offset(4.5f, 14f), Size(15f, 9f), style = Stroke(1.65f))
                }
                Mark.SETTINGS -> {
                    line(4f, 7f, 20f, 7f)
                    line(4f, 17f, 20f, 17f)
                    drawCircle(tint, 2.4f, Offset(9f, 7f))
                    drawCircle(tint, 2.4f, Offset(15f, 17f))
                }
                Mark.BACK -> {
                    path(11f to 6f, 5f to 12f, 11f to 18f)
                }
                Mark.NEXT -> {
                    path(13f to 6f, 19f to 12f, 13f to 18f)
                }
                Mark.PLUS -> {
                    line(12f, 5f, 12f, 19f)
                    line(5f, 12f, 19f, 12f)
                }
                Mark.FILTER -> path(3f to 5f, 21f to 5f, 15f to 12f, 15f to 17f, 9f to 20f, 9f to 12f, 3f to 5f)
                Mark.GROUP -> {
                    ring(9f, 8f, 3f)
                    ring(17f, 9f, 2.2f)
                    drawArc(tint, 180f, 180f, false, Offset(3f, 13f), Size(12f, 9f), style = Stroke(1.7f))
                    drawArc(tint, 254f, 106f, false, Offset(13f, 13f), Size(8f, 9f), style = Stroke(1.7f))
                }
                Mark.CHECK -> path(5f to 12f, 10f to 17f, 20f to 7f)
                Mark.SHUFFLE -> {
                    path(4f to 6f, 8f to 6f, 16f to 18f, 20f to 18f)
                    path(4f to 18f, 8f to 18f, 16f to 6f, 20f to 6f)
                    path(17f to 3f, 20f to 6f, 17f to 9f)
                    path(17f to 15f, 20f to 18f, 17f to 21f)
                }
                Mark.BOWL -> {
                    line(3f, 11f, 21f, 11f)
                    drawArc(tint, 0f, 180f, false, Offset(3.5f, 3f), Size(17f, 16f), style = Stroke(1.7f))
                    line(8f, 21f, 16f, 21f)
                    line(9f, 4f, 9f, 8f)
                    line(15f, 3f, 15f, 7f)
                }
            }
        }
    }
}

@Composable
internal fun IconTile(mark: Mark, background: Color = Blush, foreground: Color = Terracotta, size: Int = 44) {
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(14.dp)) {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) { AppIcon(mark) }
    }
}

@Composable
internal fun PageHeading(title: String, detail: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
internal fun SectionTitle(title: String, detail: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
internal fun PanelCard(color: Color = Panel, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Outline),
        color = color,
        contentColor = Ink
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun ActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    mark: Mark? = Mark.NEXT,
    modifier: Modifier = Modifier.fillMaxWidth(),
    colors: ButtonColors = ButtonDefaults.buttonColors()
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (pressed || hovered) 0.975f else 1f, tween(200, easing = designEasing), label = "按钮按压")
    Button(
        onClick = onClick, enabled = enabled, interactionSource = interactions,
        modifier = modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(50), colors = colors
    ) {
        Text(text)
        if (mark != null) {
            Spacer(Modifier.width(10.dp))
            AppIcon(mark)
        }
    }
}

@Composable
internal fun Pill(text: String, color: Color = Blush, foreground: Color = Terracotta) {
    Surface(color = color, contentColor = foreground, shape = RoundedCornerShape(50)) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
internal fun TagPicker(tags: List<String>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tags.forEach { tag ->
            val checked = tag in selected
            val interactions = remember { MutableInteractionSource() }
            val pressed by interactions.collectIsPressedAsState()
            val hovered by interactions.collectIsHoveredAsState()
            val color by animateColorAsState(if (checked || pressed || hovered) Blush else Panel, tween(200, easing = designEasing), label = "标签选中色")
            val foreground by animateColorAsState(if (checked) Terracotta else Ink, tween(200, easing = designEasing), label = "标签文字色")
            val shape = RoundedCornerShape(50)
            Surface(
                modifier = Modifier.heightIn(min = 48.dp).clip(shape)
                    .toggleable(value = checked, interactionSource = interactions, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Checkbox) { onChange(if (it) selected + tag else selected - tag) }
                    .border(1.dp, if (checked) Terracotta else Outline, shape),
                color = color, contentColor = foreground, shape = shape
            ) {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (checked) Text("✓ ", style = MaterialTheme.typography.labelMedium)
                    Text(tag, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun EmptyCard(mark: Mark, title: String, detail: String) {
    PanelCard {
        IconTile(mark)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, color = Muted)
    }
}

@Composable
internal fun MealHero(title: String, detail: String, badge: String? = null, action: (@Composable () -> Unit)? = null) {
    Surface(color = Cocoa, contentColor = Panel, shape = RoundedCornerShape(20.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(18.dp)) {
            val bowlSize = (maxWidth * 0.32f).coerceIn(60.dp, 122.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 134.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    badge?.let { Pill(it, Powder, Cocoa) }
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                    if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Sand)
                    action?.invoke()
                }
                Spacer(Modifier.width(8.dp))
                Image(painterResource(R.drawable.warm_bowl), null, modifier = Modifier.size(bowlSize))
            }
        }
    }
}
