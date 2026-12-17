package com.example.mishkat.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.components.MishkatCapsuleButton
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.components.MishkatPrimaryButton

enum class CardTemplate(
    val title: String,
    val bg: Color,
    val textCol: Color,
    val accentCol: Color,
    val borderCol: Color,
    val matnHighlightCol: Color
) {
    CLASSIC(
        "كلاسيكية عاجية",
        Color(0xFFF4F1E8), Color(0xFF1A2622), Color(0xFF9E7B34), Color(0xFFD4B77B), Color(0xFFE7EFEA)
    ),
    ROYAL(
        "ملكية خضراء",
        Color(0xFF102D2A), Color(0xFFFFFFFF), Color(0xFFD4B77B), Color(0xFF386B58), Color(0xFF19413A)
    ),
    MODERN(
        "عصرية نقية",
        Color(0xFFFFFFFF), Color(0xFF1A2622), Color(0xFF2C6350), Color(0xFFDAD4C4), Color(0xFFE9F0EC)
    ),
    NIGHT(
        "ليلية داكنة",
        Color(0xFF0A1C1A), Color(0xFFF4F1E8), Color(0xFFD4B77B), Color(0xFF2D554B), Color(0xFF173832)
    ),
    MANUSCRIPT(
        "مخطوطة تراثية",
        Color(0xFFFAF6EE), Color(0xFF2C221E), Color(0xFF8C6B32), Color(0xFFC8B494), Color(0xFFEFE7D4)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithCardDialog(hadith: Hadith, collectionName: String, onDismiss: () -> Unit) {
    var selectedTemplate by remember { mutableStateOf(CardTemplate.CLASSIC) }
    var showNarrator by remember { mutableStateOf(true) }
    var showSource by remember { mutableStateOf(true) }
    var fontSize by remember { mutableStateOf(18f) }
    val context = LocalContext.current

    val annotatedBody = remember(hadith.uniqueId, selectedTemplate) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = hadith.fullText,
            isnadAr = hadith.isnadAr,
            matnAr = hadith.matnAr,
            matnHighlightBg = selectedTemplate.matnHighlightCol
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "مُحرر بطاقات الحديث",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                MishkatIconBoxButton(
                    iconRes = com.example.R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(selectedTemplate.bg)
                    .border(1.5.dp, selectedTemplate.borderCol, RoundedCornerShape(20.dp))
                    .padding(22.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "مِشكاة · مكتبة الحديث النبوي",
                        style = MaterialTheme.typography.labelMedium,
                        color = selectedTemplate.accentCol,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = annotatedBody,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 1.75f).sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = selectedTemplate.textCol,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
                        Text(
                            text = "الراوي: ${hadith.cleanNarrator}",
                            style = MaterialTheme.typography.labelMedium,
                            color = selectedTemplate.accentCol
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (showSource) {
                        val ref = hadith.bookNameAr ?: hadith.reference ?: ""
                        Text(
                            text = if (ref.isNotBlank()) "المصدر: $collectionName · $ref" else "المصدر: $collectionName",
                            style = MaterialTheme.typography.bodySmall,
                            color = selectedTemplate.textCol.copy(alpha = 0.85f)
                        )
                    }
                    hadith.cleanGrade?.let { g ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "الدرجة: $g",
                            style = MaterialTheme.typography.labelSmall,
                            color = selectedTemplate.accentCol,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("اختر القالب البصري", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CardTemplate.entries.forEach { t ->
                    MishkatCapsuleButton(
                        label = t.title,
                        selected = selectedTemplate == t,
                        onClick = { selectedTemplate = t }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text("حجم الخط: ${fontSize.toInt()}sp", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = fontSize,
                onValueChange = { fontSize = it },
                valueRange = 14f..26f
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showNarrator, onCheckedChange = { showNarrator = it })
                    Text("إظهار الراوي", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showSource, onCheckedChange = { showSource = it })
                    Text("إظهار المصدر", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            MishkatPrimaryButton(
                text = "مشاركة نص البطاقة",
                iconRes = com.example.R.drawable.ic_lucide_share_2,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val shareIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            buildString {
                                append("من مكتبة مِشكاة:\n\n")
                                append(hadith.fullText)
                                if (showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
                                    append("\n\nالراوي: ${hadith.cleanNarrator}")
                                }
                                if (showSource) {
                                    append("\nالمصدر: $collectionName")
                                }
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
