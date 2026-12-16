package com.example.mishkat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplanationBottomSheet(viewModel: MainViewModel) {
    if (!viewModel.explanationModalVisible) return

    ModalBottomSheet(
        onDismissRequest = { viewModel.closeExplanation() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "موسوعة الأحاديث النبوية", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = viewModel.currentExplanation?.title ?: "شرح الحديث",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(onClick = { viewModel.closeExplanation() }) {
                    Text("إغلاق ✕", color = MaterialTheme.colorScheme.primary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "explanation" to "الشرح السردي",
                    "words" to "شرح الكلمات",
                    "benefits" to "الفوائد",
                    "source" to "المصدر"
                )
                tabs.forEach { (key, label) ->
                    FilterChip(
                        selected = viewModel.activeExplanationTab == key,
                        onClick = { viewModel.activeExplanationTab = key },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (viewModel.explanationLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (!viewModel.explanationError.isNullOrBlank()) {
                    Text(text = viewModel.explanationError!!, color = MaterialTheme.colorScheme.error)
                } else {
                    val exp = viewModel.currentExplanation
                    when (viewModel.activeExplanationTab) {
                        "explanation" -> {
                            Text(
                                text = exp?.explanation ?: "لا يتوفر شرح سردي لهذا الحديث في المصدر.",
                                fontSize = 15.sp,
                                lineHeight = 28.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        "words" -> {
                            val words = exp?.wordsMeanings ?: emptyList()
                            if (words.isEmpty()) {
                                Text("لا تتوفر معاني مفردات لهذا الحديث.", color = MaterialTheme.colorScheme.outline)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    words.forEach { w ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(10.dp),
                                            tonalElevation = 1.dp,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = w.word ?: "",
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 14.sp
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = w.meaning ?: "",
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        "benefits" -> {
                            val hints = exp?.hints ?: emptyList()
                            if (hints.isEmpty()) {
                                Text("لا تتوفر فوائد مدرجة لهذا الحديث.", color = MaterialTheme.colorScheme.outline)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    hints.forEachIndexed { idx, hint ->
                                        Text(
                                            text = "${idx + 1}. $hint",
                                            fontSize = 14.sp,
                                            lineHeight = 24.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        "source" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = "المرجع: ${exp?.reference ?: "غير متوفر"}", fontSize = 13.sp)
                                Text(text = "درجة الحديث: ${exp?.grade ?: "غير متوفرة"}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(text = "العزو: ${exp?.attribution ?: "غير متوفر"}", fontSize = 13.sp)
                                Text(text = "معرّف الموسوعة: ${exp?.id ?: "غير متوفر"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "المصدر: HadeethEnc.com — موسوعة الأحاديث النبوية.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
