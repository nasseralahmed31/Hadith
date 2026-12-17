package com.example.mishkat.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.google.gson.Gson

@Composable
fun SavedScreen(viewModel: MainViewModel) {
    val savedItems = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val historyItems = viewModel.historyFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val gson = remember { Gson() }

    var activeTab by remember { mutableStateOf(0) } // 0 = Saved, 1 = Bookmarks, 2 = History & Notes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("saved_screen")
    ) {
        // Header with Settings Gear Trigger
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "مكتبتي والمفضلة",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${savedItems.size} حديثاً محفوظاً على جهازك · ${bookmarks.size} علامة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_settings,
                contentDescription = "الإعدادات",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier.testTag("saved_settings_btn"),
                onClick = { viewModel.openSettingsScreen() }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val labels = listOf("المفضلة", "العلامات", "السجل والملاحظات")
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = activeTab == index,
                    onClick = { activeTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (activeTab) {
            0 -> {
                if (savedItems.isEmpty()) {
                    MishkatEmptyState(
                        icon = Icons.Rounded.BookmarkAdd,
                        title = "لا توجد أحاديث محفوظة بعد",
                        subtitle = "احفظ الأحاديث التي ترغب في الرجوع إليها لتظهر هنا دون اتصال بالإنترنت.",
                        actionLabel = "تصفح المصنفات",
                        onAction = { viewModel.navigateToTab("collections") }
                    )
                } else {
                    val parsed = remember(savedItems) {
                        savedItems.mapNotNull { rec ->
                            try {
                                val h = gson.fromJson(rec.hadithJson, Hadith::class.java)
                                if (h != null) h to rec.collectionName else null
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("saved_hadiths_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(parsed, key = { it.first.uniqueId }) { (hadith, colName) ->
                            MishkatCard(
                                onClick = { viewModel.openHadithDetail(hadith, colName, parsed) },
                                reduceMotion = prefs.reduceMotion,
                                cornerRadius = 20.dp
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(colName)
                                                hadith.displayNumber?.let { append(" • حديث $it") }
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        MishkatTextIconButton(
                                            text = "إزالة",
                                            iconRes = R.drawable.ic_lucide_trash_2,
                                            contentColor = MaterialTheme.colorScheme.error,
                                            onClick = { viewModel.toggleSaveHadith(hadith, colName) }
                                        )
                                    }

                                    MatnSurfaceBox(cornerRadius = 12.dp) {
                                        Text(
                                            text = if (prefs.showTashkeel) hadith.fullText else com.example.mishkat.data.search.ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = extColors.onMatnSurface,
                                            maxLines = 5
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hadith.cleanNarrator?.let { "عن $it" } ?: colName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        MishkatTextIconButton(
                                            text = "فتح الحديث",
                                            iconRes = R.drawable.ic_lucide_book_open,
                                            onClick = { viewModel.openHadithDetail(hadith, colName, parsed) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (bookmarks.isEmpty()) {
                    MishkatEmptyState(
                        icon = Icons.Rounded.LabelImportant,
                        title = "لا توجد علامات مرجعية",
                        subtitle = "افتح أي حديث وأضف علامة مرجعية لتثبيت موضع القراءة والمراجعة."
                    )
                } else {
                    val parsed = remember(bookmarks) {
                        bookmarks.mapNotNull { b ->
                            try {
                                val h = gson.fromJson(b.hadithJson, Hadith::class.java)
                                if (h != null) Triple(h, b.collectionName, b) else null
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                    val siblings = remember(parsed) { parsed.map { it.first to it.second } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(parsed, key = { it.third.id }) { (hadith, colName, rec) ->
                            MishkatCard(
                                onClick = { viewModel.openHadithDetail(hadith, colName, siblings) },
                                reduceMotion = prefs.reduceMotion
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$colName · ${rec.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        MishkatIconBoxButton(
                                            iconRes = R.drawable.ic_lucide_trash_2,
                                            contentDescription = "حذف العلامة",
                                            circular = true,
                                            selected = true,
                                            activeTint = MaterialTheme.colorScheme.error,
                                            reduceMotion = prefs.reduceMotion,
                                            onClick = { viewModel.toggleBookmarkHadith(hadith, colName, rec.bookName) }
                                        )
                                    }
                                    MatnSurfaceBox(cornerRadius = 10.dp) {
                                        Text(
                                            text = hadith.fullText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = extColors.onMatnSurface,
                                            maxLines = 3
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (historyItems.isEmpty() && notes.isEmpty()) {
                        MishkatEmptyState(
                            icon = Icons.Rounded.History,
                            title = "سجل القراءة فارغ",
                            subtitle = "الأحاديث التي تفتحها أو تكتب عليها ملاحظات شخصية ستظهر هنا تلقائياً."
                        )
                    } else {
                        if (historyItems.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("سجل القراءة الأخيرة", style = MaterialTheme.typography.titleSmall)
                                MishkatTextIconButton(
                                    text = "مسح السجل",
                                    iconRes = R.drawable.ic_lucide_trash_2,
                                    onClick = { viewModel.extendedStorage.clearReadingHistory() }
                                )
                            }
                        }
                        val parsedHistory = remember(historyItems) {
                            historyItems.mapNotNull { rec ->
                                try {
                                    val h = gson.fromJson(rec.hadithJson, Hadith::class.java)
                                    if (h != null) h to rec.collectionName else null
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(parsedHistory, key = { "hist_${it.first.uniqueId}" }) { (hadith, colName) ->
                                val note = notes.find { it.hadithId == hadith.uniqueId }?.note
                                MishkatCard(
                                    onClick = { viewModel.openHadithDetail(hadith, colName, parsedHistory) },
                                    reduceMotion = prefs.reduceMotion
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = colName + (hadith.displayNumber?.let { " · #$it" } ?: ""),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = hadith.fullText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2
                                        )
                                        if (!note.isNullOrBlank()) {
                                            HorizontalDivider(color = extColors.cardBorder)
                                            Text(
                                                text = "ملاحظتك: $note",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
