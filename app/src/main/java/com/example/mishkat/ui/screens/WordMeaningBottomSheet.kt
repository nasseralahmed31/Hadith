package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.ai.WordMeaningUiState
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCapsuleButton
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.components.MishkatPrimaryButton
import com.example.mishkat.ui.components.MishkatSecondaryButton
import com.example.mishkat.ui.theme.LocalMishkatColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordMeaningBottomSheet(viewModel: MainViewModel) {
    if (!viewModel.wordMeaningSheetVisible) return

    val uiState = viewModel.wordMeaningUiState.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val context = LocalContext.current

    val titleWord = when (uiState) {
        is WordMeaningUiState.Loading -> uiState.word
        is WordMeaningUiState.Success -> uiState.explanation.vocalizedWord
        is WordMeaningUiState.Error -> uiState.word
        WordMeaningUiState.Idle -> viewModel.selectedWordToken?.surfaceWord ?: ""
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { viewModel.dismissWordMeaningSheet() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("word_meaning_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.word_meaning_sheet_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = titleWord,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("word_meaning_word_title")
                        )
                    }
                }

                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_x,
                    contentDescription = "إغلاق",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.dismissWordMeaningSheet() },
                    modifier = Modifier.testTag("word_meaning_close_btn")
                )
            }

            HorizontalDivider(color = extColors.cardBorder)

            // Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                when (uiState) {
                    WordMeaningUiState.Idle -> Unit

                    is WordMeaningUiState.Loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("word_meaning_loading_indicator")
                            )
                            Text(
                                text = stringResource(R.string.word_meaning_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is WordMeaningUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("word_meaning_error_card")
                            ) {
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    lineHeight = 24.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }

                            MishkatPrimaryButton(
                                text = stringResource(R.string.word_meaning_retry),
                                iconRes = R.drawable.ic_lucide_refresh_cw,
                                pillShape = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.retryWordMeaning(forceRefresh = true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("word_meaning_retry_btn")
                            )
                        }
                    }

                    is WordMeaningUiState.Success -> {
                        val exp = uiState.explanation
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Root, morphology & source badges
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = extColors.gradeSahihBg,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.word_meaning_root_prefix)} ${exp.root}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extColors.gradeSahihText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    color = extColors.queryHighlightBg,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = exp.partOfSpeech,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extColors.queryHighlightText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    color = extColors.surfaceContainerHigh,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = if (uiState.fromCache) {
                                            stringResource(R.string.word_meaning_source_cached)
                                        } else {
                                            stringResource(R.string.word_meaning_source_ai)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            // Contextual Meaning in Hadith
                            Surface(
                                color = extColors.matnSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.word_meaning_context_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = exp.contextualMeaning,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = extColors.onMatnSurface,
                                        lineHeight = 27.sp
                                    )
                                }
                            }

                            // Lexical Dictionary Meaning
                            MishkatCard(reduceMotion = prefs.reduceMotion) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.word_meaning_lexical_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = exp.lexicalMeaning,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 25.sp
                                    )
                                }
                            }

                            // Scholarly / Linguistic Note
                            if (exp.scholarlyNote.isNotBlank()) {
                                MishkatCard(reduceMotion = prefs.reduceMotion) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.word_meaning_note_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = exp.scholarlyNote,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 24.sp
                                        )
                                    }
                                }
                            }

                            // Related Vocabulary
                            if (exp.relatedTerms.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.word_meaning_related_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        exp.relatedTerms.forEach { term ->
                                            MishkatCapsuleButton(
                                                label = term,
                                                selected = false,
                                                reduceMotion = prefs.reduceMotion,
                                                onClick = {}
                                            )
                                        }
                                    }
                                }
                            }

                            // Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MishkatSecondaryButton(
                                    text = stringResource(R.string.word_meaning_copy),
                                    iconRes = R.drawable.ic_lucide_copy,
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val copyBody = buildString {
                                            appendLine("الكلمة: ${exp.vocalizedWord} (${exp.partOfSpeech} · الجذر: ${exp.root})")
                                            appendLine("في سياق الحديث: ${exp.contextualMeaning}")
                                            appendLine("المعنى اللغوي: ${exp.lexicalMeaning}")
                                            if (exp.scholarlyNote.isNotBlank()) {
                                                appendLine("فائدة: ${exp.scholarlyNote}")
                                            }
                                        }.trim()
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("WordMeaning", copyBody))
                                        viewModel.showMessage(context.getString(R.string.word_meaning_copied_msg))
                                    }
                                )
                                if (uiState.fromCache) {
                                    MishkatSecondaryButton(
                                        text = stringResource(R.string.word_meaning_regenerate),
                                        iconRes = R.drawable.ic_lucide_refresh_cw,
                                        reduceMotion = prefs.reduceMotion,
                                        modifier = Modifier.weight(1f),
                                        onClick = { viewModel.retryWordMeaning(forceRefresh = true) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
