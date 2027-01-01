package com.example.mishkat.ui.screens.wird

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.screens.toLocaleString
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun WirdScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val config = viewModel.wirdConfigFlow.collectAsState().value
    val session = viewModel.wirdSessionFlow.collectAsState().value
    val stats = viewModel.wirdStatsSummary
    val todayKey = viewModel.wirdStorage.todayDateKey()

    AnimatedContent(
        targetState = viewModel.wirdSubScreen,
        transitionSpec = {
            if (prefs.reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(tween(185, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(150, easing = FastOutSlowInEasing))
            }
        },
        label = "WirdSubScreen"
    ) { sub ->
        when (sub) {
            "reader" -> WirdReaderView(viewModel = viewModel)
            "stats" -> WirdStatsView(viewModel = viewModel)
            "settings" -> WirdSettingsView(viewModel = viewModel)
            else -> WirdOverviewContent(
                viewModel = viewModel,
                todayKey = todayKey
            )
        }
    }

    if (viewModel.wirdCompletionDialogVisible) {
        val completed = session.completedCountFor(todayKey)
        AlertDialog(
            onDismissRequest = { viewModel.wirdCompletionDialogVisible = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = "بارك الله في وقتك، أتممت وردك",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "أنجزت اليوم $completed من ${config.dailyTarget} أحاديث من ${config.sourceDisplayLabel}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${stats.currentStreak}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "يوم متتالٍ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stats.totalRead.toLocaleString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "إجمالي المقروء",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wirdCompletionDialogVisible = false
                        viewModel.refreshWirdStats()
                        viewModel.wirdSubScreen = "stats"
                    },
                    modifier = Modifier.testTag("wird_dialog_stats_btn")
                ) {
                    Text("عرض الإحصائيات")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.wirdCompletionDialogVisible = false
                        viewModel.wirdSubScreen = "overview"
                    }
                ) {
                    Text("حسناً")
                }
            }
        )
    }
}

@Composable
private fun WirdOverviewContent(
    viewModel: MainViewModel,
    todayKey: String
) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val config = viewModel.wirdConfigFlow.collectAsState().value
    val session = viewModel.wirdSessionFlow.collectAsState().value
    val stats = viewModel.wirdStatsSummary
    val extColors = LocalMishkatColors.current

    val target = config.dailyTarget.coerceAtLeast(1)
    val completed = session.completedCountFor(todayKey)
    val remaining = session.remainingCountFor(todayKey, target)
    val fraction = session.progressFractionFor(todayKey, target)
    val percent = (fraction * 100f).toInt().coerceIn(0, 100)
    val goalDone = completed >= target

    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = if (prefs.reduceMotion) 0 else 360, easing = FastOutSlowInEasing),
        label = "WirdRingProgress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wird_screen")
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    contentDescription = "رجوع",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    onClick = {
                        viewModel.currentTab = viewModel.previousTab.takeIf { it != "wird" } ?: "home"
                    }
                )
                Column {
                    Text(
                        text = "وِردي الحديثي",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = config.sourceDisplayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_sliders,
                    contentDescription = "إعداد الورد",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    modifier = Modifier.testTag("wird_open_settings_btn"),
                    onClick = { viewModel.wirdSubScreen = "settings" }
                )
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("wird_overview_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Primary Progress Ring Card
            item(key = "wird_progress_card", contentType = "progress_card") {
                MishkatCard(
                    reduceMotion = prefs.reduceMotion,
                    containerColor = extColors.surfaceContainerLow,
                    cornerRadius = 24.dp,
                    modifier = Modifier.testTag("wird_progress_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top streak & source pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (goalDone) extColors.gradeSahihBg else MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (goalDone) "أتممت هدف اليوم" else "ورد اليوم",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (goalDone) extColors.gradeSahihText else MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                color = extColors.surfaceContainer,
                                shape = CircleShape
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = extColors.warmGoldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${stats.currentStreak} ${if (stats.currentStreak == 1) "يوم" else "أيام"} متتالية",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Circular Progress Ring
                        val trackColor = extColors.surfaceContainer
                        val arcColor = if (goalDone) extColors.gradeSahihText else MaterialTheme.colorScheme.primary
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(140.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 14.dp.toPx()
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                                if (animatedFraction > 0f) {
                                    drawArc(
                                        color = arcColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * animatedFraction,
                                        useCenter = false,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$completed / $target حديثاً",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Completed / Remaining / Target counters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WirdMiniMetric(
                                label = "الهدف اليومي",
                                value = "$target",
                                modifier = Modifier.weight(1f)
                            )
                            WirdMiniMetric(
                                label = "المكتمل",
                                value = "$completed",
                                highlight = completed > 0,
                                modifier = Modifier.weight(1f)
                            )
                            WirdMiniMetric(
                                label = "المتبقي",
                                value = "$remaining",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        LinearProgressIndicator(
                            progress = { animatedFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = arcColor,
                            trackColor = trackColor
                        )

                        val shortageNotice = viewModel.wirdShortageNotice
                        val noAvailableHadiths = viewModel.wirdHadiths.isEmpty() && !viewModel.isLoadingWird && shortageNotice != null
                        if (shortageNotice != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, extColors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wird_shortage_notice")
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
                                    MishkatTextIconButton(
                                        text = "تغيير مصدر الورد",
                                        iconRes = R.drawable.ic_lucide_sliders,
                                        modifier = Modifier.testTag("wird_shortage_change_source_btn"),
                                        onClick = { viewModel.wirdSubScreen = "settings" }
                                    )
                                }
                            }
                        }

                        // Primary CTA
                        val ctaLabel = when {
                            noAvailableHadiths -> "تغيير مصدر الورد"
                            goalDone -> "مراجعة ورد اليوم"
                            completed > 0 || (session.dateKey == todayKey && session.currentIndex > 0) -> "متابعة القراءة"
                            else -> "ابدأ القراءة"
                        }
                        MishkatPrimaryButton(
                            text = ctaLabel,
                            iconRes = if (noAvailableHadiths) R.drawable.ic_lucide_sliders else R.drawable.ic_lucide_book_open,
                            pillShape = true,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wird_start_reading_btn"),
                            onClick = {
                                if (noAvailableHadiths) {
                                    viewModel.wirdSubScreen = "settings"
                                } else {
                                    viewModel.openWirdReader()
                                }
                            }
                        )
                    }
                }
            }

            // 2. Reading Statistics Snapshot
            item(key = "wird_stats_snapshot", contentType = "stats_snapshot") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "إحصائيات القراءة",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        MishkatTextIconButton(
                            text = "التفاصيل والتقويم",
                            iconRes = R.drawable.ic_lucide_chevron_left,
                            modifier = Modifier.testTag("wird_open_stats_btn"),
                            onClick = {
                                viewModel.refreshWirdStats()
                                viewModel.wirdSubScreen = "stats"
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WirdStatSnapshotCard(
                            label = "هذا الأسبوع",
                            value = stats.weekRead.toLocaleString(),
                            modifier = Modifier.weight(1f)
                        )
                        WirdStatSnapshotCard(
                            label = "هذا الشهر",
                            value = stats.monthRead.toLocaleString(),
                            modifier = Modifier.weight(1f)
                        )
                        WirdStatSnapshotCard(
                            label = "الإجمالي",
                            value = stats.totalRead.toLocaleString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 3. Quick Actions: Stats + Settings & Reminder
            item(key = "wird_quick_actions", contentType = "quick_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MishkatCard(
                        onClick = {
                            viewModel.refreshWirdStats()
                            viewModel.wirdSubScreen = "stats"
                        },
                        reduceMotion = prefs.reduceMotion,
                        cornerRadius = 18.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoGraph,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "التقويم والرسوم البيانية",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تابع تطور قراءتك والأيام المكتملة هذا الشهر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                contentDescription = "فتح",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    MishkatCard(
                        onClick = { viewModel.wirdSubScreen = "settings" },
                        reduceMotion = prefs.reduceMotion,
                        cornerRadius = 18.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (config.reminderEnabled) Icons.Rounded.NotificationsActive else Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "إعداد الورد والتذكير اليومي",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (config.reminderEnabled) {
                                        String.format("الهدف: %d حديثاً · التذكير الساعة %02d:%02d", target, config.reminderHour, config.reminderMinute)
                                    } else {
                                        "الهدف: $target حديثاً · المصدر: ${config.sourceDisplayLabel}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                contentDescription = "فتح",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WirdMiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val extColors = LocalMishkatColors.current
    Surface(
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else extColors.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WirdStatSnapshotCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val extColors = LocalMishkatColors.current
    Surface(
        color = extColors.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extColors.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
