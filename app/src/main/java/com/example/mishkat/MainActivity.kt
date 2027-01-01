package com.example.mishkat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.GlossesOfflineStatusBanner
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.components.MishkatMotion
import com.example.mishkat.ui.components.spotlight.LocalSpotlightController
import com.example.mishkat.ui.components.spotlight.SpotlightScreen
import com.example.mishkat.ui.components.spotlight.SpotlightTourOverlay
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import com.example.mishkat.ui.screens.*
import com.example.mishkat.ui.screens.audit.AuditCenterScreen
import com.example.mishkat.ui.screens.userdata.*
import com.example.mishkat.ui.screens.wird.WirdScreen
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.MishkatTheme
import com.example.mishkat.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingDeepLinkHadithUid by mutableStateOf<String?>(null)
    private var pendingOpenTarget by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLinkHadithUid = intent?.getStringExtra(NotificationHelper.EXTRA_HADITH_ID)
        pendingOpenTarget = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TARGET)

        setContent {
            val viewModel: MainViewModel = viewModel()
            val prefs = viewModel.prefsFlow.collectAsState().value
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(pendingDeepLinkHadithUid) {
                val targetUid = pendingDeepLinkHadithUid
                if (!targetUid.isNullOrBlank()) {
                    viewModel.openHadithByUid(targetUid)
                    pendingDeepLinkHadithUid = null
                }
            }

            LaunchedEffect(pendingOpenTarget) {
                val target = pendingOpenTarget
                if (target == NotificationHelper.TARGET_WIRD) {
                    viewModel.openWirdScreen("overview")
                    pendingOpenTarget = null
                }
            }

            LaunchedEffect(viewModel, snackbarHostState) {
                var activeJob: Job? = null
                viewModel.snackbarEvents.collect { event ->
                    activeJob?.cancel()
                    snackbarHostState.currentSnackbarData?.dismiss()
                    activeJob = launch {
                        try {
                            val result = snackbarHostState.showSnackbar(
                                message = event.message,
                                actionLabel = event.actionLabel,
                                duration = event.duration,
                                withDismissAction = false
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                event.onAction?.invoke()
                            }
                        } finally {
                            viewModel.clearMessage()
                        }
                    }
                }
            }

            val isDark = when (prefs.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            MishkatTheme(
                darkTheme = isDark,
                comfortableReading = prefs.comfortableReadingMode,
                readingFontKey = prefs.readingFontFamily,
                reduceMotion = prefs.reduceMotion
            ) {
                val detailContext = viewModel.detailContext
                val reducedMotion = LocalReducedMotion.current
                val spotlightController = viewModel.spotlightController
                var cachedDetailContext by remember { mutableStateOf<HadithDetailContext?>(null) }
                if (detailContext != null) {
                    cachedDetailContext = detailContext
                }

                // Bind cross-screen walkthrough navigation & finish handlers
                DisposableEffect(spotlightController) {
                    spotlightController.bindCallbacks(
                        onNavigate = { targetScreen ->
                            when (targetScreen) {
                                SpotlightScreen.HOME -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.navigateToTab("home")
                                }
                                SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.openEncyclopediaHub(0)
                                }
                                SpotlightScreen.ENCYCLOPEDIA_TOPICS -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.openEncyclopediaHub(1)
                                }
                                SpotlightScreen.SEARCH -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.navigateToTab("search")
                                }
                                SpotlightScreen.SAVED -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.navigateToTab("saved")
                                }
                                SpotlightScreen.MORE -> {
                                    viewModel.closeHadithDetail()
                                    viewModel.navigateToTab("more")
                                }
                                SpotlightScreen.HADITH_DETAIL -> {
                                    viewModel.openRandomSahihHadithForTour()
                                }
                            }
                        },
                        onFinish = {
                            viewModel.setHasSeenSpotlightTour(true)
                            viewModel.closeHadithDetail()
                            viewModel.navigateToTab("home")
                        },
                        isStepVisible = { step ->
                            when (step.targetKey) {
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.HOME_CONTINUE ->
                                    viewModel.lastReadingPositionFlow.value != null ||
                                        viewModel.progressFlow.value.isNotEmpty() ||
                                        viewModel.historyFlow.value.isNotEmpty()
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.HOME_DAILY_HADITH ->
                                    viewModel.dailyHadith != null
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.ENC_FIRST_COLLECTION ->
                                    viewModel.manifest?.collections?.isNotEmpty() == true
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.ENC_TOPIC_GRID ->
                                    viewModel.encyclopediaCategories.isNotEmpty()
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.SEARCH_SUGGESTIONS ->
                                    viewModel.searchQuery.isBlank() && viewModel.searchResults.isEmpty()
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.DETAIL_READING_CONTROLS,
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.DETAIL_HEADER_GRADE_READ,
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.DETAIL_ACTION_BAR,
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.DETAIL_EXPLANATION_TAKHRIJ,
                                com.example.mishkat.ui.components.spotlight.SpotlightKeys.DETAIL_NOTES_RELATED ->
                                    viewModel.detailContext != null ||
                                        viewModel.dailyHadith != null ||
                                        viewModel.randomHadith != null
                                else -> true
                            }
                        }
                    )
                    onDispose { }
                }

                // Start spotlight walkthrough automatically on first launch only when idling on Home
                LaunchedEffect(prefs.hasSeenSpotlightTour) {
                    if (!prefs.hasSeenSpotlightTour && !spotlightController.isActive) {
                        kotlinx.coroutines.delay(550L)
                        if (
                            !viewModel.prefsFlow.value.hasSeenSpotlightTour &&
                            !spotlightController.isActive &&
                            viewModel.currentTab == "home" &&
                            viewModel.detailContext == null
                        ) {
                            spotlightController.start(fromBeginning = true)
                        }
                    }
                }

                val secondaryTabs = remember {
                    setOf(
                        "settings", "random", "qudsi", "narrators", "wird",
                        "personal_collections", "tags", "memorization", "backup", "user_data",
                        "audit_center"
                    )
                }
                val userDataTabs = remember {
                    setOf("personal_collections", "tags", "memorization", "backup", "user_data")
                }

                val canNavigateBack = detailContext != null ||
                    viewModel.selectedNarrator != null ||
                    viewModel.selectedTopic != null ||
                    viewModel.selectedCategory != null ||
                    viewModel.currentTab != "home"

                var backSwipeProgress by remember { mutableFloatStateOf(0f) }
                val smoothedBackProgress by animateFloatAsState(
                    targetValue = if (reducedMotion) 0f else backSwipeProgress,
                    animationSpec = MishkatMotion.boundsSpring,
                    label = "PredictiveBackScale"
                )

                fun handleBackNavigation() {
                    when {
                        detailContext != null -> viewModel.closeHadithDetail()
                        viewModel.currentTab == "wird" && viewModel.wirdSubScreen != "overview" -> {
                            viewModel.wirdSubScreen = "overview"
                        }
                        viewModel.currentTab == "wird" -> {
                            viewModel.currentTab = viewModel.previousTab.takeIf { it != "wird" } ?: "home"
                        }
                        viewModel.currentTab in userDataTabs -> {
                            viewModel.currentTab = viewModel.previousTab.takeIf { it !in secondaryTabs } ?: "saved"
                        }
                        viewModel.selectedNarrator != null -> viewModel.selectNarrator(null)
                        viewModel.selectedTopic != null -> viewModel.selectTopic(null)
                        viewModel.selectedCategory != null -> viewModel.selectCategory(null)
                        viewModel.currentTab == "audit_center" -> {
                            viewModel.currentTab = viewModel.previousTab.takeIf { it != "audit_center" } ?: "settings"
                        }
                        viewModel.currentTab in setOf("settings", "random", "qudsi", "narrators") -> {
                            viewModel.currentTab = viewModel.previousTab.takeIf { it !in secondaryTabs } ?: "more"
                        }
                        viewModel.currentTab == "book" -> viewModel.openEncyclopediaHub(0)
                        else -> viewModel.currentTab = "home"
                    }
                }

                PredictiveBackHandler(enabled = canNavigateBack) { progressFlow ->
                    try {
                        progressFlow.collect { backEvent ->
                            backSwipeProgress = backEvent.progress.coerceIn(0f, 1f)
                        }
                        backSwipeProgress = 0f
                        handleBackNavigation()
                    } catch (_: CancellationException) {
                        backSwipeProgress = 0f
                    }
                }

                val showBottomBar = detailContext == null && viewModel.currentTab !in secondaryTabs
                val tabStateHolder = rememberSaveableStateHolder()

                CompositionLocalProvider(LocalSpotlightController provides spotlightController) {
                Box(modifier = Modifier.fillMaxSize()) {
                val welcomeBlurActive = spotlightController.isActive &&
                    spotlightController.currentStep?.requiresTarget == false &&
                    !reducedMotion
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (welcomeBlurActive) Modifier.blur(10.dp) else Modifier),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .imePadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("mishkat_snackbar_host")
                        ) { data ->
                            val slideY = remember(data) { Animatable(if (reducedMotion) 0f else 28f) }
                            val alphaAnim = remember(data) { Animatable(if (reducedMotion) 1f else 0f) }
                            LaunchedEffect(data) {
                                if (!reducedMotion) {
                                    launch {
                                        slideY.animateTo(0f, animationSpec = MishkatMotion.emphasizedTween(190))
                                    }
                                    launch {
                                        alphaAnim.animateTo(1f, animationSpec = MishkatMotion.standardTween(180))
                                    }
                                }
                            }
                            Snackbar(
                                modifier = Modifier.graphicsLayer {
                                    translationY = slideY.value
                                    alpha = alphaAnim.value
                                },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                actionContentColor = MaterialTheme.colorScheme.inversePrimary,
                                action = data.visuals.actionLabel?.let { label ->
                                    {
                                        TextButton(onClick = { data.performAction() }) {
                                            Text(
                                                text = label,
                                                color = MaterialTheme.colorScheme.inversePrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                },
                                dismissAction = {
                                    IconButton(
                                        onClick = { data.dismiss() },
                                        modifier = Modifier.testTag("snackbar_dismiss_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "إغلاق التنبيه",
                                            tint = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = if (reducedMotion) EnterTransition.None
                            else expandVertically(MishkatMotion.standardTween(180)) + fadeIn(MishkatMotion.standardTween(160)),
                            exit = if (reducedMotion) ExitTransition.None
                            else shrinkVertically(MishkatMotion.standardTween(150)) + fadeOut(MishkatMotion.standardTween(120))
                        ) {
                            MishkatBottomBar(
                                currentTab = viewModel.currentTab,
                                reducedMotion = reducedMotion,
                                onSelectTab = { viewModel.navigateToTab(it) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            GlossesOfflineStatusBanner()
                            val screenScale = 1f - (smoothedBackProgress * 0.08f)
                            val cornerDp = (smoothedBackProgress * 22f).dp
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                // Unmount background tab once exit transition completes so TalkBack/semantics never see obscured background items,
                                // while tabStateHolder.SaveableStateProvider preserves LazyListState and scroll positions across detail navigation.
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = detailContext == null,
                                    enter = if (reducedMotion) EnterTransition.None
                                    else fadeIn(MishkatMotion.standardTween(185)),
                                    exit = if (reducedMotion) ExitTransition.None
                                    else fadeOut(MishkatMotion.standardTween(155)),
                                    label = "TabHostVisibility"
                                ) {
                                    AnimatedContent(
                                        targetState = viewModel.currentTab,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                if (detailContext == null && smoothedBackProgress > 0f) {
                                                    scaleX = screenScale
                                                    scaleY = screenScale
                                                    shape = RoundedCornerShape(cornerDp)
                                                    clip = true
                                                }
                                            },
                                        transitionSpec = {
                                            if (reducedMotion) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                fadeIn(MishkatMotion.standardTween(170)) togetherWith
                                                    fadeOut(MishkatMotion.standardTween(120))
                                            }
                                        },
                                        label = "TabTransition"
                                    ) { tab ->
                                        tabStateHolder.SaveableStateProvider(key = tab) {
                                            when (tab) {
                                                "home" -> HomeScreen(viewModel)
                                                "search" -> SearchScreen(viewModel)
                                                "encyclopedia" -> EncyclopediaScreen(viewModel)
                                                "collections" -> CollectionsScreen(viewModel)
                                                "book" -> BookScreen(viewModel)
                                                "qudsi" -> QudsiScreen(viewModel)
                                                "narrators" -> NarratorsScreen(viewModel)
                                                "random" -> RandomHadithScreen(viewModel)
                                                "saved" -> SavedScreen(viewModel)
                                                "personal_collections" -> PersonalCollectionsScreen(viewModel)
                                                "tags" -> TagsScreen(viewModel)
                                                "memorization" -> MemorizationScreen(viewModel)
                                                "backup" -> BackupRestoreScreen(viewModel)
                                                "user_data" -> UserDataOverviewScreen(viewModel)
                                                "more" -> MoreScreen(viewModel)
                                                "wird" -> WirdScreen(viewModel)
                                                "settings" -> SettingsScreen(viewModel)
                                                "audit_center" -> AuditCenterScreen(viewModel)
                                            }
                                        }
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = detailContext != null,
                                    enter = if (reducedMotion) EnterTransition.None
                                    else slideInHorizontally(MishkatMotion.emphasizedTween(MishkatMotion.EMPHASIZED_MS)) { -it / 8 } +
                                        fadeIn(MishkatMotion.emphasizedTween(MishkatMotion.STANDARD_MS)),
                                    exit = if (reducedMotion) ExitTransition.None
                                    else slideOutHorizontally(MishkatMotion.standardTween(180)) { -it / 8 } +
                                        fadeOut(MishkatMotion.standardTween(150)),
                                    label = "DetailOverlayTransition"
                                ) {
                                    val activeDetail = detailContext ?: cachedDetailContext
                                    if (activeDetail != null) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    if (smoothedBackProgress > 0f) {
                                                        scaleX = screenScale
                                                        scaleY = screenScale
                                                        shape = RoundedCornerShape(cornerDp)
                                                        clip = true
                                                    }
                                                },
                                            color = MaterialTheme.colorScheme.background
                                        ) {
                                            HadithDetailScreen(detail = activeDetail, viewModel = viewModel)
                                        }
                                    }
                                }
                            }
                        }

                        HadithReferenceBottomSheet(viewModel)

                        viewModel.cardDialogHadith?.let { (hadith, colName) ->
                            HadithCardDialog(
                                hadith = hadith,
                                collectionName = colName,
                                readingFontKey = prefs.readingFontFamily,
                                initialShowTashkeel = prefs.showTashkeel,
                                onShowMessage = { viewModel.showMessage(it) },
                                onDismiss = { viewModel.cardDialogHadith = null }
                            )
                        }
                    }
                }
                SpotlightTourOverlay(
                    controller = spotlightController,
                    modifier = Modifier.fillMaxSize()
                )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLinkHadithUid = intent.getStringExtra(NotificationHelper.EXTRA_HADITH_ID)
        pendingOpenTarget = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_TARGET)
    }
}

private data class NavTabItem(
    val key: String,
    val label: String,
    @param:DrawableRes val iconRes: Int
)

@Composable
private fun MishkatBottomBar(
    currentTab: String,
    reducedMotion: Boolean,
    onSelectTab: (String) -> Unit
) {
    val extColors = LocalMishkatColors.current
    val items = remember {
        listOf(
            NavTabItem("home", "الرئيسية", R.drawable.ic_lucide_home),
            NavTabItem("encyclopedia", "الموسوعة", R.drawable.ic_lucide_book_open),
            NavTabItem("search", "البحث", R.drawable.ic_lucide_search),
            NavTabItem("saved", "مكتبتي", R.drawable.ic_lucide_bookmark),
            NavTabItem("more", "المزيد", R.drawable.ic_lucide_ellipsis)
        )
    }

    val selectedIndex = items.indexOfFirst { item ->
        currentTab == item.key ||
            (item.key == "encyclopedia" && currentTab in setOf("collections", "book", "qudsi")) ||
            (item.key == "saved" && currentTab in setOf("personal_collections", "tags", "memorization", "backup", "user_data")) ||
            (item.key == "more" && currentTab in setOf("settings", "random", "narrators"))
    }.coerceAtLeast(0)

    Column {
        HorizontalDivider(color = extColors.cardBorder)
        Surface(
            color = extColors.surfaceBright,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val itemWidth = maxWidth / items.size
                val targetX = itemWidth * selectedIndex
                val animatedX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = MishkatMotion.indicatorSpringDp,
                    label = "BottomNavIndicatorX"
                )
                val finalX = if (reducedMotion) targetX else animatedX

                // Single smooth sliding active indicator behind the icon slot (RTL-aware via offset(x = ...))
                Box(
                    modifier = Modifier
                        .offset(x = finalX)
                        .width(itemWidth)
                        .padding(top = 6.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    )
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    items.forEachIndexed { idx, item ->
                        val isSelected = idx == selectedIndex
                        val iconColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = MishkatMotion.standardTween(if (reducedMotion) 0 else MishkatMotion.FAST_MS),
                            label = "BottomNavIconColor_$idx"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = MishkatMotion.standardTween(if (reducedMotion) 0 else MishkatMotion.FAST_MS),
                            label = "BottomNavTextColor_$idx"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(
                                    role = Role.Tab,
                                    onClick = { onSelectTab(item.key) }
                                )
                                .semantics { selected = isSelected }
                                .testTag("nav_tab_${item.key}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.height(30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = item.iconRes),
                                    contentDescription = item.label,
                                    tint = iconColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
