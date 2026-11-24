package com.decisionmate.app

import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val model by viewModels<DecisionViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        val launchScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        launchScreen.setOnExitAnimationListener(::animateLaunchExit)
        enableEdgeToEdge()
        setContent { key(model.account?.id) { DecisionMateApp(model) } }
    }
}

@Composable
private fun DecisionMateApp(model: DecisionViewModel) {
    val screen = model.screen
    var feedbackId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val pageState = rememberSaveableStateHolder()

    DisposableEffect(screen) {
        onDispose { snackbar.currentSnackbarData?.dismiss() }
    }
    LaunchedEffect(model.notice) {
        val message = model.notice ?: return@LaunchedEffect
        snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        model.notice = null
    }

    BackHandler(screen != Screen.HOME && screen != Screen.WELCOME, onBack = model::goBack)

    DecisionMateTheme {
        Scaffold(
            containerColor = Paper,
            topBar = { if (screen != Screen.WELCOME) AppHeader(screen, model::goBack) },
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                when (screen) {
                    in rootScreens -> BottomNavigation(screen) { model.screen = it }
                    Screen.EDIT, Screen.CONDITIONS -> PersonalFooter(screen, model)
                    else -> Unit
                }
            }
        ) { insets ->
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.fillMaxSize().padding(insets).imePadding(),
                transitionSpec = {
                    val offset = if (targetState == Screen.HOME || targetState == initialState.previous) -1 else 1
                    (fadeIn(tween(240)) + slideInHorizontally(tween(330)) { offset * it / 9 })
                        .togetherWith(fadeOut(tween(130)))
                        .using(SizeTransform(clip = true) { _, _ -> tween(0) })
                },
                label = "页面切换"
            ) { page ->
                pageState.SaveableStateProvider(page.name) {
                    if (page == Screen.WELCOME) {
                        WelcomeScreen(model::finishWelcome)
                    } else Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (page) {
                            Screen.HOME -> HomeScreen(model)
                            Screen.EDIT -> OptionsScreen(model)
                            Screen.CONDITIONS -> ConditionsScreen(model)
                            Screen.RESULT -> ResultScreen(model) { feedbackId = it }
                            Screen.NEARBY, Screen.MEAL_NEARBY -> NearbyScreen(model, active = screen == page,
                                meal = if (page == Screen.MEAL_NEARBY) model.recommendations.getOrNull(model.resultIndex)?.option else null)
                            Screen.ROOM -> RoomScreen(model) { feedbackId = it }
                            Screen.HISTORY -> HistoryScreen(model) { feedbackId = it }
                            Screen.PROFILE -> ProfileScreen(model)
                            Screen.GROUP -> GroupSetupScreen(model)
                            Screen.GROUP_VOTE -> GroupVoteScreen(model)
                            Screen.GROUP_RESULT -> GroupResultScreen(model) { feedbackId = it }
                            Screen.LOGIN -> LoginScreen(model)
                            Screen.REGISTER -> RegisterScreen(model)
                            Screen.RECOVERY -> RecoveryScreen(model)
                            Screen.WELCOME -> Unit
                        }
                    }
                }
            }
        }

        model.data.history.find { it.id == feedbackId }?.let { record ->
            FeedbackDialog(record, onDismiss = { feedbackId = null }) { rating, text, tags ->
                if (model.feedback(record.id, rating, text, tags)) feedbackId = null
            }
        }
    }
}

private val rootScreens = setOf(Screen.HOME, Screen.NEARBY, Screen.PROFILE)

@Composable
private fun AppHeader(screen: Screen, onBack: () -> Unit) {
    Surface(color = Paper, contentColor = Ink) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (screen in rootScreens) {
                val title = when (screen) {
                    Screen.NEARBY -> "附近吃什么？"
                    Screen.PROFILE -> "个人中心"
                    else -> "DecisionMate"
                }
                if (screen == Screen.HOME) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.brand_background), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                        Image(painterResource(R.drawable.brand_cat), null, Modifier.size(30.dp).offset(y = (-1).dp))
                    }
                    Spacer(Modifier.width(9.dp))
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            } else {
                IconButton(onClick = onBack) { AppIcon(Mark.BACK, "返回", Terracotta) }
                Spacer(Modifier.width(10.dp))
                Text(screen.title, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun BottomNavigation(selected: Screen, onSelect: (Screen) -> Unit) {
    Column(Modifier.background(Panel).navigationBarsPadding()) {
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            listOf(Screen.HOME to Mark.HOME, Screen.NEARBY to Mark.PIN, Screen.PROFILE to Mark.PROFILE)
                .forEach { (screen, mark) ->
                    val active = screen == selected
                    val tint = if (active) Terracotta else Muted
                    Column(
                        Modifier.weight(1f).selectable(active, role = Role.Tab) { onSelect(screen) }
                            .heightIn(min = 58.dp).padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val indicator by androidx.compose.animation.animateColorAsState(
                            if (active) Blush else Panel, tween(200, easing = designEasing), label = "导航选中态"
                        )
                        Box(Modifier.background(indicator, androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .padding(horizontal = 15.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
                            AppIcon(mark, tint = tint)
                        }
                        Text(screen.title, color = tint, style = MaterialTheme.typography.labelMedium)
                    }
                }
        }
    }
}
