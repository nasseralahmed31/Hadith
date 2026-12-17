package com.example.mishkat.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatEmptyState
import com.example.mishkat.ui.components.MishkatSectionHeader
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

@Composable
fun DownloadsScreen(viewModel: MainViewModel) {
    val downloads = viewModel.downloadsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val gson = remember { Gson() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        com.example.mishkat.ui.components.MishkatTextIconButton(
            text = "العودة إلى الرئيسية",
            iconRes = com.example.R.drawable.ic_lucide_arrow_right,
            onClick = { viewModel.currentTab = "home" }
        )

        MishkatSectionHeader(
            title = "الكتب المحفوظة للقراءة",
            subtitle = "الكتب والأبواب التي ثبتّها للوصول السريع (${downloads.size})"
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (downloads.isEmpty()) {
            MishkatEmptyState(
                icon = Icons.Rounded.OfflinePin,
                title = "لا توجد كتب مثبتة بعد",
                subtitle = "افتح أي مصنف واختر «حفظ الكتاب» لتثبيته في قائمة القراءة السريعة.",
                actionLabel = "استعراض المصنفات",
                onAction = { viewModel.currentTab = "home" }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(downloads, key = { it.key }) { d ->
                    val type = object : TypeToken<List<String>>() {}.type
                    val pages = try {
                        gson.fromJson<List<String>>(d.pagesJson, type) ?: emptyList()
                    } catch (_: Exception) {
                        emptyList()
                    }
                    MishkatCard(reduceMotion = prefs.reduceMotion) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = d.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${d.collectionName} · ${pages.size} صفحة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            com.example.mishkat.ui.components.MishkatIconBoxButton(
                                iconRes = com.example.R.drawable.ic_lucide_trash_2,
                                contentDescription = "حذف الكتاب المحفوظ",
                                selected = true,
                                activeTint = MaterialTheme.colorScheme.error,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.removeDownload(d.key) }
                            )
                        }
                    }
                }
            }
        }
    }
}
