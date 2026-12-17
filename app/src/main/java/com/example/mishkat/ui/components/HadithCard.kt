package com.example.mishkat.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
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
    onOpenDetail: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val isSaved = savedList.any { it.id == hadith.uniqueId }

    val fullText = hadith.fullText
    val isLongText = fullText.length > 380
    var expanded by remember(hadith.uniqueId) { mutableStateOf(!isLongText) }
    var moreMenuExpanded by remember(hadith.uniqueId) { mutableStateOf(false) }

    val matnAnnotated = remember(
        hadith.uniqueId,
        fullText,
        hadith.isnadAr,
        hadith.matnAr,
        highlightQueryTerms,
        extColors.matnHighlightBg,
        extColors.queryHighlightBg
    ) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = fullText,
            isnadAr = hadith.isnadAr,
            matnAr = hadith.matnAr,
            matnHighlightBg = extColors.matnHighlightBg,
            queryTerms = highlightQueryTerms,
            queryHighlightBg = extColors.queryHighlightBg,
            queryHighlightTextColor = extColors.queryHighlightText,
            isnadColor = extColors.isnadText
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
        reduceMotion = prefs.reduceMotion
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 1. Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val numStr = hadith.displayNumber
                    if (!numStr.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "#$numStr",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = collectionName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val bookOrRef = hadith.bookNameAr ?: hadith.inBookReference ?: hadith.reference
                        if (!bookOrRef.isNullOrBlank()) {
                            Text(
                                text = bookOrRef,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                    if (!matchBadge.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = matchBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2. Independent Narrator Row
            val narrator = hadith.cleanNarrator
            if (!narrator.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "الراوي",
                            tint = extColors.warmGoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "الراوي: $narrator",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.55f))
            Spacer(modifier = Modifier.height(12.dp))

            // 3. Highlighted Hadith Text
            val fontSize = prefs.readingFontSize
            val lineHeight = if (prefs.comfortableReadingMode) fontSize * 1.9f else fontSize * 1.72f
            Text(
                text = matnAnnotated,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = fontSize.sp,
                    lineHeight = lineHeight.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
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

            hadith.closingAr?.takeIf { it.isNotBlank() }?.let { closing ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = closing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.55f))
            Spacer(modifier = Modifier.height(8.dp))

            // 4. Unified Lucide Action Buttons: copy, share-2, heart, ellipsis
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
                        selected = isSaved,
                        activeTint = extColors.warmGoldAccent,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("save_hadith_btn"),
                        onClick = { viewModel.toggleSaveHadith(hadith, collectionName) }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onOpenDetail != null) {
                        MishkatTextIconButton(
                            text = "قراءة مستقلة",
                            iconRes = R.drawable.ic_lucide_book_open,
                            onClick = onOpenDetail
                        )
                    }

                    Box {
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_ellipsis,
                            contentDescription = "المزيد",
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier.testTag("more_hadith_btn"),
                            onClick = { moreMenuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false }
                        ) {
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
