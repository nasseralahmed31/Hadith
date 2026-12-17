package com.example.mishkat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.screens.*
import com.example.mishkat.ui.theme.MishkatTheme
import com.example.mishkat.util.NotificationHelper

class MainActivity : ComponentActivity() {

    private var pendingDeepLinkHadithUid by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLinkHadithUid = intent?.getStringExtra(NotificationHelper.EXTRA_HADITH_ID)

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
                comfortableReading = prefs.comfortableReadingMode
            ) {
                val detailContext = viewModel.detailContext

                BackHandler(
                    enabled = detailContext != null ||
                        viewModel.selectedTopic != null ||
                        viewModel.selectedCategory != null ||
                        viewModel.currentTab != "home"
                ) {
                    when {
                        detailContext != null -> viewModel.closeHadithDetail()
                        viewModel.selectedTopic != null -> viewModel.selectTopic(null)
                        viewModel.selectedCategory != null -> viewModel.selectCategory(null)
                        else -> viewModel.currentTab = "home"
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (detailContext == null) {
                            MishkatBottomBar(
                                currentTab = viewModel.currentTab,
                                onSelectTab = { viewModel.currentTab = it }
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
                        if (detailContext != null) {
                            HadithDetailScreen(detail = detailContext, viewModel = viewModel)
                        } else {
                            AnimatedContent(
                                targetState = viewModel.currentTab,
                                transitionSpec = {
                                    if (prefs.reduceMotion) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else {
                                        fadeIn() togetherWith fadeOut()
                                    }
                                },
                                label = "TabTransition"
                            ) { tab ->
                                when (tab) {
                                    "home" -> HomeScreen(viewModel)
                                    "book" -> BookScreen(viewModel)
                                    "search" -> SearchScreen(viewModel)
                                    "encyclopedia" -> EncyclopediaScreen(viewModel)
                                    "downloads" -> DownloadsScreen(viewModel)
                                    "saved" -> SavedScreen(viewModel)
                                    "settings" -> SettingsScreen(viewModel)
                                }
                            }
                        }

                        ExplanationBottomSheet(viewModel)

                        viewModel.cardDialogHadith?.let { (hadith, colName) ->
                            HadithCardDialog(
                                hadith = hadith,
                                collectionName = colName,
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
    val items = remember {
        listOf(
            NavTabItem("home", "الرئيسية", R.drawable.ic_lucide_home),
            NavTabItem("search", "البحث", R.drawable.ic_lucide_search),
            NavTabItem("encyclopedia", "الموسوعة", R.drawable.ic_lucide_book_open),
            NavTabItem("saved", "المفضلة", R.drawable.ic_lucide_heart),
            NavTabItem("settings", "الإعدادات", R.drawable.ic_lucide_settings)
        )
    }

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        items.forEach { item ->
            val selected = currentTab == item.key || (item.key == "home" && (currentTab == "book" || currentTab == "downloads"))
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(item.key) },
                modifier = Modifier.testTag("nav_tab_${item.key}"),
                icon = {
                    Icon(
                        painter = painterResource(id = item.iconRes),
                        contentDescription = item.label,
                        modifier = Modifier.size(21.dp)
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
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
