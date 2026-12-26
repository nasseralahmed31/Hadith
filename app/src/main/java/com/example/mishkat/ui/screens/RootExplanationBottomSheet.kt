package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.roots.RootsDbState
import com.example.mishkat.data.roots.RootsRepository
import com.example.mishkat.data.roots.WordExplanationResult
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import kotlinx.coroutines.delay

@Composable
fun WordExplanationToggleButton(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalMishkatColors.current
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        extColors.surfaceContainerLow
    }
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val borderColor = if (enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        extColors.cardBorder
    }

    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = if (enabled) Icons.Rounded.Close else Icons.Rounded.AutoStories,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (enabled) "إنهاء شرح الكلمات" else "شرح الكلمات",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
fun WordExplanationHintBanner(
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "اضغط على كلمة لعرض شرحها",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

fun applySelectedWordHighlight(
    base: AnnotatedString,
    selectedRange: IntRange?,
    highlightBg: Color,
    highlightText: Color
): AnnotatedString {
    if (selectedRange == null || selectedRange.isEmpty()) return base
    if (selectedRange.first < 0 || selectedRange.last >= base.length) return base
    return buildAnnotatedString {
        append(base)
        addStyle(
            style = SpanStyle(
                background = highlightBg,
                color = highlightText,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            ),
            start = selectedRange.first,
            end = selectedRange.last + 1
        )
    }
}

fun findTappedWordAtOffset(
    text: String,
    layout: TextLayoutResult,
    tapOffset: Offset
): Pair<String, IntRange>? {
    if (text.isEmpty()) return null
    val rawIndex = layout.getOffsetForPosition(tapOffset).coerceIn(0, text.lastIndex)
    val line = layout.getLineForOffset(rawIndex)
    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    val lineTop = layout.getLineTop(line)
    val lineBottom = layout.getLineBottom(line)
    val tolerance = 8f
    if (tapOffset.x < lineLeft - tolerance || tapOffset.x > lineRight + tolerance ||
        tapOffset.y < lineTop - tolerance || tapOffset.y > lineBottom + tolerance
    ) {
        return null
    }

    val anchor = when {
        isWordCharForExplanation(text[rawIndex]) -> rawIndex
        rawIndex > 0 && isWordCharForExplanation(text[rawIndex - 1]) -> rawIndex - 1
        rawIndex + 1 < text.length && isWordCharForExplanation(text[rawIndex + 1]) -> rawIndex + 1
        else -> return null
    }

    var start = anchor
    while (start > 0 && isWordCharForExplanation(text[start - 1])) {
        start--
    }
    var end = anchor
    while (end < text.lastIndex && isWordCharForExplanation(text[end + 1])) {
        end++
    }

    val word = text.substring(start, end + 1).trim()
    if (RootsRepository.normalizeArabicWord(word).isEmpty()) return null
    return word to (start..end)
}

private fun isWordCharForExplanation(c: Char): Boolean {
    return (c in '\u0621'..'\u064A') ||
        (c in '\u064B'..'\u065F') ||
        c == '\u0640' ||
        c == '\u0670' ||
        c == '\u06CC' ||
        c == '\u06D2' ||
        c == '\u06BE' ||
        c == '\u06C1' ||
        c == '\u06C3' ||
        c == '\u06A9' ||
        c == 'ٱ'
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootExplanationBottomSheet(
    word: String,
    hadithUid: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val repository = remember(context) { RootsRepository.getInstance(context) }

    val isDownloading by repository.isDownloadingFlow.collectAsState()
    val schemaDiagnostics by repository.schemaDiagnosticsFlow.collectAsState()

    var retryTrigger by remember(word, hadithUid) { mutableIntStateOf(0) }
    var result by remember(word, hadithUid) { mutableStateOf<WordExplanationResult?>(null) }
    var isLoading by remember(word, hadithUid) { mutableStateOf(true) }

    LaunchedEffect(word, hadithUid, retryTrigger) {
        isLoading = true
        result = repository.lookupExplanationsForWord(word, hadithUid)
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("root_explanation_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "شرح الكلمة: «$word»",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                val matched = result?.matchedTerms.orEmpty()
                if (!isLoading && matched.isNotEmpty()) {
                    Text(
                        text = "المطابقة: ${matched.joinToString("، ")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = extColors.cardBorder)

            when {
                isDownloading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "جارٍ تحميل قاعدة الشرح…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("root_explanation_downloading_text")
                        )
                    }
                }

                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                result?.dbState == RootsDbState.DOWNLOAD_FAILED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "تعذّر تحميل القاعدة، تحقق من الإنترنت",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("root_explanation_download_error")
                        )
                        OutlinedButton(
                            onClick = { retryTrigger++ },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("root_explanation_retry_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إعادة المحاولة")
                        }
                    }
                }

                result?.dbState == RootsDbState.MISSING ||
                    result?.dbState == RootsDbState.SCHEMA_INVALID ||
                    result?.dbState == RootsDbState.ERROR -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "الشرح غير متاح حالياً",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                result?.explanations.isNullOrEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "لا يوجد شرح لهذه الكلمة",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    val explanations = result!!.explanations
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(explanations) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extColors.surfaceContainerLow,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (item.isLinkedToHadith) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                    } else {
                                        extColors.cardBorder
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (item.text.isNotBlank()) {
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontFamily = readingFont
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (item.book.isNotBlank() || item.note.isNotBlank()) {
                                        HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.6f))
                                        if (item.book.isNotBlank()) {
                                            Text(
                                                text = "الكتاب: ${item.book}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        if (item.note.isNotBlank()) {
                                            Text(
                                                text = "المرجع: ${item.note}",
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

            if (schemaDiagnostics.isNotBlank()) {
                SchemaDiagnosticsBox(
                    diagnostics = schemaDiagnostics,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("root_explanation_close_btn")
            ) {
                Text("إغلاق")
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SchemaDiagnosticsBox(
    diagnostics: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extColors = LocalMishkatColors.current
    var copied by remember(diagnostics) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = extColors.surfaceContainerLow,
        border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "تشخيص بنية القاعدة",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("roots_schema_diagnostics", diagnostics)
                        )
                        copied = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("root_schema_copy_btn")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) "تم النسخ" else "نسخ",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SelectionContainer {
                    Text(
                        text = diagnostics,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 110.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("root_schema_diagnostics_text")
                    )
                }
            }
        }
    }
}
