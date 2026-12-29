package com.example.mishkat.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.LabelImportant
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.google.gson.Gson

@Composable
fun SavedScreen(viewModel: MainViewModel) {
    val savedItems = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val historyItems = viewModel.historyFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val progressList = viewModel.progressFlow.collectAsState().value
    val lastPosition = viewModel.lastReadingPositionFlow.collectAsState().value
    val personalCollections = viewModel.personalCollectionsFlow.collectAsState().value
    val userTags = viewModel.userTagsFlow.collectAsState().value
    val memorization = viewModel.memorizationFlow.collectAsState().value
    val backupLogs = viewModel.backupLogsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val gson = remember { Gson() }

    var activeTab by remember { mutableStateOf(0) } // 0 = Saved, 1 = Bookmarks, 2 = History, 3 = Notes

    val previewTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontFamily = readingFont,
        fontSize = (prefs.readingFontSize - 1f).coerceIn(14f, 22f).sp,
        lineHeight = ((prefs.readingFontSize - 1f).coerceIn(14f, 22f) * prefs.readingLineSpacing.coerceIn(1.4f, 1.9f)).sp
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("saved_screen")
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "مكتبتي",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${savedItems.size} مفضلة · ${bookmarks.size} علامة · ${notes.size} ملاحظة",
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

        // Last Reading Position Resume Card (distinct from reading_history)
        val latestProgress = progressList.firstOrNull()
        if (lastPosition != null || latestProgress != null) {
            Spacer(modifier = Modifier.height(10.dp))
            MishkatCard(
                onClick = { viewModel.resumeLastReadingPosition() },
                reduceMotion = prefs.reduceMotion,
                cornerRadius = 16.dp,
                modifier = Modifier.testTag("saved_resume_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.HistoryEdu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "متابعة القراءة",
                            style = MaterialTheme.typography.labelSmall,
                            color = extColors.warmGoldAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                        val resumeText = if (lastPosition != null) {
                            listOf(
                                lastPosition.collectionName,
                                lastPosition.bookName.takeIf { it.isNotBlank() }
                            ).filterNotNull().joinToString(" · ")
                        } else {
                            "${latestProgress!!.collectionName} · ${latestProgress.bookName} (ص ${latestProgress.pageIndex + 1})"
                        }
                        Text(
                            text = resumeText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                        contentDescription = "استئناف",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Compact 2x2 Quick Access Grid for Local-First User Data Modules
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SavedQuickModuleTile(
                    icon = Icons.Rounded.FolderOpen,
                    title = "المجموعات الشخصية",
                    subtitle = "${personalCollections.size} مجموعة",
                    modifier = Modifier.weight(1f).testTag("saved_open_collections_tile"),
                    onClick = { viewModel.openPersonalCollectionsScreen() }
                )
                SavedQuickModuleTile(
                    icon = Icons.AutoMirrored.Rounded.Label,
                    title = "الوسوم",
                    subtitle = "${userTags.size} وسم",
                    modifier = Modifier.weight(1f).testTag("saved_open_tags_tile"),
                    onClick = { viewModel.openTagsScreen() }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SavedQuickModuleTile(
                    icon = Icons.Rounded.Psychology,
                    title = "الحفظ والمراجعة",
                    subtitle = "${memorization.size} حديث",
                    modifier = Modifier.weight(1f).testTag("saved_open_memorization_tile"),
                    onClick = { viewModel.openMemorizationScreen() }
                )
                SavedQuickModuleTile(
                    icon = Icons.Rounded.Backup,
                    title = "النسخ الاحتياطي",
                    subtitle = if (backupLogs.isNotEmpty()) "${backupLogs.size} عملية" else "محلي آمن",
                    modifier = Modifier.weight(1f).testTag("saved_open_backup_tile"),
                    onClick = { viewModel.openBackupRestoreScreen() }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val labels = listOf("المفضلة", "العلامات", "السجل", "الملاحظات")
            val tags = listOf("saved_tab_favorites", "saved_tab_bookmarks", "saved_tab_history", "saved_tab_notes")
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = activeTab == index,
                    onClick = { activeTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(tags[index])
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        actionLabel = "تصفح الموسوعة",
                        onAction = { viewModel.openEncyclopediaHub(0) }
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
                            val displayText = if (prefs.showTashkeel) hadith.fullText
                            else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)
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
                                            text = displayText,
                                            style = previewTextStyle,
                                            color = extColors.onMatnSurface,
                                            maxLines = 5,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    HorizontalDivider(
                                        thickness = 0.7.dp,
                                        color = extColors.cardBorder.copy(alpha = 0.55f)
                                    )
                                    HadithActionsGrid(
                                        hadith = hadith,
                                        collectionName = colName,
                                        viewModel = viewModel
                                    )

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
                        icon = Icons.AutoMirrored.Rounded.LabelImportant,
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
                        modifier = Modifier.fillMaxSize().testTag("saved_bookmarks_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(parsed, key = { it.third.id }) { (hadith, colName, rec) ->
                            val displayText = if (prefs.showTashkeel) hadith.fullText
                            else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)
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
                                            text = displayText,
                                            style = previewTextStyle,
                                            color = extColors.onMatnSurface,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    HorizontalDivider(
                                        thickness = 0.7.dp,
                                        color = extColors.cardBorder.copy(alpha = 0.55f)
                                    )
                                    HadithActionsGrid(
                                        hadith = hadith,
                                        collectionName = colName,
                                        viewModel = viewModel
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (historyItems.isEmpty()) {
                    MishkatEmptyState(
                        icon = Icons.Rounded.History,
                        title = "سجل المشاهدة فارغ",
                        subtitle = "الأحاديث التي تتصفحها وتفتحها ستظهر هنا تلقائياً لسهولة الرجوع إليها."
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "آخر الأحاديث التي شاهدتها (${historyItems.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            MishkatTextIconButton(
                                text = "مسح السجل",
                                iconRes = R.drawable.ic_lucide_trash_2,
                                onClick = { viewModel.extendedStorage.clearReadingHistory() }
                            )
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
                            modifier = Modifier.fillMaxSize().testTag("saved_history_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(parsedHistory, key = { "hist_${it.first.uniqueId}" }) { (hadith, colName) ->
                                val note = notes.find { it.hadithId == hadith.uniqueId }?.note
                                val displayText = if (prefs.showTashkeel) hadith.fullText
                                else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)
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
                                            text = displayText,
                                            style = previewTextStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!note.isNullOrBlank()) {
                                            HorizontalDivider(color = extColors.cardBorder)
                                            Text(
                                                text = "ملاحظتك: $note",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        HorizontalDivider(
                                            thickness = 0.7.dp,
                                            color = extColors.cardBorder.copy(alpha = 0.55f)
                                        )
                                        HadithActionsGrid(
                                            hadith = hadith,
                                            collectionName = colName,
                                            viewModel = viewModel
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                val activeNotes = remember(notes) { notes.filter { it.note.isNotBlank() } }
                if (activeNotes.isEmpty()) {
                    MishkatEmptyState(
                        icon = Icons.Rounded.EditNote,
                        title = "لا توجد ملاحظات شخصية بعد",
                        subtitle = "افتح أي حديث لإضافة فائدة أو تعليق شخصي وسيُحفظ هنا دائماً دون إنترنت."
                    )
                } else {
                    val localMap = remember(savedItems, historyItems, bookmarks) {
                        val map = mutableMapOf<String, Pair<Hadith, String>>()
                        savedItems.forEach { rec ->
                            try {
                                gson.fromJson(rec.hadithJson, Hadith::class.java)?.let {
                                    map[it.uniqueId] = it to rec.collectionName
                                }
                            } catch (_: Exception) {}
                        }
                        historyItems.forEach { rec ->
                            try {
                                gson.fromJson(rec.hadithJson, Hadith::class.java)?.let {
                                    map.putIfAbsent(it.uniqueId, it to rec.collectionName)
                                }
                            } catch (_: Exception) {}
                        }
                        bookmarks.forEach { b ->
                            try {
                                gson.fromJson(b.hadithJson, Hadith::class.java)?.let {
                                    map.putIfAbsent(it.uniqueId, it to b.collectionName)
                                }
                            } catch (_: Exception) {}
                        }
                        map
                    }

                    var resolvedRemoteMap by remember { mutableStateOf<Map<String, Pair<Hadith, String>>>(emptyMap()) }
                    LaunchedEffect(activeNotes, localMap) {
                        val missingIds = activeNotes.map { it.hadithId }.filter { it !in localMap && it !in resolvedRemoteMap }
                        if (missingIds.isNotEmpty()) {
                            val fetched = mutableMapOf<String, Pair<Hadith, String>>()
                            missingIds.forEach { uid ->
                                viewModel.searchEngine.getHadithByUid(uid)?.let { fetched[uid] = it }
                            }
                            if (fetched.isNotEmpty()) {
                                resolvedRemoteMap = resolvedRemoteMap + fetched
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("saved_notes_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(activeNotes, key = { "note_${it.hadithId}" }) { noteRec ->
                            val resolved = localMap[noteRec.hadithId] ?: resolvedRemoteMap[noteRec.hadithId]
                            MishkatCard(
                                onClick = {
                                    if (resolved != null) {
                                        viewModel.openHadithDetail(resolved.first, resolved.second)
                                    } else {
                                        viewModel.openHadithByUid(noteRec.hadithId)
                                    }
                                },
                                reduceMotion = prefs.reduceMotion
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = resolved?.let { (h, col) ->
                                                col + (h.displayNumber?.let { " · حديث $it" } ?: "")
                                            } ?: "حديث محفوظة له فائدة",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        MishkatIconBoxButton(
                                            iconRes = R.drawable.ic_lucide_trash_2,
                                            contentDescription = "حذف الملاحظة",
                                            circular = true,
                                            selected = true,
                                            activeTint = MaterialTheme.colorScheme.error,
                                            reduceMotion = prefs.reduceMotion,
                                            onClick = { viewModel.saveHadithNote(noteRec.hadithId, "") }
                                        )
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = noteRec.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                    resolved?.let { (h, col) ->
                                        val snippet = if (prefs.showTashkeel) h.fullText
                                        else ArabicNormalizer.stripTashkeelForDisplay(h.fullText)
                                        Text(
                                            text = snippet,
                                            style = previewTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        HorizontalDivider(
                                            thickness = 0.7.dp,
                                            color = extColors.cardBorder.copy(alpha = 0.55f)
                                        )
                                        HadithActionsGrid(
                                            hadith = h,
                                            collectionName = col,
                                            viewModel = viewModel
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

@Composable
private fun SavedQuickModuleTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalMishkatColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceContainerLow,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = modifier.heightIn(min = 56.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
