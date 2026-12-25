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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.audit.CloseContentKind
import com.example.mishkat.data.audit.TakhrijCloseParser
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.vocabulary.VocabularyEntry
import com.example.mishkat.data.vocabulary.VocabularyStore
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.components.MishkatCapsuleButton
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatGradeBadge
import com.example.mishkat.ui.components.MishkatIconBoxButton

/**
 * Local-only Hadith reference, takhrij, isnad, grade, and approved vocabulary sheet.
 * Contains zero remote API calls and zero hadith commentary/explanation features.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithReferenceBottomSheet(viewModel: MainViewModel) {
    if (!viewModel.referenceModalVisible) return
    val hadith = viewModel.referenceHadith ?: return
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsedClose = remember(hadith.uniqueId, hadith.closingAr) {
        val rawClose = hadith.closingAr?.trim().orEmpty()
        if (rawClose.isEmpty()) null
        else TakhrijCloseParser.parse(
            CatalogItem(
                uid = hadith.uniqueId,
                cid = hadith.collectionId.orEmpty(),
                bname = hadith.bookNameAr.orEmpty(),
                txt = hadith.fullText,
                matn = hadith.resolvedMatn.orEmpty(),
                close = rawClose
            )
        )
    }

    val approvedVocab by produceState<List<VocabularyEntry>>(initialValue = emptyList(), hadith.uniqueId) {
        value = runCatching {
            VocabularyStore.getInstance(context).getEntriesForHadith(hadith.uniqueId, approvedOnly = true)
        }.getOrDefault(emptyList())
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.closeHadithReference() },
        sheetState = sheetState,
        modifier = Modifier.testTag("hadith_reference_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "التخريج والمعلومات الحديثية (محلي)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = viewModel.referenceCollectionName.ifBlank { "بيانات الحديث" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    reduceMotion = reducedMotion,
                    onClick = { viewModel.closeHadithReference() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val tabs = buildList {
                add("source" to "التخريج والمصدر")
                add("isnad" to "الإسناد والمتن")
                if (approvedVocab.isNotEmpty()) {
                    add("vocab" to "معاني المفردات")
                }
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
                        selected = viewModel.activeReferenceTab == key,
                        reduceMotion = reducedMotion,
                        onClick = { viewModel.activeReferenceTab = key }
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
                AnimatedContent(
                    targetState = if (tabs.any { it.first == viewModel.activeReferenceTab }) viewModel.activeReferenceTab else "source",
                    transitionSpec = {
                        if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                    },
                    label = "ReferenceTabSwap"
                ) { activeTab ->
                    when (activeTab) {
                        "source" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                MishkatCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val col = viewModel.referenceCollectionName.ifBlank { "المصدر الأصلي" }
                                        Text("المصنف: $col", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        hadith.bookNameAr?.let { Text("الكتاب / الباب: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith.displayNumber?.let { Text("رقم الحديث: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith.reference?.let { Text("المرجع: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        hadith.cleanNarrator?.let { Text("الراوي: $it", style = MaterialTheme.typography.bodyMedium) }
                                        hadith.cleanGrade?.let { g ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text("الحكم كما ورد في المصدر:", style = MaterialTheme.typography.bodyMedium)
                                                MishkatGradeBadge(grade = g)
                                            }
                                            Text(
                                                text = "مصدر الحكم: حقل البيانات الأصلي (grd) — اسم المحقّق غير مضمّن في قاعدة البيانات.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (parsedClose != null) {
                                            HorizontalDivider()
                                            Text(
                                                text = "تصنيف حقل الختام: ${parsedClose.kind.labelAr}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(parsedClose.rawClose, style = MaterialTheme.typography.bodyMedium)
                                            if (parsedClose.takhrijRefs.isNotEmpty()) {
                                                Text(
                                                    text = "المراجع المرصودة نصياً: ${parsedClose.takhrijRefs.joinToString("، ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }
                                            if (parsedClose.kind == CloseContentKind.MIXED) {
                                                Text(
                                                    text = "ملاحظة: يحتوي الحقل الأصلي على أكثر من عنصر (تخريج/تتمة/تعليق) دون حذف أو تعديل الأصل.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "isnad" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                hadith.resolvedIsnad?.let { isnad ->
                                    MishkatCard {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text("الإسناد الأصلي:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(isnad, style = MaterialTheme.typography.bodyMedium, lineHeight = 26.sp)
                                        }
                                    }
                                }
                                MishkatCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text("المتن:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val matnBody = if (hadith.hasMissingMatn) {
                                            "المتن غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط)."
                                        } else {
                                            hadith.resolvedMatn ?: hadith.fullText
                                        }
                                        Text(matnBody, style = MaterialTheme.typography.bodyLarge, lineHeight = 28.sp)
                                    }
                                }
                            }
                        }

                        "vocab" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                approvedVocab.forEach { entry ->
                                    MishkatCard {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(entry.wordOriginal, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                            Text(entry.shortMeaning, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = "المصدر: ${entry.sourceName}" + (entry.sourceRef.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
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
