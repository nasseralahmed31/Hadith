package com.example.mishkat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.GlossesOfflineStatusBanner
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.screens.*
import com.example.mishkat.ui.screens.audit.AuditCenterScreen
import com.example.mishkat.ui.screens.userdata.*
import com.example.mishkat.ui.screens.wird.WirdScreen
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.MishkatTheme
import com.example.mishkat.util.NotificationHelper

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

            LaunchedEffect(viewModel.snackbarMessage) {
                val msg = viewModel.snackbarMessage
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                    viewModel.clearMessage()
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
                var cachedDetailContext by remember { mutableStateOf<HadithDetailContext?>(null) }
                if (detailContext != null) {
                    cachedDetailContext = detailContext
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

                BackHandler(
                    enabled = detailContext != null ||
                        viewModel.selectedNarrator != null ||
                        viewModel.selectedTopic != null ||
                        viewModel.selectedCategory != null ||
                        viewModel.currentTab != "home"
                ) {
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

                val showBottomBar = detailContext == null && viewModel.currentTab !in secondaryTabs
                val tabStateHolder = rememberSaveableStateHolder()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = if (reducedMotion) EnterTransition.None
                            else expandVertically(tween(180)) + fadeIn(tween(160)),
                            exit = if (reducedMotion) ExitTransition.None
                            else shrinkVertically(tween(150)) + fadeOut(tween(120))
                        ) {
                            MishkatBottomBar(
                                currentTab = viewModel.currentTab,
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
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            // Unmount background tab once exit transition completes so TalkBack/semantics never see obscured background items,
                            // while tabStateHolder.SaveableStateProvider preserves LazyListState and scroll positions across detail navigation.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = detailContext == null,
                                enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(180)),
                                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(150)),
                                label = "TabHostVisibility"
                            ) {
                                AnimatedContent(
                                    targetState = viewModel.currentTab,
                                    transitionSpec = {
                                        if (reducedMotion) {
                                            EnterTransition.None togetherWith ExitTransition.None
                                        } else {
                                            fadeIn(tween(170)) togetherWith fadeOut(tween(120))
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
                                enter = if (reducedMotion) {
                                    EnterTransition.None
                                } else {
                                    slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(200))
                                },
                                exit = if (reducedMotion) {
                                    ExitTransition.None
                                } else {
                                    slideOutHorizontally(tween(200)) { -it / 5 } + fadeOut(tween(160))
                                },
                                label = "DetailOverlayTransition"
                            ) {
                                val activeDetail = detailContext ?: cachedDetailContext
                                if (activeDetail != null) {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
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

    Column {
        HorizontalDivider(color = extColors.cardBorder)
        NavigationBar(
            containerColor = extColors.surfaceBright,
            tonalElevation = 0.dp
        ) {
            items.forEach { item ->
                val selected = currentTab == item.key ||
                    (item.key == "encyclopedia" && currentTab in setOf("collections", "book", "qudsi")) ||
                    (item.key == "saved" && currentTab in setOf("personal_collections", "tags", "memorization", "backup", "user_data")) ||
                    (item.key == "more" && currentTab in setOf("settings", "random", "narrators"))
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(item.key) },
                    modifier = Modifier.testTag("nav_tab_${item.key}"),
                    icon = {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = item.label,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    label = {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
