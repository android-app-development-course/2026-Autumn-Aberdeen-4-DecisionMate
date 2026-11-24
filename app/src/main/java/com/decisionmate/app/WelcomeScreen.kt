package com.decisionmate.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun WelcomeScreen(onStart: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageHeight = maxHeight
        val artworkHeight = (pageHeight * 0.43f).coerceIn(200.dp, 360.dp)

        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = pageHeight).padding(horizontal = 22.dp)
                .padding(top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(23.dp)) {
                WelcomeArtwork(artworkHeight)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "欢迎使用 DecisionMate",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "今天这顿，\n轻松选。",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 43.sp, lineHeight = 52.sp),
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        "先筛掉不想吃的，再从备选里挑出合口味的一餐。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Muted
                    )
                }
            }
            ActionButton("开始使用", onStart, modifier = Modifier.fillMaxWidth().padding(top = 26.dp))
        }
    }
}

@Composable
private fun WelcomeArtwork(height: Dp) {
    Image(
        painter = painterResource(R.drawable.noodle_hero),
        contentDescription = null,
        modifier = Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(28.dp)),
        contentScale = ContentScale.Crop,
        alignment = Alignment.CenterEnd
    )
}
