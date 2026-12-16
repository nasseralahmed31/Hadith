package com.example.mishkat.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

enum class CardTemplate(val title: String, val bg: Color, val textCol: Color, val accentCol: Color, val borderCol: Color) {
    CLASSIC("كلاسيكية عاجية", Color(0xFFF4F1E8), Color(0xFF1D2925), Color(0xFFD4B77B), Color(0xFFD4B77B)),
    ROYAL("ملكية خضراء", Color(0xFF102D2A), Color(0xFFFFFFFF), Color(0xFFD4B77B), Color(0xFF386B58)),
    MODERN("عصرية نقية", Color(0xFFFFFFFF), Color(0xFF1D2925), Color(0xFF386B58), Color(0xFFEBE6D8)),
    NIGHT("ليلية داكنة", Color(0xFF0A1C1A), Color(0xFFF4F1E8), Color(0xFFD4B77B), Color(0xFF386B58)),
    MANUSCRIPT("مخطوطة تراثية", Color(0xFFFAF6EE), Color(0xFF2C221E), Color(0xFF9E7C45), Color(0xFFC8B494))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithCardDialog(hadith: Hadith, collectionName: String, onDismiss: () -> Unit) {
    var selectedTemplate by remember { mutableStateOf(CardTemplate.CLASSIC) }
    var showNarrator by remember { mutableStateOf(true) }
    var showSource by remember { mutableStateOf(true) }
    var fontSize by remember { mutableStateOf(18f) }
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "مُحرر بطاقات الحديث", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = onDismiss) { Text("إغلاق ✕") }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Card Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(selectedTemplate.bg)
                    .border(2.dp, selectedTemplate.borderCol, RoundedCornerShape(20.dp))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "مِشكاة · موسوعة الحديث الشريف",
                        fontSize = 11.sp,
                        color = selectedTemplate.accentCol,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "﴿ ۞ ﴾",
                        fontSize = 20.sp,
                        color = selectedTemplate.accentCol
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = hadith.fullText,
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.Medium,
                        color = selectedTemplate.textCol,
                        textAlign = TextAlign.Center,
                        lineHeight = (fontSize * 1.6f).sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    if (showNarrator && !hadith.narrator.isNullOrBlank()) {
                        Text(
                            text = "الراوي: ${hadith.narrator}",
                            fontSize = 12.sp,
                            color = selectedTemplate.accentCol
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (showSource) {
                        Text(
                            text = "المصدر: $collectionName (${hadith.reference ?: hadith.inBookReference ?: ""})",
                            fontSize = 11.sp,
                            color = selectedTemplate.textCol.copy(alpha = 0.8f)
                        )
                    }
                    if (!hadith.gradeAr.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "الدرجة: ${hadith.gradeAr}",
                            fontSize = 11.sp,
                            color = selectedTemplate.accentCol,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(text = "اختر القالب البصري", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CardTemplate.values().forEach { t ->
                    FilterChip(
                        selected = selectedTemplate == t,
                        onClick = { selectedTemplate = t },
                        label = { Text(t.title) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = "حجم الخط: ${fontSize.toInt()}sp", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = fontSize,
                onValueChange = { fontSize = it },
                valueRange = 14f..26f
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showNarrator, onCheckedChange = { showNarrator = it })
                    Text("إظهار الراوي", fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showSource, onCheckedChange = { showSource = it })
                    Text("إظهار المصدر", fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val shareIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "من تطبيق مِشكاة:\n\n${hadith.fullText}\n\nالراوي: ${hadith.narrator ?: "غير متوفر"}\nالمصدر: $collectionName")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة بطاقة الحديث"))
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(text = "مشاركة بطاقة الحديث", fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
