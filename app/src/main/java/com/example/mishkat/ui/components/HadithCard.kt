package com.example.mishkat.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun HadithCard(
    hadith: Hadith,
    collectionName: String,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    matchBadge: String? = null,
    highlightQueryTerms: List<String> = emptyList(),
    accentStartBar: Boolean = false,
    onOpenDetail: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val isSaved = savedList.any { it.id == hadith.uniqueId }

    val resolvedIsnad = hadith.resolvedIsnad
    val resolvedMatn = hadith.resolvedMatn
    val hasSeparatedMatn = hadith.hasSeparateIsnadAndMatn && resolvedMatn != null
    val displayBodyText = if (hasSeparatedMatn) resolvedMatn!! else (resolvedMatn ?: "")
    val isLongText = displayBodyText.length > 360
    var expanded by remember(hadith.uniqueId) { mutableStateOf(!isLongText) }
    var moreMenuExpanded by remember(hadith.uniqueId) { mutableStateOf(false) }

    val matnAnnotated = remember(
        hadith.uniqueId,
        displayBodyText,
        resolvedIsnad,
        resolvedMatn,
        highlightQueryTerms,
        prefs.highlightMatnEnabled,
        prefs.showTashkeel,
        extColors.matnHighlightBg,
        extColors.queryHighlightBg,
        extColors.queryHighlightText,
        extColors.isnadText
    ) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = displayBodyText,
            isnadAr = if (hasSeparatedMatn) null else resolvedIsnad,
            matnAr = resolvedMatn,
            matnHighlightBg = extColors.matnHighlightBg,
            queryTerms = highlightQueryTerms,
            queryHighlightBg = extColors.queryHighlightBg,
            queryHighlightTextColor = extColors.queryHighlightText,
            isnadColor = extColors.isnadText,
            highlightMatn = prefs.highlightMatnEnabled && !hadith.hasMissingMatn,
            showTashkeel = prefs.showTashkeel
        )
    }

    MishkatCard(
        modifier = modifier
            .then(
                if (prefs.reduceMotion) Modifier
                else Modifier.animateContentSize(animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f))
            )
            .testTag("hadith_card_${hadith.uniqueId}"),
        onClick = onOpenDetail,
        reduceMotion = prefs.reduceMotion,
        cornerRadius = 20.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Header Row: Collection • Hadith # + Grade + Match badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sourceTitle = buildString {
                    append(collectionName)
                    hadith.displayNumber?.let { append(" • حديث $it") }
                }
                Text(
                    text = sourceTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                    MishkatHadithTypeBadge(isAthar = hadith.isAthar)
                    if (!matchBadge.isNullOrBlank()) {
                        Surface(
                            color = extColors.surfaceContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = matchBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2. Separated Isnad / Narrator Line (clean & legible)
            val narratorHeader = when {
                hasSeparatedMatn && !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                !hadith.cleanNarrator.isNullOrBlank() -> "عن ${hadith.cleanNarrator}"
                !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                else -> null
            }
            if (!narratorHeader.isNullOrBlank()) {
                val headerDisplay = if (prefs.showTashkeel) {
                    narratorHeader
                } else {
                    com.example.mishkat.data.search.ArabicNormalizer.stripTashkeelForDisplay(narratorHeader)
                }
                Text(
                    text = headerDisplay,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.isnadText,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 3. Dedicated Matn Container (`matn-surface`) or Missing-Matn Guard
            val fontSize = prefs.readingFontSize
            val lineHeight = if (prefs.comfortableReadingMode) fontSize * 1.9f else fontSize * 1.75f
            MatnSurfaceBox(
                accentStartBar = accentStartBar,
                cornerRadius = 12.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                if (hadith.hasMissingMatn) {
                    Text(
                        text = "تنبيه: المتن النبوي غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = matnAnnotated,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = fontSize.sp,
                            lineHeight = lineHeight.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = extColors.onMatnSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 6,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isLongText) {
                        Spacer(modifier = Modifier.height(6.dp))
                        MishkatTextIconButton(
                            text = if (expanded) "طيّ النص" else "اقرأ الحديث كاملاً",
                            iconRes = if (expanded) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down,
                            onClick = { expanded = !expanded }
                        )
                    }
                }
            }

            val bookOrClosing = hadith.bookNameAr ?: hadith.closingAr?.takeIf { it.isNotBlank() }
            if (!bookOrClosing.isNullOrBlank()) {
                Text(
                    text = bookOrClosing,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.65f))

            // 4. Unified Lucide Action Buttons: copy, share-2, heart, ellipsis + قراءة الحديث
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_copy,
                        contentDescription = "نسخ الحديث",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("copy_hadith_btn"),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val copyText = buildString {
                                append(hadith.fullText)
                                append("\n\n— ")
                                append(collectionName)
                                hadith.displayNumber?.let { append(" (#$it)") }
                            }
                            clipboard.setPrimaryClip(ClipData.newPlainText("Hadith", copyText))
                            viewModel.showMessage("تم نسخ نص الحديث")
                        }
                    )

                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_share_2,
                        contentDescription = "مشاركة الحديث",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("share_hadith_btn"),
                        onClick = {
                            val shareIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "من مكتبة مِشكاة:\n\n${hadith.fullText}\n\nالمصدر: $collectionName" +
                                        (hadith.displayNumber?.let { " (حديث $it)" } ?: "")
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة الحديث"))
                        }
                    )

                    MishkatIconBoxButton(
                        iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                        contentDescription = if (isSaved) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                        circular = true,
                        selected = isSaved,
                        activeTint = extColors.warmGoldAccent,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("save_hadith_btn"),
                        onClick = { viewModel.toggleSaveHadith(hadith, collectionName) }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatTextIconButton(
                        text = "شرح الحديث",
                        iconRes = R.drawable.ic_lucide_sparkles,
                        onClick = { viewModel.openHadithAiExplanation(hadith, collectionName) }
                    )

                    if (onOpenDetail != null) {
                        MishkatTextIconButton(
                            text = "قراءة",
                            iconRes = R.drawable.ic_lucide_book_open,
                            onClick = onOpenDetail
                        )
                    }

                    Box {
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_ellipsis,
                            contentDescription = "المزيد",
                            circular = true,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier.testTag("more_hadith_btn"),
                            onClick = { moreMenuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("شرح الحديث وتفسير كلماته (AI)") },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_lucide_sparkles), contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    viewModel.openHadithAiExplanation(hadith, collectionName)
                                }
                            )
                            if (onOpenDetail != null) {
                                DropdownMenuItem(
                                    text = { Text("فتح صفحة الحديث المستقلة") },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.ic_lucide_book_open), contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onOpenDetail()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("التخريج والمعلومات") },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_lucide_sliders), contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    viewModel.openExplanation(hadith, collectionName)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("تصميم بطاقة حديث") },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_lucide_bookmark), contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    viewModel.openCardDialog(hadith, collectionName)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
