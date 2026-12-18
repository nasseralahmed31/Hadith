package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.mishkat.data.ai.HadithAiUiState
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithAiExplanationBottomSheet(viewModel: MainViewModel) {
    if (!viewModel.hadithAiSheetVisible) return

    val hadith = viewModel.selectedAiHadith ?: return
    val collectionName = viewModel.selectedAiCollectionName.ifBlank { "مكتبة مشكاة" }
    val uiState = viewModel.hadithAiUiState.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val context = LocalContext.current

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableStateOf("general") }

    ModalBottomSheet(
        onDismissRequest = { viewModel.dismissHadithAiSheet() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("hadith_ai_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header with Sparkles & Titles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "شرح وبيان بالذكاء الاصطناعي",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val titleText = when (uiState) {
                            is HadithAiUiState.Success -> uiState.explanation.title
                            else -> hadith.bookNameAr ?: collectionName
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.dismissHadithAiSheet() },
                    modifier = Modifier.testTag("ai_sheet_close_btn")
                )
            }

            // Tags row: Hadith Type, Grade, Collection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MishkatHadithTypeBadge(isAthar = hadith.isAthar)
                hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                Surface(
                    color = extColors.surfaceContainerLow,
                    shape = CircleShape
                ) {
                    Text(
                        text = collectionName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = extColors.cardBorder)

            // 2. Navigation Chips for Explanation Subsections
            val tabs = listOf(
                "general" to ("الشرح الإجمالي" to R.drawable.ic_lucide_book_open),
                "context" to ("السياق والمناسبة" to R.drawable.ic_lucide_history),
                "vocab" to ("غريب الكلمات" to R.drawable.ic_lucide_sparkles),
                "benefits" to ("الفوائد والدروس" to R.drawable.ic_lucide_bookmark),
                "guidance" to ("العمل والتطبيق" to R.drawable.ic_lucide_heart)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEach { (key, pair) ->
                    val (label, iconRes) = pair
                    MishkatCapsuleButton(
                        label = label,
                        iconRes = iconRes,
                        selected = selectedTab == key,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { selectedTab = key }
                    )
                }
            }

            // 3. Body Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                when (uiState) {
                    HadithAiUiState.Idle -> Unit

                    is HadithAiUiState.Loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "جارٍ تحليل الحديث وتوليد الشرح والسياق والمفردات...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is HadithAiUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                            MishkatPrimaryButton(
                                text = "إعادة المحاولة",
                                iconRes = R.drawable.ic_lucide_refresh_cw,
                                pillShape = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.retryHadithAiExplanation(forceRefresh = true) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    is HadithAiUiState.Success -> {
                        val exp = uiState.explanation
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            when (selectedTab) {
                                "general" -> {
                                    // Matn Surface Card
                                    Surface(
                                        color = extColors.matnSurface,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "متن الحديث النبوي الشريف",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            val matnText = hadith.resolvedMatn ?: hadith.fullText
                                            Text(
                                                text = matnText,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = extColors.onMatnSurface,
                                                lineHeight = 28.sp
                                            )
                                        }
                                    }

                                    // General Explanation Card
                                    MishkatCard(reduceMotion = prefs.reduceMotion) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "المعنى الإجمالي والمقصد الشرعي",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = exp.generalExplanation,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                lineHeight = 27.sp
                                            )
                                        }
                                    }

                                    // Scholarly Summary Quote
                                    if (exp.scholarlySummary.isNotBlank()) {
                                        Surface(
                                            color = extColors.surfaceContainerLow,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, extColors.cardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Text(
                                                    text = "خلاصة جامعة",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "«${exp.scholarlySummary}»",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    lineHeight = 24.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                "context" -> {
                                    MishkatCard(reduceMotion = prefs.reduceMotion) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "سياق الحديث وسبب الورود",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = exp.contextAndOccasion,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                lineHeight = 27.sp
                                            )
                                        }
                                    }

                                    hadith.cleanNarrator?.let { narrator ->
                                        Surface(
                                            color = extColors.surfaceContainerLow,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, extColors.cardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_lucide_history),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "راوي الحديث",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = narrator,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                "vocab" -> {
                                    if (exp.vocabulary.isEmpty()) {
                                        Text(
                                            text = "ألفاظ الحديث واضحة وجلية المعنى وسليمة الفهم.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            exp.vocabulary.forEach { item ->
                                                MishkatCard(reduceMotion = prefs.reduceMotion) {
                                                    Column(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = item.word,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                            if (item.root.isNotBlank()) {
                                                                Surface(
                                                                    color = extColors.gradeSahihBg,
                                                                    shape = CircleShape
                                                                ) {
                                                                    Text(
                                                                        text = "الجذر: ${item.root}",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = extColors.gradeSahihText,
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = item.meaning,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            lineHeight = 24.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                "benefits" -> {
                                    if (exp.benefits.isEmpty()) {
                                        Text(
                                            text = "تتضمن أحكام الحديث فوائد عظيمة في الاعتقاد والعمل.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            exp.benefits.forEachIndexed { idx, benefit ->
                                                MishkatCard(reduceMotion = prefs.reduceMotion) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(14.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.primaryContainer,
                                                            shape = CircleShape,
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text(
                                                                    text = "${idx + 1}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = benefit,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            lineHeight = 25.sp,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                "guidance" -> {
                                    if (exp.practicalGuidance.isEmpty()) {
                                        Text(
                                            text = "من هدي الحديث استحضار النية وتطبيق السنة في سائر شؤون الحياة.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            exp.practicalGuidance.forEachIndexed { idx, guide ->
                                                Surface(
                                                    color = extColors.surfaceContainerLow,
                                                    shape = RoundedCornerShape(14.dp),
                                                    border = BorderStroke(1.dp, extColors.cardBorder),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(14.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(id = R.drawable.ic_lucide_heart),
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Text(
                                                            text = guide,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            lineHeight = 24.sp,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Action Buttons Footer
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MishkatSecondaryButton(
                                    text = "نسخ الشرح كاملاً",
                                    iconRes = R.drawable.ic_lucide_copy,
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val copyText = buildString {
                                            appendLine("عنوان الحديث: ${exp.title}")
                                            appendLine("المصنف: $collectionName")
                                            appendLine("المتن: ${hadith.resolvedMatn ?: hadith.fullText}")
                                            appendLine()
                                            appendLine("الشرح الإجمالي: ${exp.generalExplanation}")
                                            appendLine()
                                            appendLine("السياق والمناسبة: ${exp.contextAndOccasion}")
                                            if (exp.vocabulary.isNotEmpty()) {
                                                appendLine()
                                                appendLine("غريب الكلمات:")
                                                exp.vocabulary.forEach { v ->
                                                    appendLine("• ${v.word} (${v.root}): ${v.meaning}")
                                                }
                                            }
                                            if (exp.benefits.isNotEmpty()) {
                                                appendLine()
                                                appendLine("الفوائد والدروس:")
                                                exp.benefits.forEachIndexed { i, b ->
                                                    appendLine("${i + 1}. $b")
                                                }
                                            }
                                        }.trim()
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("HadithExplanation", copyText))
                                        viewModel.showMessage("تم نسخ الشرح والفوائد بنجاح")
                                    }
                                )
                                MishkatSecondaryButton(
                                    text = "مشاركة",
                                    iconRes = R.drawable.ic_lucide_share_2,
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val shareBody = "«${hadith.resolvedMatn ?: hadith.fullText}»\n\nالشرح: ${exp.generalExplanation}\n\nتطبيق مشكاة"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareBody)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "مشاركة شرح الحديث"))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
