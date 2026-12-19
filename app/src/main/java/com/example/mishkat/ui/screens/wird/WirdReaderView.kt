package com.example.mishkat.ui.screens.wird

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.HadithCopyHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WirdReaderView(viewModel: MainViewModel) {
    val context = LocalContext.current
    val prefs = viewModel.prefsFlow.collectAsState().value
    val config = viewModel.wirdConfigFlow.collectAsState().value
    val session = viewModel.wirdSessionFlow.collectAsState().value
    val savedItems = viewModel.savedHadithsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val todayKey = viewModel.wirdStorage.todayDateKey()

    val hadiths = viewModel.wirdHadiths
    val target = config.dailyTarget.coerceAtLeast(1)
    val completedCount = session.completedCountFor(todayKey)
    val safeIndex = if (hadiths.isEmpty()) 0 else session.currentIndex.coerceIn(0, hadiths.lastIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wird_reader_screen")
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_arrow_right,
                    contentDescription = "العودة للورد",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.wirdSubScreen = "overview" }
                )
                Column {
                    Text(
                        text = "قراءة وِرد اليوم",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "أُنجز $completedCount من $target · الموضع ${if (hadiths.isEmpty()) 0 else safeIndex + 1} / ${hadiths.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape
            ) {
                Text(
                    text = "$completedCount/$target",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { session.progressFractionFor(todayKey, target) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = extColors.surfaceContainer
        )

        // Reader Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            when {
                viewModel.isLoadingWird && hadiths.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MishkatSkeletonCard()
                        MishkatSkeletonCard()
                    }
                }
                hadiths.isEmpty() -> {
                    val exhausted = viewModel.wirdTotalUniqueInSource > 0 && viewModel.wirdRemainingUnreadInSource == 0
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MishkatEmptyState(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            title = if (exhausted) "أتممت جميع أحاديث هذا المصدر دون تكرار" else "لا توجد أحاديث متاحة لهذا المصدر",
                            subtitle = viewModel.wirdShortageNotice ?: "جرّب تغيير مصدر الورد من الإعدادات أو اختيار جميع المصنفات.",
                            actionLabel = "تغيير المصدر",
                            onAction = { viewModel.wirdSubScreen = "settings" }
                        )
                    }
                }
                else -> {
                    val (hadith, colName) = hadiths[safeIndex]
                    val isReadToday = session.isCompletedToday(hadith.uniqueId, todayKey)
                    val isSaved = savedItems.any { it.id == hadith.uniqueId }

                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            if (prefs.reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn() togetherWith fadeOut()
                            }
                        },
                        label = "WirdHadithSwap"
                    ) { currentIdx ->
                        val (curHadith, curColName) = hadiths[currentIdx.coerceIn(0, hadiths.lastIndex)]
                        val curText = if (prefs.showTashkeel) curHadith.fullText
                        else ArabicNormalizer.stripTashkeelForDisplay(curHadith.fullText)
                        val curIsnad = curHadith.resolvedIsnad?.let {
                            if (prefs.showTashkeel) it else ArabicNormalizer.stripTashkeelForDisplay(it)
                        }
                        val curMatn = curHadith.resolvedMatn?.let {
                            if (prefs.showTashkeel) it else ArabicNormalizer.stripTashkeelForDisplay(it)
                        }
                        val matnStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = readingFont,
                            fontSize = prefs.readingFontSize.sp,
                            lineHeight = (prefs.readingFontSize * prefs.readingLineSpacing).sp
                        )
                        val isnadStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = readingFont,
                            fontSize = (prefs.readingFontSize - 2f).coerceAtLeast(13f).sp,
                            lineHeight = ((prefs.readingFontSize - 2f).coerceAtLeast(13f) * 1.65f).sp
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val shortageNotice = viewModel.wirdShortageNotice
                            if (shortageNotice != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, extColors.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("wird_reader_shortage_notice")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = shortageNotice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        if (completedCount >= hadiths.size) {
                                            MishkatTextIconButton(
                                                text = "تغيير مصدر الورد",
                                                iconRes = R.drawable.ic_lucide_sliders,
                                                onClick = { viewModel.wirdSubScreen = "settings" }
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                color = extColors.surfaceContainerLow,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isReadToday) extColors.gradeSahihText.copy(alpha = 0.45f) else extColors.cardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // Meta Header
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = curColName + (curHadith.displayNumber?.let { " · #$it" } ?: ""),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        MishkatHadithTypeBadge(type = curHadith.hadithType)
                                        curHadith.cleanGrade?.let { MishkatGradeBadge(it) }
                                        if (isReadToday) {
                                            Surface(
                                                color = extColors.gradeSahihBg,
                                                shape = CircleShape
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = extColors.gradeSahihText,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "مكتمل",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = extColors.gradeSahihText,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!curHadith.bookNameAr.isNullOrBlank()) {
                                        Text(
                                            text = curHadith.bookNameAr,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    HorizontalDivider(color = extColors.cardBorder)

                                    // Hadith Body (Respecting user's Isnad & Font preferences)
                                    if (curHadith.hasSeparateIsnadAndMatn && curMatn != null && curIsnad != null) {
                                        if (prefs.showIsnad) {
                                            Text(
                                                text = curIsnad,
                                                style = isnadStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.testTag("wird_reader_isnad")
                                            )
                                        }
                                        Text(
                                            text = curMatn,
                                            style = matnStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("wird_reader_text")
                                        )
                                    } else {
                                        Text(
                                            text = curText,
                                            style = matnStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("wird_reader_text")
                                        )
                                    }

                                    curHadith.cleanNarrator?.let { nar ->
                                        Text(
                                            text = "الراوي: $nar",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extColors.warmGoldAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    HorizontalDivider(color = extColors.cardBorder)

                                    // Quiet Action Strip
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MishkatIconBoxButton(
                                            iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                                            contentDescription = "حفظ في المفضلة",
                                            circular = true,
                                            selected = isSaved,
                                            activeTint = extColors.warmGoldAccent,
                                            reduceMotion = prefs.reduceMotion,
                                            onClick = { viewModel.toggleSaveHadith(curHadith, curColName) }
                                        )
                                        InteractiveHadithCopyControl(
                                            contentDescription = "نسخ الحديث",
                                            reduceMotion = prefs.reduceMotion,
                                            modifier = Modifier.testTag("wird_copy_hadith_btn"),
                                            onCopy = { withTashkeel ->
                                                val attribution = buildString {
                                                    append("\n[")
                                                    append(curColName)
                                                    curHadith.displayNumber?.let { append(" - $it") }
                                                    append("]")
                                                }
                                                HadithCopyHelper.copyHadithToClipboard(
                                                    context = context,
                                                    hadithBody = curHadith.fullText,
                                                    withTashkeel = withTashkeel,
                                                    attributionSuffix = attribution,
                                                    clipLabel = "hadith"
                                                )
                                                viewModel.showMessage(HadithCopyHelper.copyMessage(withTashkeel, shortVariant = true))
                                            }
                                        ) { isPressed, isMenuActive ->
                                            val scale by animateFloatAsState(
                                                targetValue = if (isPressed && !prefs.reduceMotion) 0.87f else 1f,
                                                animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                                                label = "WirdCopyScale"
                                            )
                                            val bgColor by animateColorAsState(
                                                targetValue = when {
                                                    isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                    isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                                    else -> extColors.surfaceContainerLow
                                                },
                                                animationSpec = tween(durationMillis = 140),
                                                label = "WirdCopyBg"
                                            )
                                            val borderCol by animateColorAsState(
                                                targetValue = when {
                                                    isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                                    isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                    else -> extColors.cardBorder.copy(alpha = 0.8f)
                                                },
                                                animationSpec = tween(durationMillis = 140),
                                                label = "WirdCopyBorder"
                                            )
                                            val tint by animateColorAsState(
                                                targetValue = when {
                                                    isMenuActive || isPressed -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                animationSpec = tween(durationMillis = 120),
                                                label = "WirdCopyTint"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(48.dp)
                                                    .graphicsLayer {
                                                        scaleX = scale
                                                        scaleY = scale
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    color = bgColor,
                                                    shape = CircleShape,
                                                    border = BorderStroke(1.dp, borderCol),
                                                    shadowElevation = if (isPressed || isMenuActive) 0.dp else 1.dp,
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            painter = painterResource(id = R.drawable.ic_lucide_copy),
                                                            contentDescription = "نسخ الحديث",
                                                            tint = tint,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        MishkatIconBoxButton(
                                            iconRes = R.drawable.ic_lucide_share_2,
                                            contentDescription = "مشاركة الحديث",
                                            circular = true,
                                            reduceMotion = prefs.reduceMotion,
                                            onClick = {
                                                val shareText = buildString {
                                                    append(curHadith.fullText)
                                                    append("\n\n— ")
                                                    append(curColName)
                                                    curHadith.displayNumber?.let { append(" · حديث $it") }
                                                    append("\n(تطبيق مِشكاة)")
                                                }
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
                                            }
                                        )
                                        MishkatIconBoxButton(
                                            iconRes = R.drawable.ic_lucide_image,
                                            contentDescription = "حفظ كصورة",
                                            circular = true,
                                            reduceMotion = prefs.reduceMotion,
                                            modifier = Modifier.testTag("wird_save_image_btn"),
                                            onClick = { viewModel.openCardDialog(curHadith, curColName) }
                                        )
                                    }
                                }
                            }

                            if (!isReadToday) {
                                Text(
                                    text = "لا يُحتسب الحديث ضمن إنجازك إلا بعد الضغط على «تمت قراءته» بالأسفل.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sticky Controls Bar
        if (hadiths.isNotEmpty()) {
            val (curHadith, _) = hadiths[safeIndex]
            val isReadToday = session.isCompletedToday(curHadith.uniqueId, todayKey)

            HorizontalDivider(color = extColors.cardBorder)
            Surface(color = extColors.surfaceBright) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatSecondaryButton(
                        text = "السابق",
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        enabled = safeIndex > 0,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("wird_prev_btn"),
                        onClick = { viewModel.wirdPrevHadith() }
                    )

                    MishkatPrimaryButton(
                        text = if (isReadToday) "تمت قراءته" else "تمت قراءته",
                        enabled = true,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        containerColor = if (isReadToday) extColors.gradeSahihText else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wird_mark_read_btn"),
                        onClick = {
                            if (isReadToday) {
                                if (safeIndex < hadiths.lastIndex) {
                                    viewModel.wirdNextHadith()
                                } else {
                                    viewModel.showMessage("هذا الحديث محسوب مسبقاً ضمن ورد اليوم")
                                }
                            } else {
                                viewModel.markCurrentWirdHadithRead()
                            }
                        }
                    )

                    MishkatSecondaryButton(
                        text = "التالي",
                        trailingIconRes = R.drawable.ic_lucide_chevron_left,
                        enabled = safeIndex < hadiths.lastIndex,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("wird_next_btn"),
                        onClick = { viewModel.wirdNextHadith() }
                    )
                }
            }
        }
    }
}
