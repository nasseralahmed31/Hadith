package com.example.mishkat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.screens.*
import com.example.mishkat.ui.theme.MishkatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()

            val isDark = when (viewModel.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            MishkatTheme(darkTheme = isDark) {
                BackHandler(enabled = viewModel.currentTab != "home") {
                    if (viewModel.selectedTopic != null) {
                        viewModel.selectTopic(null)
                    } else {
                        viewModel.currentTab = "home"
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = viewModel.currentTab == "home" || viewModel.currentTab == "book",
                                onClick = { viewModel.currentTab = "home" },
                                icon = { Text("🏠") },
                                label = { Text("الرئيسية") }
                            )
                            NavigationBarItem(
                                selected = viewModel.currentTab == "search",
                                onClick = { viewModel.currentTab = "search" },
                                icon = { Text("⌕") },
                                label = { Text("البحث") }
                            )
                            NavigationBarItem(
                                selected = viewModel.currentTab == "encyclopedia",
                                onClick = { viewModel.currentTab = "encyclopedia" },
                                icon = { Text("📚") },
                                label = { Text("الموسوعة") }
                            )
                            NavigationBarItem(
                                selected = viewModel.currentTab == "saved",
                                onClick = { viewModel.currentTab = "saved" },
                                icon = { Text("⭐") },
                                label = { Text("المحفوظات") }
                            )
                            NavigationBarItem(
                                selected = viewModel.currentTab == "settings",
                                onClick = { viewModel.currentTab = "settings" },
                                icon = { Text("⚙️") },
                                label = { Text("الإعدادات") }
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
                        AnimatedContent(
                            targetState = viewModel.currentTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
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

                        ExplanationBottomSheet(viewModel)

                        if (viewModel.cardDialogHadith != null) {
                            HadithCardDialog(
                                hadith = viewModel.cardDialogHadith!!,
                                collectionName = viewModel.selectedCollection?.displayName ?: "مجموعة الحديث",
                                onDismiss = { viewModel.cardDialogHadith = null }
                            )
                        }
                    }
                }
            }
        }
    }
}
