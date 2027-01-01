package com.example.mishkat.ui.screens.wird

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.screens.toLocaleString
import com.example.mishkat.ui.theme.LocalMishkatColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun WirdStatsView(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val config = viewModel.wirdConfigFlow.collectAsState().value
    val stats = viewModel.wirdStatsSummary
    val extColors = LocalMishkatColors.current
    val todayKey = viewModel.wirdStorage.todayDateKey()

    var monthOffset by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wird_stats_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "العودة",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                onClick = { viewModel.wirdSubScreen = "overview" }
            )
            Column {
                Text(
                    text = "إحصائيات وِردي الحديثي",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "تقرير القراءة والإنجاز اليومي والشهري",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("wird_stats_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 6 KPI Cards Grid
            item(key = "wird_stats_kpis", contentType = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiTile(
                            label = "إجمالي المقروء",
                            value = stats.totalRead.toLocaleString(),
                            accent = true,
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiTile(
                            label = "أحاديث اليوم",
                            value = "${stats.todayRead}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiTile(
                            label = "هذا الأسبوع",
                            value = stats.weekRead.toLocaleString(),
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiTile(
                            label = "هذا الشهر",
                            value = stats.monthRead.toLocaleString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatsKpiTile(
                            label = "المتوسط اليومي",
                            value = String.format(Locale.US, "%.1f", stats.dailyAverage),
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiTile(
                            label = "الأيام المتتالية",
                            value = "${stats.currentStreak} يوم",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Last 7 Days Bar Chart (Canvas)
            item(key = "wird_stats_chart", contentType = "bar_chart") {
                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "تطور القراءة (آخر 7 أيام)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الهدف: ${config.dailyTarget}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        val points = stats.last7Days
                        val maxVal = maxOf(config.dailyTarget, points.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
                        val barPrimary = MaterialTheme.colorScheme.primary
                        val barGoal = extColors.gradeSahihText
                        val barEmpty = extColors.surfaceContainer
                        val goalLineColor = extColors.warmGoldAccent

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .testTag("wird_bar_chart")
                        ) {
                            val w = size.width
                            val h = size.height
                            val topPad = 12.dp.toPx()
                            val usableH = h - topPad

                            // Goal dashed line
                            val goalRatio = (config.dailyTarget.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                            val goalY = topPad + usableH * (1f - goalRatio)
                            drawLine(
                                color = goalLineColor.copy(alpha = 0.7f),
                                start = Offset(0f, goalY),
                                end = Offset(w, goalY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )

                            if (points.isNotEmpty()) {
                                val slotW = w / points.size.toFloat()
                                val barW = (slotW * 0.52f).coerceAtMost(28.dp.toPx())
                                points.forEachIndexed { i, pt ->
                                    val centerX = slotW * i + slotW / 2f
                                    // Background slot bar
                                    drawRoundRect(
                                        color = barEmpty,
                                        topLeft = Offset(centerX - barW / 2f, topPad),
                                        size = Size(barW, usableH),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                    if (pt.count > 0) {
                                        val ratio = (pt.count.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                                        val bh = usableH * ratio
                                        drawRoundRect(
                                            color = if (pt.metGoal) barGoal else barPrimary,
                                            topLeft = Offset(centerX - barW / 2f, h - bh),
                                            size = Size(barW, bh),
                                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            points.forEach { pt ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${pt.count}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pt.metGoal) extColors.gradeSahihText else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = pt.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Monthly Calendar Grid
            item(key = "wird_stats_calendar", contentType = "calendar_grid") {
                val monthCal = remember(monthOffset) {
                    Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, monthOffset)
                    }
                }
                val monthTitle = remember(monthOffset) {
                    val months = arrayOf(
                        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
                        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
                    )
                    "${months[monthCal.get(Calendar.MONTH)]} ${monthCal.get(Calendar.YEAR)}"
                }
                val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
                val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                // Week starts Saturday in Arabic calendar
                val firstDayOffset = (monthCal.get(Calendar.DAY_OF_WEEK) % 7) // Sat=0, Sun=1, ... Fri=6

                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .testTag("wird_monthly_calendar"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MishkatIconBoxButton(
                                iconRes = R.drawable.ic_lucide_arrow_right,
                                contentDescription = "الشهر السابق",
                                circular = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { monthOffset -= 1 }
                            )
                            Text(
                                text = monthTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            MishkatIconBoxButton(
                                iconRes = R.drawable.ic_lucide_chevron_left,
                                contentDescription = "الشهر التالي",
                                circular = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { if (monthOffset < 0) monthOffset += 1 }
                            )
                        }

                        // Weekday Headers
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("س", "ح", "ن", "ث", "ر", "خ", "ج").forEach { d ->
                                Text(
                                    text = d,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val totalCells = firstDayOffset + daysInMonth
                        val rows = (totalCells + 6) / 7
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (r in 0 until rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (c in 0 until 7) {
                                        val cellIdx = r * 7 + c
                                        val dayNum = cellIdx - firstDayOffset + 1
                                        if (dayNum !in 1..daysInMonth) {
                                            Spacer(modifier = Modifier.weight(1f).height(38.dp))
                                        } else {
                                            val dayCal = (monthCal.clone() as Calendar).apply {
                                                set(Calendar.DAY_OF_MONTH, dayNum)
                                            }
                                            val key = fmt.format(dayCal.time)
                                            val count = stats.dailyCounts[key] ?: 0
                                            val isCompleted = key in stats.completedDateKeys
                                            val isPartial = count > 0 && !isCompleted
                                            val isToday = key == todayKey

                                            Surface(
                                                color = when {
                                                    isCompleted -> MaterialTheme.colorScheme.primary
                                                    isPartial -> MaterialTheme.colorScheme.secondaryContainer
                                                    else -> extColors.surfaceContainer
                                                },
                                                shape = CircleShape,
                                                border = if (isToday) {
                                                    BorderStroke(2.dp, extColors.warmGoldAccent)
                                                } else null,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "$dayNum",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = when {
                                                            isCompleted -> MaterialTheme.colorScheme.onPrimary
                                                            isPartial -> MaterialTheme.colorScheme.onSecondaryContainer
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        fontWeight = if (isCompleted || isToday) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalendarLegendDot(color = MaterialTheme.colorScheme.primary, label = "يوم مكتمل")
                            CalendarLegendDot(color = MaterialTheme.colorScheme.secondaryContainer, label = "قراءة جزئية")
                            CalendarLegendDot(color = extColors.surfaceContainer, label = "لم يكتمل")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    val extColors = LocalMishkatColors.current
    Surface(
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else extColors.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, extColors.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CalendarLegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
