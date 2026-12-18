package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.ai.ArabicWordExtractor
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.HadithLargeStyle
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
    val systemDark = isSystemInDarkTheme()
    val currentlyDark = when (prefs.themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val isSaved = savedList.any { it.id == hadith.uniqueId }
    val isBookmarked = bookmarks.any { it.id == hadith.uniqueId }
    val existingNote = notes.find { it.hadithId == hadith.uniqueId }?.note ?: ""
    var noteText by remember(hadith.uniqueId, existingNote) { mutableStateOf(existingNote) }
    var showIsnadPanel by remember(hadith.uniqueId) { mutableStateOf(false) }

    val relatedTopics = viewModel.detailRelatedTopics
    val relatedHadiths = viewModel.detailRelatedHadiths

    val resolvedIsnad = hadith.resolvedIsnad
    val resolvedMatn = hadith.resolvedMatn
    val hasSeparatedMatn = hadith.hasSeparateIsnadAndMatn && resolvedMatn != null

    val highlightedText = remember(
        hadith.uniqueId,
        hadith.fullText,
        resolvedIsnad,
        resolvedMatn,
        prefs.highlightMatnEnabled,
        prefs.showTashkeel,
        extColors.matnHighlightBg,
        extColors.isnadText
    ) {
        val targetText = if (hasSeparatedMatn) resolvedMatn!! else (resolvedMatn ?: "")
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = targetText,
            isnadAr = if (hasSeparatedMatn) null else resolvedIsnad,
            matnAr = resolvedMatn,
            matnHighlightBg = extColors.matnHighlightBg,
            isnadColor = extColors.isnadText,
            highlightMatn = prefs.highlightMatnEnabled && !hadith.hasMissingMatn,
            showTashkeel = prefs.showTashkeel
        )
    }

    val selectedWordRange = viewModel.selectedWordToken
        ?.takeIf { viewModel.selectedWordHadith?.uniqueId == hadith.uniqueId }
        ?.range
    val activeWordBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val activeWordColor = MaterialTheme.colorScheme.primary
    val interactiveMatnText = remember(highlightedText, selectedWordRange, activeWordBg, activeWordColor) {
        if (selectedWordRange == null || selectedWordRange.isEmpty() ||
            selectedWordRange.first < 0 || selectedWordRange.last >= highlightedText.length
        ) {
            highlightedText
        } else {
            val builder = AnnotatedString.Builder(highlightedText)
            builder.addStyle(
                SpanStyle(
                    background = activeWordBg,
                    color = activeWordColor,
                    fontWeight = FontWeight.Bold
                ),
                start = selectedWordRange.first,
                end = selectedWordRange.last + 1
            )
            builder.toAnnotatedString()
        }
    }
    val cachedWords = viewModel.cachedWordsForDetailHadith

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hadith_detail_screen")
    ) {
        // 1. Contextual Reader Top Bar
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        contentDescription = "رجوع",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.closeHadithDetail() },
                        modifier = Modifier.testTag("detail_back_btn")
                    )
                    Column {
                        Text(
                            text = collectionName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = listOfNotNull(
                            hadith.bookNameAr,
                            hadith.displayNumber?.let { "حديث $it" }
                        ).joinToString(" • ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MishkatIconBoxButton(
                        iconRes = if (currentlyDark) R.drawable.ic_lucide_sun else R.drawable.ic_lucide_moon,
                        contentDescription = if (currentlyDark) "الوضع الفاتح" else "الوضع الليلي",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("detail_theme_toggle_btn"),
                        onClick = { viewModel.setTheme(if (currentlyDark) "light" else "dark") }
                    )
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_bookmark,
                        contentDescription = "علامة مرجعية",
                        circular = true,
                        selected = isBookmarked,
                        activeTint = MaterialTheme.colorScheme.primary,
                        reduceMotion = prefs.reduceMotion,
                        onClick = {
                            viewModel.toggleBookmarkHadith(
                                hadith,
                                collectionName,
                                hadith.bookNameAr ?: ""
                            )
                        }
                    )
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        // 2. Font Size Quick Control Strip (أ- / size / أ+)
        Surface(color = extColors.surfaceContainerLow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "حجم خط القراءة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = {
                            if (prefs.readingFontSize > 14f) {
                                viewModel.setReadingFontSize(prefs.readingFontSize - 1f)
                            }
                        },
                        enabled = prefs.readingFontSize > 14f,
                        color = extColors.surfaceBright,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "أ-",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "${prefs.readingFontSize.toInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    Surface(
                        onClick = {
                            if (prefs.readingFontSize < 26f) {
                                viewModel.setReadingFontSize(prefs.readingFontSize + 1f)
                            }
                        },
                        enabled = prefs.readingFontSize < 26f,
                        color = extColors.surfaceBright,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "أ+",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        // 3. Focused Reading Canvas
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Number & Grade Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = hadith.displayNumber?.let { "الحديث رقم $it" } ?: collectionName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                    MishkatHadithTypeBadge(isAthar = hadith.isAthar)
                }
            }

            // Separated Isnad & Narrator Section
            val narratorLine = resolvedIsnad ?: hadith.cleanNarrator?.let { "عن $it" }
            if (!narratorLine.isNullOrBlank()) {
                val displayIsnad = if (prefs.showTashkeel) narratorLine else ArabicNormalizer.stripTashkeelForDisplay(narratorLine)
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("detail_isnad_section")
                ) {
                    Text(
                        text = "الإسناد والراوي",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = displayIsnad,
                        style = MaterialTheme.typography.bodyLarge,
                        color = extColors.isnadText,
                        modifier = Modifier.testTag("detail_isnad_text")
                    )
                }
            }

            // Matn (Highlighted & Spacious) — OR explicit missing-Matn notice (never display Isnad alone as complete Matn)
            val fs = prefs.readingFontSize + if (prefs.comfortableReadingMode) 1.5f else 0f
            val lh = fs * if (prefs.comfortableReadingMode) 1.95f else 1.85f
            MatnSurfaceBox(
                withBorder = true,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(20.dp),
                modifier = Modifier.testTag("detail_matn_box")
            ) {
                if (hadith.hasMissingMatn) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_missing_matn_notice")
                    ) {
                        Text(
                            text = "تنبيه التحقق: المتن النبوي غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط)، ولا يُعرض كحديث مكتمل.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    var matnTextLayout by remember(hadith.uniqueId) { mutableStateOf<TextLayoutResult?>(null) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hadith.isChapterHeadingOnly) "عنوان باب" else "المتن النبوي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            shape = CircleShape,
                            modifier = Modifier.testTag("detail_word_tap_hint")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.word_meaning_tap_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = interactiveMatnText,
                        style = HadithLargeStyle.copy(
                            fontSize = fs.sp,
                            lineHeight = lh.sp
                        ),
                        color = extColors.onMatnSurface,
                        onTextLayout = { matnTextLayout = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(interactiveMatnText.text, hadith.uniqueId) {
                                detectTapGestures { offset ->
                                    val layout = matnTextLayout ?: return@detectTapGestures
                                    val charIndex = layout.getOffsetForPosition(offset)
                                    val extracted = ArabicWordExtractor.extractWordAt(
                                        text = interactiveMatnText.text,
                                        charOffset = charIndex
                                    )
                                    if (extracted != null) {
                                        viewModel.explainHadithWord(
                                            hadith = hadith,
                                            collectionName = collectionName,
                                            token = extracted
                                        )
                                    }
                                }
                            }
                            .testTag("detail_matn_text")
                    )

                    if (cachedWords.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.word_meaning_cached_chip_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            cachedWords.forEach { cached ->
                                MishkatCapsuleButton(
                                    label = cached.vocalizedWord,
                                    selected = viewModel.selectedWordToken?.normalizedWord == cached.normalizedWord,
                                    iconRes = R.drawable.ic_lucide_sparkles,
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.testTag("cached_word_chip_${cached.normalizedWord}"),
                                    onClick = { viewModel.openCachedWordMeaning(cached) }
                                )
                            }
                        }
                    }
                }
            }

            // Advanced AI Hadith & Word Explanation Button
            MishkatAdvancedAiExplainButton(
                onClick = { viewModel.openHadithAiExplanation(hadith, collectionName) },
                reduceMotion = prefs.reduceMotion
            )

            // 3-Column Action Row (نسخ / مشاركة / حفظ)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MishkatSecondaryButton(
                    text = "نسخ",
                    iconRes = R.drawable.ic_lucide_copy,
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
                    iconRes = R.drawable.ic_lucide_share_2,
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
                    text = if (isSaved) "محفوظ" else "حفظ",
                    iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                    selected = isSaved,
                    onClick = { viewModel.toggleSaveHadith(hadith, collectionName) },
                    modifier = Modifier.weight(1f),
                    reduceMotion = prefs.reduceMotion
                )
            }

            // Metadata & Takhrij Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hadith.cleanNarrator?.let { DetailMetaRow("الراوي الأعلى", it) }
                    DetailMetaRow("المصنف", collectionName)
                    hadith.bookNameAr?.let { DetailMetaRow("الكتاب / الباب", it) }
                    hadith.reference?.let { DetailMetaRow("المرجع", it) }
                    hadith.closingAr?.takeIf { it.isNotBlank() }?.let { DetailMetaRow("التخريج", it) }
                    Spacer(modifier = Modifier.height(4.dp))
                    MishkatSecondaryButton(
                        text = "عرض التخريج والمعلومات التفصيلية",
                        iconRes = R.drawable.ic_lucide_book_open,
                        onClick = { viewModel.openExplanation(hadith, collectionName) },
                        modifier = Modifier.fillMaxWidth(),
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }

            // Optional separate full Isnad toggle when available
            if (!resolvedIsnad.isNullOrBlank()) {
                MishkatTextIconButton(
                    text = if (showIsnadPanel) "إخفاء الإسناد المفصل" else "عرض الإسناد في بطاقة مستقلة",
                    iconRes = if (showIsnadPanel) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down,
                    onClick = { showIsnadPanel = !showIsnadPanel }
                )
                AnimatedVisibility(visible = showIsnadPanel) {
                    Surface(
                        color = extColors.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (prefs.showTashkeel) resolvedIsnad else ArabicNormalizer.stripTashkeelForDisplay(resolvedIsnad),
                            style = MaterialTheme.typography.bodyMedium,
                            color = extColors.isnadText,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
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
                                    iconRes = R.drawable.ic_lucide_book_open,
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
                        shape = RoundedCornerShape(14.dp)
                    )
                    MishkatPrimaryButton(
                        text = "حفظ الملاحظة",
                        icon = Icons.Rounded.Save,
                        pillShape = true,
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
                                text = if (prefs.showTashkeel) rel.hadith.fullText else ArabicNormalizer.stripTashkeelForDisplay(rel.hadith.fullText),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 4. Pinned Previous / Next Hadith Footer
        if (detail.siblings.size > 1) {
            HorizontalDivider(color = extColors.cardBorder)
            Surface(color = extColors.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatSecondaryButton(
                        text = "الحديث السابق",
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        enabled = detail.currentIndex > 0,
                        pillShape = true,
                        onClick = { viewModel.navigateDetailSibling(-1) },
                        modifier = Modifier.weight(1f),
                        reduceMotion = prefs.reduceMotion
                    )
                    MishkatSecondaryButton(
                        text = "الحديث التالي",
                        trailingIconRes = R.drawable.ic_lucide_arrow_left,
                        enabled = detail.currentIndex < detail.siblings.lastIndex,
                        selected = true,
                        pillShape = true,
                        onClick = { viewModel.navigateDetailSibling(1) },
                        modifier = Modifier.weight(1f),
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.34f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.66f)
        )
    }
}
