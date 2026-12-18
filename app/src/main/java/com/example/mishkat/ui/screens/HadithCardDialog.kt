package com.example.mishkat.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.components.MishkatPrimaryButton
import com.example.mishkat.ui.theme.LocalReadingFontFamily

enum class CardTemplate(
    val title: String,
    val bgTop: Color,
    val bgBottom: Color,
    val textCol: Color,
    val accentCol: Color,
    val borderCol: Color,
    val matnHighlightCol: Color
) {
    CLASSIC(
        "عاجية",
        Color(0xFFFAF6EE), Color(0xFFEDE4D2),
        Color(0xFF1A2622), Color(0xFF8C6923), Color(0xFFD0B886), Color(0xFFE3ECE6)
    ),
    ROYAL(
        "ملكية",
        Color(0xFF134137), Color(0xFF0A241E),
        Color(0xFFFDFBF6), Color(0xFFE3C47C), Color(0xFF427362), Color(0xFF1E5245)
    ),
    MODERN(
        "نقية",
        Color(0xFFFFFFFF), Color(0xFFF3F6F4),
        Color(0xFF13221D), Color(0xFF1D5D49), Color(0xFFCFD8D3), Color(0xFFE4EFEA)
    ),
    NIGHT(
        "ليلية",
        Color(0xFF121C19), Color(0xFF070C0B),
        Color(0xFFF3EFE6), Color(0xFFDDBB6E), Color(0xFF2D433C), Color(0xFF1A2E28)
    ),
    MANUSCRIPT(
        "مخطوطة",
        Color(0xFFFDF9F1), Color(0xFFEEDFC3),
        Color(0xFF2B1F17), Color(0xFF7D5821), Color(0xFFC2A373), Color(0xFFE9DEC7)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithCardDialog(hadith: Hadith, collectionName: String, onDismiss: () -> Unit) {
    var selectedTemplate by remember { mutableStateOf(CardTemplate.ROYAL) }
    var showNarrator by remember { mutableStateOf(true) }
    var showSource by remember { mutableStateOf(true) }
    var showGrade by remember { mutableStateOf(true) }
    var fontSize by remember { mutableStateOf(19f) }
    val readingFont = LocalReadingFontFamily.current
    val context = LocalContext.current

    val annotatedBody = remember(hadith.uniqueId, selectedTemplate) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = hadith.resolvedMatn ?: hadith.fullText,
            isnadAr = if (hadith.hasSeparateIsnadAndMatn) null else hadith.resolvedIsnad,
            matnAr = hadith.resolvedMatn,
            matnHighlightBg = selectedTemplate.matnHighlightCol
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "مُصمّم بطاقة الحديث",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اختر الطابع البصري المناسب للمشاركة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    onClick = onDismiss
                )
            }

            // Ornamental Manuscript Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(selectedTemplate.bgTop, selectedTemplate.bgBottom)
                        )
                    )
                    .border(1.2.dp, selectedTemplate.borderCol, RoundedCornerShape(24.dp))
                    .padding(10.dp)
            ) {
                // Inner hairline manuscript frame
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.75.dp, selectedTemplate.accentCol.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Top geometric diamond ornament + brand wordmark
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OrnamentDividerLine(selectedTemplate.accentCol, Modifier.width(34.dp))
                            Canvas(modifier = Modifier.size(10.dp)) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val r = size.minDimension / 2f
                                val path = Path().apply {
                                    moveTo(cx, cy - r)
                                    lineTo(cx + r, cy)
                                    lineTo(cx, cy + r)
                                    lineTo(cx - r, cy)
                                    close()
                                }
                                drawPath(path, color = selectedTemplate.accentCol)
                            }
                            OrnamentDividerLine(selectedTemplate.accentCol, Modifier.width(34.dp))
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = hadith.hadithType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = selectedTemplate.accentCol,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "«",
                            fontFamily = readingFont,
                            fontSize = 26.sp,
                            color = selectedTemplate.accentCol.copy(alpha = 0.55f),
                            lineHeight = 18.sp
                        )
                        Text(
                            text = annotatedBody,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = readingFont,
                                fontSize = fontSize.sp,
                                lineHeight = (fontSize * 1.82f).sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = selectedTemplate.textCol,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "»",
                            fontFamily = readingFont,
                            fontSize = 26.sp,
                            color = selectedTemplate.accentCol.copy(alpha = 0.55f),
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OrnamentDividerLine(selectedTemplate.accentCol.copy(alpha = 0.5f), Modifier.width(84.dp))

                        Spacer(modifier = Modifier.height(10.dp))

                        if (showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
                            Text(
                                text = "عن ${hadith.cleanNarrator}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = readingFont),
                                color = selectedTemplate.accentCol,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        if (showSource) {
                            val ref = hadith.displayNumber?.let { "حديث $it" } ?: hadith.bookNameAr ?: ""
                            Text(
                                text = if (ref.isNotBlank()) "$collectionName • $ref" else collectionName,
                                style = MaterialTheme.typography.bodySmall,
                                color = selectedTemplate.textCol.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                        }

                        if (showGrade) {
                            hadith.cleanGrade?.let { g ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = selectedTemplate.accentCol.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    border = BorderStroke(0.6.dp, selectedTemplate.accentCol.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = g,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = selectedTemplate.accentCol,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "مِشكاة · مكتبة الحديث النبوي",
                            style = MaterialTheme.typography.labelSmall,
                            color = selectedTemplate.textCol.copy(alpha = 0.52f)
                        )
                    }
                }
            }

            // Visual Color Swatch Template Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "القوالب اللونية",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CardTemplate.entries.forEach { t ->
                        val selected = selectedTemplate == t
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.8.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedTemplate = t }
                                .testTag("card_template_${t.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(t.bgTop, t.bgBottom)))
                                        .border(1.5.dp, t.accentCol, CircleShape)
                                )
                                Text(
                                    text = t.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Font size slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("حجم الخط", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${fontSize.toInt()} sp",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 14f..26f
                )
            }

            // Compact filter chips instead of clunky checkboxes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = showNarrator,
                    onClick = { showNarrator = !showNarrator },
                    label = { Text("الراوي") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = showSource,
                    onClick = { showSource = !showSource },
                    label = { Text("المصدر") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = showGrade,
                    onClick = { showGrade = !showGrade },
                    label = { Text("الدرجة") },
                    modifier = Modifier.weight(1f)
                )
            }

            MishkatPrimaryButton(
                text = "مشاركة نص البطاقة",
                iconRes = R.drawable.ic_lucide_share_2,
                pillShape = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val shareIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            buildString {
                                append("«${hadith.resolvedMatn ?: hadith.fullText}»")
                                if (showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
                                    append("\n\nعن ${hadith.cleanNarrator}")
                                }
                                if (showSource) {
                                    append("\nالمصدر: $collectionName")
                                    hadith.displayNumber?.let { append(" • حديث $it") }
                                }
                                if (showGrade) {
                                    hadith.cleanGrade?.let { append("\nالدرجة: $it") }
                                }
                                append("\n\n— مِشكاة")
                            }
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة بطاقة الحديث"))
                }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun OrnamentDividerLine(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.height(2.dp)) {
        drawLine(
            color = color.copy(alpha = 0.65f),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx()
        )
    }
}
