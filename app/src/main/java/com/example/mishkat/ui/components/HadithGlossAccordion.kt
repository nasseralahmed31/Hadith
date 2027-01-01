package com.example.mishkat.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.glosses.GlossWord
import com.example.mishkat.data.glosses.GlossesLoadState
import com.example.mishkat.data.glosses.HadithGlossesRepository
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * زر "الشرح" مع قائمة منسدلة (Accordion) مستقلة لكل حديث:
 * - فتح حديث لا يغلق حديثاً آخر.
 * - تقرأ مباشرة من فهرس الذاكرة / SQLite المحلي دون طلبات شبكة متكررة.
 */
@Composable
fun HadithGlossAccordion(
    hadithUid: String,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val context = LocalContext.current
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { HadithGlossesRepository.getInstance(context) }

    val loadState by repository.stateFlow.collectAsState()

    // حالة الطي/الفتح مستقلة لكل حديث وتُحفظ أثناء التمرير وتدوير الشاشة
    var expanded by rememberSaveable(hadithUid) { mutableStateOf(false) }
    var words by remember(hadithUid) { mutableStateOf<List<GlossWord>?>(repository.getCachedGlossesOrNull(hadithUid)) }
    var isFetchingItem by remember(hadithUid) { mutableStateOf(false) }

    // تحديث النتائج تلقائياً فور اكتمال تحميل الفهرس العام إن كان الحديث مفتوحاً
    LaunchedEffect(expanded, hadithUid, loadState) {
        if (expanded && loadState is GlossesLoadState.Ready) {
            words = repository.getGlossesForHadith(hadithUid)
            isFetchingItem = false
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MishkatMotion.standardTween(if (reducedMotion) 0 else MishkatMotion.STANDARD_MS),
        label = "GlossChevronRotation"
    )

    Column(
        modifier = modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val buttonBg = if (expanded) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            extColors.surfaceContainerLow
        }
        val buttonFg = if (expanded) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        }
        val buttonBorder = if (expanded) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        } else {
            extColors.cardBorder
        }

        Surface(
            onClick = {
                val next = !expanded
                expanded = next
                if (next && words == null) {
                    val cached = repository.getCachedGlossesOrNull(hadithUid)
                    if (cached != null) {
                        words = cached
                    } else {
                        isFetchingItem = true
                        scope.launch {
                            words = repository.getGlossesForHadith(hadithUid)
                            isFetchingItem = false
                        }
                    }
                }
            },
            shape = CircleShape,
            color = buttonBg,
            contentColor = buttonFg,
            border = BorderStroke(1.dp, buttonBorder),
            modifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 48.dp)
                .testTag("gloss_toggle_btn_$hadithUid")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = buttonFg,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "الشرح",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = buttonFg
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "طي الشرح" else "عرض الشرح",
                    tint = buttonFg,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronRotation)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (reducedMotion) EnterTransition.None
            else expandVertically(animationSpec = MishkatMotion.contentSpring) +
                fadeIn(animationSpec = MishkatMotion.standardTween(MishkatMotion.STANDARD_MS)),
            exit = if (reducedMotion) ExitTransition.None
            else shrinkVertically(animationSpec = MishkatMotion.contentSpring) +
                fadeOut(animationSpec = MishkatMotion.standardTween(MishkatMotion.FAST_MS))
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extColors.surfaceContainerLow,
                border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gloss_accordion_panel_$hadithUid")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        loadState is GlossesLoadState.Downloading -> {
                            val dl = loadState as GlossesLoadState.Downloading
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "جارٍ تحميل الشرح لأول مرة…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val progress = dl.progress
                                if (progress != null) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        loadState is GlossesLoadState.Indexing -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "جارٍ تجهيز الشرح للعمل بلا إنترنت…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }

                        loadState is GlossesLoadState.Error && words.isNullOrEmpty() -> {
                            val err = loadState as GlossesLoadState.Error
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = err.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                OutlinedButton(
                                    onClick = {
                                        isFetchingItem = true
                                        scope.launch {
                                            val ok = repository.ensureLoaded(forceRetry = true)
                                            if (ok) {
                                                words = repository.getGlossesForHadith(hadithUid)
                                            }
                                            isFetchingItem = false
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("gloss_retry_btn_$hadithUid")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إعادة المحاولة")
                                }
                            }
                        }

                        isFetchingItem && words == null -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "جارٍ جلب الشرح…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        words.isNullOrEmpty() -> {
                            Text(
                                text = "لا يوجد شرح لهذا الحديث",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .testTag("gloss_empty_text_$hadithUid")
                            )
                        }

                        else -> {
                            val list = words.orEmpty()
                            val slidePx = with(LocalDensity.current) { 8.dp.toPx() }
                            list.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        thickness = 0.6.dp,
                                        color = extColors.cardBorder.copy(alpha = 0.7f)
                                    )
                                }
                                val shouldStagger = !reducedMotion && index < MishkatMotion.MAX_STAGGER_ITEMS
                                val wordAlpha = remember(hadithUid, index, expanded) {
                                    Animatable(if (shouldStagger && expanded) 0f else 1f)
                                }
                                val wordOffset = remember(hadithUid, index, expanded) {
                                    Animatable(if (shouldStagger && expanded) slidePx else 0f)
                                }
                                LaunchedEffect(hadithUid, index, expanded, shouldStagger) {
                                    if (expanded && shouldStagger) {
                                        val delayMs = (index * MishkatMotion.STAGGER_STEP_MS).coerceAtMost(240)
                                        if (delayMs > 0) delay(delayMs.toLong())
                                        wordAlpha.animateTo(1f, animationSpec = MishkatMotion.standardTween(MishkatMotion.STANDARD_MS))
                                    }
                                }
                                LaunchedEffect(hadithUid, index, expanded, shouldStagger) {
                                    if (expanded && shouldStagger) {
                                        val delayMs = (index * MishkatMotion.STAGGER_STEP_MS).coerceAtMost(240)
                                        if (delayMs > 0) delay(delayMs.toLong())
                                        wordOffset.animateTo(0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 440f))
                                    }
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.graphicsLayer {
                                        alpha = wordAlpha.value
                                        translationY = wordOffset.value
                                    }
                                ) {
                                    Text(
                                        text = item.word,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = item.gloss,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = readingFont,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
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

/**
 * شريط الحالة العلوي لميزة الشرح:
 * - يبدأ تحميل ملف الشروح تلقائياً عند أول تشغيل (أو يقرأ محلياً دون اتصال).
 * - يعرض شريط تقدم أثناء التنزيل والفهرسة، ثم "الشرح جاهز للعمل بلا إنترنت".
 * - يعرض حالة الانقطاع دون إظهار أي خطأ إذا كانت البيانات مخزنة محلياً.
 */
@Composable
fun GlossesOfflineStatusBanner(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extColors = LocalMishkatColors.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { HadithGlossesRepository.getInstance(context) }

    val loadState by repository.stateFlow.collectAsState()
    val isOnline by repository.isOnlineFlow.collectAsState()
    val showReadyBanner by repository.offlineReadyBanner.collectAsState()

    // تحميل تلقائي مرة واحدة عند أول تشغيل للتطبيق بعد استقرار الإطار الأول (يقرأ محلياً إن سبق التخزين)
    LaunchedEffect(repository) {
        delay(180L)
        repository.ensureLoaded()
    }

    // إخفاء رسالة الجاهزية تلقائياً بعد 4 ثوانٍ
    LaunchedEffect(showReadyBanner) {
        if (showReadyBanner) {
            delay(4000L)
            repository.dismissOfflineReadyBanner()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        when (val state = loadState) {
            is GlossesLoadState.Downloading -> {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("glosses_download_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val readMb = String.format(Locale.US, "%.1f", state.bytesRead / 1_048_576.0)
                        val progressLabel = if (state.totalBytes > 0L) {
                            val totalMb = String.format(Locale.US, "%.1f", state.totalBytes / 1_048_576.0)
                            val pct = ((state.progress ?: 0f) * 100).toInt()
                            "جارٍ تحميل الشرح للعمل بلا إنترنت… $pct% ($readMb / $totalMb MB)"
                        } else {
                            "جارٍ تحميل الشرح للعمل بلا إنترنت… ($readMb MB)"
                        }
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val p = state.progress
                        if (p != null) {
                            LinearProgressIndicator(
                                progress = { p },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            is GlossesLoadState.Indexing -> {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("glosses_indexing_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val text = if (state.linesProcessed > 0) {
                            "جارٍ فهرسة الشرح للعمل بلا إنترنت… (${state.linesProcessed} سطراً)"
                        } else {
                            "جارٍ فهرسة الشرح للعمل بلا إنترنت…"
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            is GlossesLoadState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("glosses_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { scope.launch { repository.ensureLoaded(forceRetry = true) } },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("glosses_banner_retry_btn")
                        ) {
                            Text("إعادة المحاولة")
                        }
                    }
                }
            }

            is GlossesLoadState.Ready -> {
                if (showReadyBanner) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glosses_ready_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "الشرح جاهز للعمل بلا إنترنت",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(
                                onClick = { repository.dismissOfflineReadyBanner() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "إغلاق التنبيه",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                } else if (!isOnline) {
                    // عند انقطاع الإنترنت والبيانات جاهزة محلياً: إشعار هادئ بدون أي رسالة خطأ
                    Surface(
                        color = extColors.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, extColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glosses_offline_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "بلا إنترنت — يعمل الشرح من التخزين المحلي",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            GlossesLoadState.Idle -> Unit
        }
    }
}
