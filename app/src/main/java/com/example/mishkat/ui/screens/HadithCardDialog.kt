package com.example.mishkat.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.components.MishkatPrimaryButton
import com.example.mishkat.ui.components.MishkatSecondaryButton
import com.example.mishkat.ui.components.MishkatTextIconButton
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.CardTemplate
import com.example.mishkat.util.HadithImageConfig
import com.example.mishkat.util.HadithImageExporter
import com.example.mishkat.util.ImageOrnamentStyle
import com.example.mishkat.util.ImageSaveResult
import com.example.mishkat.util.ImageTextAlign
import com.example.mishkat.util.ImageTextColorPreset
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HadithCardDialog(
    hadith: Hadith,
    collectionName: String,
    readingFontKey: String = "cairo",
    initialShowTashkeel: Boolean = true,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val readingFont = LocalReadingFontFamily.current
    val scope = rememberCoroutineScope()

    var selectedTemplate by remember { mutableStateOf(CardTemplate.ROYAL) }
    var ornamentStyle by remember { mutableStateOf(ImageOrnamentStyle.CLASSIC) }
    var textAlign by remember { mutableStateOf(ImageTextAlign.CENTER) }
    var textColorPreset by remember { mutableStateOf(ImageTextColorPreset.AUTO) }
    var fontSize by remember { mutableStateOf(19f) }

    val hasNarrator = !hadith.cleanNarrator.isNullOrBlank()
    val hasGrade = !hadith.cleanGrade.isNullOrBlank()
    val hasIsnad = hadith.hasSeparateIsnadAndMatn && !hadith.resolvedIsnad.isNullOrBlank()

    var showNarrator by remember(hadith.uniqueId) { mutableStateOf(hasNarrator) }
    var showSource by remember(hadith.uniqueId) { mutableStateOf(true) }
    var showGrade by remember(hadith.uniqueId) { mutableStateOf(hasGrade) }
    var showIsnad by remember(hadith.uniqueId) { mutableStateOf(false) }
    var showTashkeel by remember(hadith.uniqueId, initialShowTashkeel) { mutableStateOf(initialShowTashkeel) }

    var isProcessingImage by remember { mutableStateOf(false) }
    var isSavingImage by remember { mutableStateOf(false) }
    var isSharingImage by remember { mutableStateOf(false) }
    val exportInFlight = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val reducedMotion = LocalReducedMotion.current
    var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // isError to message
    LaunchedEffect(statusBanner) {
        val current = statusBanner ?: return@LaunchedEffect
        val timeoutMs = if (current.first) 6000L else 3500L
        kotlinx.coroutines.delay(timeoutMs)
        if (statusBanner == current) {
            statusBanner = null
        }
    }
    var pendingSafBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val safCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { targetUri ->
        val bmp = pendingSafBitmap
        pendingSafBitmap = null
        if (targetUri == null || bmp == null) {
            exportInFlight.set(false)
            isProcessingImage = false
            isSavingImage = false
            bmp?.recycle()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val res = HadithImageExporter.writeBitmapToUri(context, bmp, targetUri)
            bmp.recycle()
            exportInFlight.set(false)
            isProcessingImage = false
            isSavingImage = false
            if (res.isSuccess) {
                val msg = "تم حفظ صورة الحديث بصيغة PNG بنجاح"
                statusBanner = false to msg
                onShowMessage(msg)
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "تعذّر حفظ الصورة"
                statusBanner = true to err
                onShowMessage(err)
            }
        }
    }

    val currentConfig = remember(
        selectedTemplate,
        ornamentStyle,
        textAlign,
        textColorPreset,
        fontSize,
        readingFontKey,
        showNarrator,
        showSource,
        showGrade,
        showIsnad,
        showTashkeel
    ) {
        HadithImageConfig(
            template = selectedTemplate,
            ornamentStyle = ornamentStyle,
            textAlign = textAlign,
            textColorPreset = textColorPreset,
            fontSizeSp = fontSize,
            fontKey = readingFontKey,
            showNarrator = showNarrator,
            showSource = showSource,
            showGrade = showGrade,
            showIsnad = showIsnad,
            showTashkeel = showTashkeel
        )
    }

    val resolvedTextColor = currentConfig.resolvedTextColor
    val composeAlignment = if (textAlign == ImageTextAlign.CENTER) TextAlign.Center else TextAlign.Start

    val annotatedBody = remember(hadith.uniqueId, selectedTemplate, showTashkeel) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = hadith.resolvedMatn ?: hadith.fullText,
            isnadAr = if (hadith.hasSeparateIsnadAndMatn) null else hadith.resolvedIsnad,
            matnAr = hadith.resolvedMatn,
            matnHighlightBg = Color.Transparent,
            highlightMatn = false,
            showTashkeel = showTashkeel
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .testTag("hadith_image_preview_dialog")
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "حفظ الحديث كصورة",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "معاينة وتخصيص البطاقة بدقة عالية مع ضبط الارتفاع تلقائياً",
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

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable Preview + Customization Controls
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Card Preview matching the exported PNG design
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(selectedTemplate.bgTop, selectedTemplate.bgBottom)
                            )
                        )
                        .border(1.4.dp, selectedTemplate.borderCol, RoundedCornerShape(22.dp))
                        .padding(10.dp)
                        .testTag("hadith_image_preview_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (ornamentStyle == ImageOrnamentStyle.GEOMETRIC) 1.1.dp else 0.8.dp,
                                color = selectedTemplate.accentCol.copy(
                                    alpha = if (ornamentStyle == ImageOrnamentStyle.MINIMAL) 0.25f else 0.45f
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                    ) {
                        if (ornamentStyle == ImageOrnamentStyle.GEOMETRIC) {
                            PreviewCornerOrnaments(
                                color = selectedTemplate.accentCol,
                                modifier = Modifier.matchParentSize()
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp)
                        ) {
                            when (ornamentStyle) {
                                ImageOrnamentStyle.CLASSIC -> PreviewClassicOrnament(selectedTemplate.accentCol)
                                ImageOrnamentStyle.GEOMETRIC -> PreviewGeometricStarOrnament(selectedTemplate.accentCol)
                                ImageOrnamentStyle.MINIMAL -> OrnamentDividerLine(
                                    selectedTemplate.accentCol.copy(alpha = 0.55f),
                                    Modifier.width(56.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = hadith.hadithType.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = selectedTemplate.accentCol,
                                fontWeight = FontWeight.Bold
                            )

                            if (showIsnad && hasIsnad) {
                                Spacer(modifier = Modifier.height(10.dp))
                                val rawIsnad = hadith.resolvedIsnad.orEmpty()
                                val dispIsnad = if (showTashkeel) rawIsnad else ArabicNormalizer.stripTashkeelForDisplay(rawIsnad)
                                Text(
                                    text = dispIsnad,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = readingFont,
                                        fontSize = (fontSize - 3f).coerceAtLeast(13f).sp,
                                        lineHeight = ((fontSize - 3f).coerceAtLeast(13f) * 1.6f).sp
                                    ),
                                    color = resolvedTextColor.copy(alpha = 0.78f),
                                    textAlign = composeAlignment,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (ornamentStyle != ImageOrnamentStyle.MINIMAL) {
                                Text(
                                    text = "«",
                                    fontFamily = readingFont,
                                    fontSize = 24.sp,
                                    color = selectedTemplate.accentCol.copy(alpha = 0.55f),
                                    lineHeight = 18.sp,
                                    textAlign = composeAlignment,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = annotatedBody,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = readingFont,
                                    fontSize = fontSize.sp,
                                    lineHeight = (fontSize * 1.72f).sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = resolvedTextColor,
                                textAlign = composeAlignment,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hadith_image_preview_body")
                            )
                            if (ornamentStyle != ImageOrnamentStyle.MINIMAL) {
                                Text(
                                    text = "»",
                                    fontFamily = readingFont,
                                    fontSize = 24.sp,
                                    color = selectedTemplate.accentCol.copy(alpha = 0.55f),
                                    lineHeight = 18.sp,
                                    textAlign = if (textAlign == ImageTextAlign.CENTER) TextAlign.Center else TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            OrnamentDividerLine(selectedTemplate.accentCol.copy(alpha = 0.5f), Modifier.width(88.dp))
                            Spacer(modifier = Modifier.height(12.dp))

                            if (showNarrator && hasNarrator) {
                                Text(
                                    text = "عن ${hadith.cleanNarrator}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = readingFont),
                                    color = selectedTemplate.accentCol,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            if (showSource) {
                                val srcText = buildString {
                                    append(collectionName)
                                    hadith.displayNumber?.let { append(" • حديث $it") }
                                }
                                Text(
                                    text = srcText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = resolvedTextColor.copy(alpha = 0.86f),
                                    textAlign = TextAlign.Center
                                )
                                hadith.bookNameAr?.takeIf { it.isNotBlank() }?.let { bk ->
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = bk,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = resolvedTextColor.copy(alpha = 0.70f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            if (showGrade && hasGrade) {
                                hadith.cleanGrade?.let { g ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        color = selectedTemplate.accentCol.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                        border = BorderStroke(0.7.dp, selectedTemplate.accentCol.copy(alpha = 0.45f))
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

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "مِشكاة · مكتبة الحديث النبوي",
                                style = MaterialTheme.typography.labelSmall,
                                color = resolvedTextColor.copy(alpha = 0.54f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // 1. Light & Dark Background Templates
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الخلفية والقالب",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (selectedTemplate.isDark) "داكنة" else "فاتحة",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CardTemplate.entries.forEach { t ->
                            val selected = selectedTemplate == t
                            Surface(
                                onClick = { selectedTemplate = t },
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

                // 2. Ornament Style & Alignment
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "الزخرفة والمحاذاة",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ImageOrnamentStyle.entries.forEach { style ->
                            val selected = ornamentStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { ornamentStyle = style },
                                label = { Text(style.title) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("image_ornament_${style.name.lowercase()}")
                            )
                        }
                        ImageTextAlign.entries.forEach { alignOpt ->
                            val selected = textAlign == alignOpt
                            FilterChip(
                                selected = selected,
                                onClick = { textAlign = alignOpt },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (alignOpt == ImageTextAlign.CENTER) {
                                            Icons.Rounded.FormatAlignCenter
                                        } else {
                                            Icons.AutoMirrored.Rounded.FormatAlignRight
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(alignOpt.title) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("image_align_${alignOpt.name.lowercase()}")
                            )
                        }
                    }
                }

                // 3. Text Color Picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "لون النص",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ImageTextColorPreset.entries.forEach { preset ->
                            val selected = textColorPreset == preset
                            val swatchColor = preset.color ?: selectedTemplate.textCol
                            Surface(
                                onClick = { textColorPreset = preset },
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 0.8.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("image_text_color_${preset.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(0.8.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                    Text(
                                        text = preset.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Font Size Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("حجم خط الحديث", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${fontSize.toInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = fontSize,
                        onValueChange = { fontSize = it },
                        valueRange = 15f..28f,
                        modifier = Modifier.testTag("image_font_size_slider")
                    )
                }

                // 5. Optional Content Elements (using real data only)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasNarrator) {
                        FilterChip(
                            selected = showNarrator,
                            onClick = { showNarrator = !showNarrator },
                            label = { Text("الراوي") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    FilterChip(
                        selected = showSource,
                        onClick = { showSource = !showSource },
                        label = { Text("المصدر والكتاب") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    if (hasGrade) {
                        FilterChip(
                            selected = showGrade,
                            onClick = { showGrade = !showGrade },
                            label = { Text("الدرجة") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (hasIsnad) {
                        FilterChip(
                            selected = showIsnad,
                            onClick = { showIsnad = !showIsnad },
                            label = { Text("الإسناد") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    FilterChip(
                        selected = showTashkeel,
                        onClick = { showTashkeel = !showTashkeel },
                        label = { Text("التشكيل") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            // Inline Save / Share Status Banner
            AnimatedVisibility(
                visible = statusBanner != null,
                enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(160)),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(140)) + fadeOut(tween(120))
            ) {
                statusBanner?.let { (isError, msg) ->
                    Surface(
                        color = if (isError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("image_export_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { statusBanner = null },
                                modifier = Modifier.testTag("image_export_status_dismiss_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "إغلاق التنبيه",
                                    tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            // Primary Export Actions: Save to Gallery + Share Image directly
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MishkatPrimaryButton(
                    text = if (isSavingImage) "جارٍ الحفظ..." else "حفظ في المعرض",
                    iconRes = R.drawable.ic_lucide_download,
                    enabled = !isProcessingImage,
                    pillShape = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_hadith_image_btn"),
                    onClick = {
                        if (!exportInFlight.compareAndSet(false, true)) return@MishkatPrimaryButton
                        isProcessingImage = true
                        isSavingImage = true
                        statusBanner = null
                        scope.launch {
                            var bitmap: Bitmap? = null
                            try {
                                val generated = HadithImageExporter.generateBitmap(
                                    context = context,
                                    hadith = hadith,
                                    collectionName = collectionName,
                                    config = currentConfig
                                )
                                bitmap = generated
                                val fileName = HadithImageExporter.buildFileName(hadith)
                                when (val res = HadithImageExporter.saveBitmapToGallery(context, generated, fileName)) {
                                    is ImageSaveResult.Success -> {
                                        generated.recycle()
                                        bitmap = null
                                        exportInFlight.set(false)
                                        isProcessingImage = false
                                        isSavingImage = false
                                        val msg = "تم حفظ الصورة في المعرض بنجاح"
                                        statusBanner = false to msg
                                        onShowMessage(msg)
                                    }
                                    is ImageSaveResult.RequiresSafSave -> {
                                        pendingSafBitmap = res.bitmap
                                        bitmap = null
                                        safCreateLauncher.launch(res.fileName)
                                    }
                                    is ImageSaveResult.Error -> {
                                        generated.recycle()
                                        bitmap = null
                                        exportInFlight.set(false)
                                        isProcessingImage = false
                                        isSavingImage = false
                                        statusBanner = true to res.message
                                        onShowMessage(res.message)
                                    }
                                }
                            } catch (e: Exception) {
                                bitmap?.recycle()
                                exportInFlight.set(false)
                                isProcessingImage = false
                                isSavingImage = false
                                val err = "تعذّر إنشاء الصورة: ${e.localizedMessage ?: "خطأ غير متوقع"}"
                                statusBanner = true to err
                                onShowMessage(err)
                            }
                        }
                    }
                )

                MishkatSecondaryButton(
                    text = if (isSharingImage) "جارٍ التجهيز..." else "مشاركة الصورة",
                    iconRes = R.drawable.ic_lucide_share_2,
                    selected = true,
                    enabled = !isProcessingImage,
                    pillShape = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_hadith_image_btn"),
                    onClick = {
                        if (!exportInFlight.compareAndSet(false, true)) return@MishkatSecondaryButton
                        isProcessingImage = true
                        isSharingImage = true
                        statusBanner = null
                        scope.launch {
                            var bitmap: Bitmap? = null
                            try {
                                val generated = HadithImageExporter.generateBitmap(
                                    context = context,
                                    hadith = hadith,
                                    collectionName = collectionName,
                                    config = currentConfig
                                )
                                bitmap = generated
                                val fileName = HadithImageExporter.buildFileName(hadith)
                                val uriRes = HadithImageExporter.exportToShareUri(context, generated, fileName)
                                generated.recycle()
                                bitmap = null
                                exportInFlight.set(false)
                                isProcessingImage = false
                                isSharingImage = false

                                val uri = uriRes.getOrNull()
                                if (uri != null) {
                                    val shareIntent = HadithImageExporter.buildShareImageIntent(uri)
                                    context.startActivity(shareIntent)
                                } else {
                                    val err = uriRes.exceptionOrNull()?.localizedMessage ?: "تعذّر مشاركة الصورة"
                                    statusBanner = true to err
                                    onShowMessage(err)
                                }
                            } catch (e: Exception) {
                                bitmap?.recycle()
                                exportInFlight.set(false)
                                isProcessingImage = false
                                isSharingImage = false
                                val err = "تعذّر مشاركة الصورة: ${e.localizedMessage ?: "خطأ غير متوقع"}"
                                statusBanner = true to err
                                onShowMessage(err)
                            }
                        }
                    }
                )
            }

            // Preserve existing text sharing option seamlessly
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                MishkatTextIconButton(
                    text = "مشاركة نص البطاقة",
                    iconRes = R.drawable.ic_lucide_copy,
                    onClick = {
                        val shareIntent = android.content.Intent().apply {
                            action = android.content.Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(
                                android.content.Intent.EXTRA_TEXT,
                                buildString {
                                    append("«${hadith.resolvedMatn ?: hadith.fullText}»")
                                    if (showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
                                        append("\n\nعن ${hadith.cleanNarrator}")
                                    }
                                    if (showSource) {
                                        append("\nالمصدر: $collectionName")
                                        hadith.displayNumber?.let { append(" • حديث $it") }
                                        hadith.bookNameAr?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                                    }
                                    if (showGrade) {
                                        hadith.cleanGrade?.let { append("\nالدرجة: $it") }
                                    }
                                    append("\n\n— مِشكاة")
                                }
                            )
                        }
                        context.startActivity(android.content.Intent.createChooser(shareIntent, "مشاركة بطاقة الحديث"))
                    }
                )
            }
        }
    }
}

@Composable
private fun PreviewClassicOrnament(color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OrnamentDividerLine(color, Modifier.width(34.dp))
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
            drawPath(path, color = color)
        }
        OrnamentDividerLine(color, Modifier.width(34.dp))
    }
}

@Composable
private fun PreviewGeometricStarOrnament(color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OrnamentDividerLine(color, Modifier.width(40.dp))
        Canvas(modifier = Modifier.size(16.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension / 2f
            val innerR = outerR * 0.64f
            val path = Path()
            for (i in 0 until 8) {
                val a1 = Math.toRadians((i * 45.0) - 90.0)
                val a2 = Math.toRadians((i * 45.0) + 22.5 - 90.0)
                val x1 = cx + (outerR * cos(a1)).toFloat()
                val y1 = cy + (outerR * sin(a1)).toFloat()
                val x2 = cx + (innerR * cos(a2)).toFloat()
                val y2 = cy + (innerR * sin(a2)).toFloat()
                if (i == 0) path.moveTo(x1, y1) else path.lineTo(x1, y1)
                path.lineTo(x2, y2)
            }
            path.close()
            drawPath(path, color = color, style = Stroke(width = 1.3.dp.toPx()))
            drawCircle(color = color, radius = 2.dp.toPx())
        }
        OrnamentDividerLine(color, Modifier.width(40.dp))
    }
}

@Composable
private fun PreviewCornerOrnaments(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val arm = 16.dp.toPx()
        val inset = 8.dp.toPx()
        val stroke = 1.2.dp.toPx()
        val col = color.copy(alpha = 0.65f)

        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(col, Offset(x, y), Offset(x + arm * dx, y), strokeWidth = stroke)
            drawLine(col, Offset(x, y), Offset(x, y + arm * dy), strokeWidth = stroke)
            val cx = x + 5.dp.toPx() * dx
            val cy = y + 5.dp.toPx() * dy
            val r = 2.dp.toPx()
            val d = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            drawPath(d, color = col)
        }

        corner(inset, inset, 1f, 1f)
        corner(size.width - inset, inset, -1f, 1f)
        corner(inset, size.height - inset, 1f, -1f)
        corner(size.width - inset, size.height - inset, -1f, -1f)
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
