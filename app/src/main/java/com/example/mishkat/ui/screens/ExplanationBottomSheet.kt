package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.components.MishkatCapsuleButton
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatGradeBadge
import com.example.mishkat.ui.components.MishkatIconBoxButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplanationBottomSheet(viewModel: MainViewModel) {
    if (!viewModel.explanationModalVisible) return
    val hadith = viewModel.explanationHadith
    val hasRemoteExp = !hadith?.resolvedHadeethEncId.isNullOrBlank()
    val reducedMotion = LocalReducedMotion.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { viewModel.closeExplanation() },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "التخريج والمعلومات الحديثية",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = viewModel.currentExplanation?.title
                            ?: viewModel.explanationCollectionName.ifBlank { "بيانات الحديث" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                MishkatIconBoxButton(
                    iconRes = com.example.R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    reduceMotion = reducedMotion,
                    onClick = { viewModel.closeExplanation() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val tabs = if (hasRemoteExp) {
                listOf(
                    "source" to "التخريج والمصدر",
                    "explanation" to "الشرح السردي",
                    "words" to "معاني الكلمات",
                    "benefits" to "الفوائد"
                )
            } else {
                listOf(
                    "source" to "التخريج والمصدر",
                    "isnad" to "الإسناد والمتن"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEach { (key, label) ->
                    MishkatCapsuleButton(
                        label = label,
                        selected = viewModel.activeExplanationTab == key,
                        reduceMotion = reducedMotion,
                        onClick = { viewModel.activeExplanationTab = key }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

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
                } else {
                    val exp = viewModel.currentExplanation
                    AnimatedContent(
                        targetState = viewModel.activeExplanationTab,
                        transitionSpec = {
                            if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                        },
                        label = "ExplanationTabSwap"
                    ) { activeTab ->
                    when (activeTab) {
                        "source" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                MishkatCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val col = viewModel.explanationCollectionName.ifBlank { "المصدر المعتمد" }
                                        Text("المصنف: $col", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        hadith?.bookNameAr?.let { Text("الكتاب / الباب: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith?.displayNumber?.let { Text("رقم الحديث: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith?.reference?.let { Text("المرجع: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        hadith?.cleanNarrator?.let { Text("الراوي: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith?.cleanGrade?.let { g ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text("الحكم:", style = MaterialTheme.typography.bodyMedium)
                                                MishkatGradeBadge(grade = g)
                                            }
                                        }
                                        hadith?.closingAr?.takeIf { it.isNotBlank() }?.let {
                                            HorizontalDivider()
                                            Text("التخريج والعزو: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                        exp?.reference?.let { Text("مرجع HadeethEnc: $it", style = MaterialTheme.typography.bodySmall) }
                                        exp?.attribution?.let { Text("العزو: $it", style = MaterialTheme.typography.bodySmall) }
                                    }
                                }
                            }
                        }

                        "isnad" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                hadith?.resolvedIsnad?.let { isnad ->
                                    MishkatCard {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text("الإسناد:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(isnad, style = MaterialTheme.typography.bodyMedium, lineHeight = 26.sp)
                                        }
                                    }
                                }
                                MishkatCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text("المتن النبوي:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val matnBody = if (hadith?.hasMissingMatn == true) {
                                            "المتن النبوي غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط)."
                                        } else {
                                            hadith?.resolvedMatn ?: hadith?.fullText ?: ""
                                        }
                                        Text(matnBody, style = MaterialTheme.typography.bodyLarge, lineHeight = 28.sp)
                                    }
                                }
                            }
                        }

                        "explanation" -> {
                            if (!viewModel.explanationError.isNullOrBlank()) {
                                Text(viewModel.explanationError!!, color = MaterialTheme.colorScheme.error)
                            } else {
                                Text(
                                    text = exp?.explanation ?: "لا يتوفر شرح سردي منشور لهذا الحديث حالياً.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 28.sp
                                )
                            }
                        }

                        "words" -> {
                            val words = exp?.wordsMeanings ?: emptyList()
                            if (words.isEmpty()) {
                                Text("لا تتوفر معاني مفردات مدرجة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    words.forEach { w ->
                                        MishkatCard {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(w.word ?: "", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(w.meaning ?: "", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "benefits" -> {
                            val hints = exp?.hints ?: emptyList()
                            if (hints.isEmpty()) {
                                Text("لا تتوفر فوائد مدرجة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    hints.forEachIndexed { idx, hint ->
                                        Text("${idx + 1}. $hint", style = MaterialTheme.typography.bodyMedium, lineHeight = 24.sp)
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
