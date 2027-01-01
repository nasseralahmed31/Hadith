package com.example.mishkat.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.grades.EncyclopediaGradeStats
import com.example.mishkat.data.grades.HadithGradeCategory
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.ui.theme.LocalMishkatColors

/**
 * Compact dark/gold glass-style statistics card for the top of EncyclopediaScreen.
 * Shows dynamically computed grade counts using Western digits (0-9) with thousand separators.
 */
@Composable
fun EncyclopediaStatsCard(
    stats: EncyclopediaGradeStats,
    fallbackManifestTotal: Int,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val mishkat = LocalMishkatColors.current
    val isDark = mishkat.isDark
    val reduceMotion = LocalReducedMotion.current
    var expanded by rememberSaveable { mutableStateOf(true) }

    val gold = Color(0xFFD4AF37)
    val goldLight = Color(0xFFFCD34D)
    val emerald = HadithGradeCategory.SAHIH.color(isDark)
    val disputedColor = HadithGradeCategory.DISPUTED.color(isDark)
    val warningColor = HadithGradeCategory.WEAK.color(isDark)
    val fabricatedColor = HadithGradeCategory.FABRICATED.color(isDark)

    val cardBrush = if (isDark) {
        Brush.linearGradient(
            listOf(Color(0xFF15241E), Color(0xFF101915), Color(0xFF1B1910))
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFFF6FAF7), Color(0xFFFFFFFF), Color(0xFFFDF8EA))
        )
    }
    val borderBrush = Brush.linearGradient(
        listOf(gold.copy(alpha = 0.55f), goldLight.copy(alpha = 0.25f), emerald.copy(alpha = 0.30f))
    )

    val hasStats = stats.hasDisplayableGrades
    val displayTotal = if (hasStats) stats.total else fallbackManifestTotal

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier
            .fillMaxWidth()
            .testTag("encyclopedia_stats_card")
    ) {
        Column(
            modifier = Modifier
                .background(cardBrush)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row (collapsible)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("encyclopedia_stats_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = gold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, gold.copy(alpha = 0.35f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = null,
                            tint = gold,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "إحصائيات الموسوعة الحديثية",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (stats.isPreviewFallback && !stats.isFromGradesFile) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = disputedColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, disputedColor.copy(alpha = 0.40f))
                                ) {
                                    Text(
                                        text = "معاينة",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = disputedColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = when {
                                stats.isFromGradesFile -> "${EncyclopediaGradeStats.formatNumber(displayTotal)} حديثاً موثّق الدرجة"
                                stats.isPreviewFallback -> "${EncyclopediaGradeStats.formatNumber(displayTotal)} حديثاً • وضع معاينة مؤقت"
                                else -> "${EncyclopediaGradeStats.formatNumber(displayTotal)} حديثاً • بانتظار ملف الدرجات"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "طي الإحصائيات" else "عرض الإحصائيات",
                    tint = gold,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reduceMotion) fadeIn(tween(0)) else expandVertically(tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeIn(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)),
                exit = if (reduceMotion) fadeOut(tween(0)) else shrinkVertically(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 3 Interactive stat tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatsTile(
                            title = "الكل",
                            valueText = EncyclopediaGradeStats.formatNumber(displayTotal),
                            subText = if (hasStats) "100%" else "الإجمالي",
                            accent = gold,
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_tile_all"),
                            onClick = { onSelectFilter(HadithGradeFilters.ALL) }
                        )
                        StatsTile(
                            title = "مقبول",
                            valueText = if (hasStats) EncyclopediaGradeStats.formatNumber(stats.acceptedCount) else "—",
                            subText = if (hasStats) "${stats.acceptedPercent}% صحيح+حسن" else "بانتظار الملف",
                            accent = emerald,
                            icon = Icons.Rounded.CheckCircle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_tile_accepted"),
                            onClick = { onSelectFilter(HadithGradeFilters.ACCEPTED) }
                        )
                        StatsTile(
                            title = "تحذير",
                            valueText = if (hasStats) EncyclopediaGradeStats.formatNumber(stats.warningCount) else "—",
                            subText = if (hasStats) "${stats.warningPercent}% ضعيف+موضوع" else "بانتظار الملف",
                            accent = warningColor,
                            icon = Icons.Rounded.WarningAmber,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stats_tile_warning"),
                            onClick = { onSelectFilter(HadithGradeFilters.WARNING) }
                        )
                    }

                    if (hasStats && stats.total > 0) {
                        // Segmented horizontal colored progress bar
                        val acceptedW = stats.acceptedFraction.coerceAtLeast(0.01f)
                        val disputedW = stats.disputedFraction.coerceAtLeast(0f)
                        val warningW = stats.warningFraction.coerceAtLeast(0f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(acceptedW)
                                    .fillMaxHeight()
                                    .background(emerald)
                            )
                            if (disputedW > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(disputedW)
                                        .fillMaxHeight()
                                        .background(disputedColor)
                                )
                            }
                            if (warningW > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(warningW)
                                        .fillMaxHeight()
                                        .background(
                                            Brush.horizontalGradient(listOf(warningColor, fabricatedColor))
                                        )
                                )
                            }
                        }

                        // Compact breakdown pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniBreakdownDot("صحيح", stats.sahih, emerald)
                            MiniBreakdownDot("حسن", stats.hasan, HadithGradeCategory.HASAN.color(isDark))
                            MiniBreakdownDot("مختلف", stats.disputed, disputedColor)
                            MiniBreakdownDot("ضعيف/موضوع", stats.warningCount, fabricatedColor)
                        }
                    } else if (!stats.isLoading) {
                        Text(
                            text = "أضف ملف hadith_grades.jsonl.gz في assets/data لعرض توزيع درجات الأحاديث بدقة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsTile(
    title: String,
    valueText: String,
    subText: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MiniBreakdownDot(label: String, count: Int, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Text(
            text = "$label ${EncyclopediaGradeStats.formatNumber(count)}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
