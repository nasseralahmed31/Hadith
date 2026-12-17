package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HadithDetailScreen(
    detail: HadithDetailContext,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val hadith = detail.hadith
    val collectionName = detail.collectionName
    val prefs = viewModel.prefsFlow.collectAsState().value
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    val isSaved = savedList.any { it.id == hadith.uniqueId }
    val isBookmarked = bookmarks.any { it.id == hadith.uniqueId }
    val existingNote = notes.find { it.hadithId == hadith.uniqueId }?.note ?: ""
    var noteText by remember(hadith.uniqueId, existingNote) { mutableStateOf(existingNote) }
    var showIsnadPanel by remember(hadith.uniqueId) { mutableStateOf(false) }

    val relatedTopics = viewModel.detailRelatedTopics
    val relatedHadiths = viewModel.detailRelatedHadiths

    val highlightedText = remember(
        hadith.uniqueId,
        hadith.fullText,
        hadith.isnadAr,
        hadith.matnAr,
        extColors.matnHighlightBg
    ) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = hadith.fullText,
            isnadAr = hadith.isnadAr,
            matnAr = hadith.matnAr,
            matnHighlightBg = extColors.matnHighlightBg,
            isnadColor = extColors.isnadText
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hadith_detail_screen")
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MishkatIconBoxButton(
                        iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                        contentDescription = "رجوع",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.closeHadithDetail() },
                        modifier = Modifier.testTag("detail_back_btn")
                    )
                    Column {
                        Text(
                            text = collectionName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        val sub = listOfNotNull(
                            hadith.bookNameAr,
                            hadith.displayNumber?.let { "حديث $it" }
                        ).joinToString(" · ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.setReadingFontSize(prefs.readingFontSize - 1f) },
                        enabled = prefs.readingFontSize > 14f
                    ) {
                        Icon(Icons.Rounded.TextDecrease, contentDescription = "تصغير الخط")
                    }
                    IconButton(
                        onClick = { viewModel.setReadingFontSize(prefs.readingFontSize + 1f) },
                        enabled = prefs.readingFontSize < 26f
                    ) {
                        Icon(Icons.Rounded.TextIncrease, contentDescription = "تكبير الخط")
                    }
                    IconButton(
                        onClick = { viewModel.setComfortableReadingMode(!prefs.comfortableReadingMode) }
                    ) {
                        Icon(
                            imageVector = if (prefs.comfortableReadingMode) Icons.Rounded.Visibility else Icons.Rounded.ChromeReaderMode,
                            contentDescription = "وضع القراءة المريح",
                            tint = if (prefs.comfortableReadingMode) extColors.warmGoldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.5f))

        // Scrollable Content
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Main Hadith Reading Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            hadith.displayNumber?.let { num ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "حديث #$num",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MishkatIconBoxButton(
                                iconRes = com.example.R.drawable.ic_lucide_bookmark,
                                contentDescription = "علامة مرجعية",
                                selected = isBookmarked,
                                activeTint = extColors.warmGoldAccent,
                                reduceMotion = prefs.reduceMotion,
                                onClick = {
                                    viewModel.toggleBookmarkHadith(
                                        hadith,
                                        collectionName,
                                        hadith.bookNameAr ?: ""
                                    )
                                }
                            )
                            MishkatIconBoxButton(
                                iconRes = if (isSaved) com.example.R.drawable.ic_lucide_heart_filled else com.example.R.drawable.ic_lucide_heart,
                                contentDescription = "حفظ في المفضلة",
                                selected = isSaved,
                                activeTint = extColors.warmGoldAccent,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.toggleSaveHadith(hadith, collectionName) }
                            )
                        }
                    }

                    hadith.cleanNarrator?.let { nar ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = extColors.warmGoldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "الراوي: $nar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(14.dp))

                    val fs = prefs.readingFontSize + if (prefs.comfortableReadingMode) 1.5f else 0f
                    val lh = fs * if (prefs.comfortableReadingMode) 1.95f else 1.8f
                    Text(
                        text = highlightedText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = fs.sp,
                            lineHeight = lh.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val separateIsnad = hadith.isnadAr?.takeIf { it.isNotBlank() && it != hadith.fullText }
                    if (!separateIsnad.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MishkatTextIconButton(
                            text = if (showIsnadPanel) "إخفاء سلسلة الإسناد" else "عرض سلسلة الإسناد منفصلة",
                            iconRes = if (showIsnadPanel) com.example.R.drawable.ic_lucide_chevron_up else com.example.R.drawable.ic_lucide_chevron_down,
                            onClick = { showIsnadPanel = !showIsnadPanel }
                        )
                        AnimatedVisibility(visible = showIsnadPanel) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = separateIsnad,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extColors.isnadText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Action Buttons inside Detail Page
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MishkatSecondaryButton(
                            text = "نسخ",
                            iconRes = com.example.R.drawable.ic_lucide_copy,
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Hadith", hadith.fullText))
                                viewModel.showMessage("تم نسخ نص الحديث")
                            },
                            modifier = Modifier.weight(1f),
                            reduceMotion = prefs.reduceMotion
                        )
                        MishkatSecondaryButton(
                            text = "مشاركة",
                            iconRes = com.example.R.drawable.ic_lucide_share_2,
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "من مكتبة مِشكاة:\n\n${hadith.fullText}\n\nالمصدر: $collectionName")
                                }
                                context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
                            },
                            modifier = Modifier.weight(1f),
                            reduceMotion = prefs.reduceMotion
                        )
                        MishkatSecondaryButton(
                            text = if (isSaved) "مُفضّل" else "مفضلة",
                            iconRes = if (isSaved) com.example.R.drawable.ic_lucide_heart_filled else com.example.R.drawable.ic_lucide_heart,
                            selected = isSaved,
                            onClick = { viewModel.toggleSaveHadith(hadith, collectionName) },
                            modifier = Modifier.weight(1f),
                            reduceMotion = prefs.reduceMotion
                        )
                    }
                }
            }

            // Source & Takhrij Metadata Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "التوثيق والمصدر",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    DetailMetaRow("المصنف", collectionName)
                    hadith.bookNameAr?.let { DetailMetaRow("الكتاب / الباب", it) }
                    hadith.reference?.let { DetailMetaRow("المرجع", it) }
                    hadith.cleanGrade?.let { DetailMetaRow("درجة الحديث", it) }
                    hadith.closingAr?.takeIf { it.isNotBlank() }?.let { DetailMetaRow("التخريج", it) }
                    Spacer(modifier = Modifier.height(4.dp))
                    MishkatSecondaryButton(
                        text = "عرض التخريج والمعلومات التفصيلية",
                        iconRes = com.example.R.drawable.ic_lucide_book_open,
                        onClick = { viewModel.openExplanation(hadith, collectionName) },
                        modifier = Modifier.fillMaxWidth(),
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }

            // Related Topics
            if (relatedTopics.isNotEmpty()) {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "الموضوعات المرتبطة بالحديث",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            relatedTopics.forEach { topic ->
                                MishkatCapsuleButton(
                                    label = "${topic.title} (${topic.hadithCount})",
                                    selected = false,
                                    iconRes = com.example.R.drawable.ic_lucide_book_open,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = {
                                        viewModel.closeHadithDetail()
                                        viewModel.selectTopic(topic, fromOutside = true)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Personal Note Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "فائدتي وملاحظتي على الحديث",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("اكتب فائدة أو تأملاً شخصياً للحفظ محلياً...") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp)
                    )
                    MishkatPrimaryButton(
                        text = "حفظ الملاحظة",
                        icon = Icons.Rounded.Save,
                        onClick = { viewModel.saveHadithNote(hadith.uniqueId, noteText) },
                        modifier = Modifier.fillMaxWidth(),
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }

            // Related Hadiths
            if (relatedHadiths.isNotEmpty()) {
                MishkatSectionHeader(
                    title = "أحاديث ذات صلة",
                    subtitle = "أحاديث تشترك مع هذا الحديث في نفس الموضوع"
                )
                relatedHadiths.forEach { rel ->
                    MishkatCard(
                        onClick = {
                            viewModel.openHadithDetail(
                                rel.hadith,
                                rel.collectionName,
                                relatedHadiths.map { it.hadith to it.collectionName }
                            )
                        },
                        reduceMotion = prefs.reduceMotion
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = rel.collectionName + (rel.bookName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = rel.hadith.fullText,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Bottom Sibling Prev/Next Navigation Bar
        if (detail.siblings.size > 1) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatSecondaryButton(
                        text = "السابق",
                        iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                        enabled = detail.currentIndex > 0,
                        onClick = { viewModel.navigateDetailSibling(-1) },
                        reduceMotion = prefs.reduceMotion
                    )
                    Text(
                        text = "${detail.currentIndex + 1} / ${detail.siblings.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MishkatSecondaryButton(
                        text = "التالي",
                        iconRes = com.example.R.drawable.ic_lucide_arrow_left,
                        enabled = detail.currentIndex < detail.siblings.lastIndex,
                        onClick = { viewModel.navigateDetailSibling(1) },
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.34f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.66f)
        )
    }
}
