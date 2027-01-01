package com.example.mishkat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.grades.HadithGradeCategory
import com.example.mishkat.data.grades.HadithGradeEntry
import com.example.mishkat.ui.theme.LocalMishkatColors

fun HadithGradeCategory.color(isDark: Boolean): Color =
    Color(if (isDark) darkHex else lightHex)

fun HadithGradeCategory.icon(): ImageVector = when (this) {
    HadithGradeCategory.SAHIH -> Icons.Rounded.CheckCircle
    HadithGradeCategory.HASAN -> Icons.Rounded.Check
    HadithGradeCategory.DISPUTED -> Icons.AutoMirrored.Outlined.HelpOutline
    HadithGradeCategory.WEAK -> Icons.Rounded.WarningAmber
    HadithGradeCategory.FABRICATED -> Icons.Rounded.Block
}

/**
 * Compact pill badge displaying `[الدرجة] • [المُخرِّج]` with semantic color coding
 * (14% alpha fill, 35% alpha 1.dp border) and no truncation on narrow screens.
 */
@Composable
fun HadithGradePillBadge(
    entry: HadithGradeEntry,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val isDark = LocalMishkatColors.current.isDark
    val accent = entry.category.color(isDark)
    val bg = accent.copy(alpha = if (prominent) 0.18f else 0.14f)
    val border = accent.copy(alpha = 0.35f)
    val clickableMod = if (onClick != null) {
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "درجة الحديث: ${entry.shortBadgeText}. اضغط للتفاصيل"
            }
    } else {
        Modifier.semantics {
            contentDescription = "درجة الحديث: ${entry.shortBadgeText}"
        }
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .testTag("hadith_grade_pill_${entry.category.name.lowercase()}")
            .then(clickableMod)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (prominent) 12.dp else 9.dp,
                vertical = if (prominent) 6.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = entry.category.icon(),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(if (prominent) 16.dp else 13.dp)
            )
            Text(
                text = entry.shortBadgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (prominent) 12.sp else 10.5.sp,
                    lineHeight = if (prominent) 16.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = accent,
                softWrap = true
            )
        }
    }
}

/**
 * Gentle warning banner shown above the Matn card when a hadith is graded as fabricated (موضوع / مكذوب).
 */
@Composable
fun FabricatedHadithWarningBanner(
    scholar: String = "",
    modifier: Modifier = Modifier
) {
    val isDark = LocalMishkatColors.current.isDark
    val danger = HadithGradeCategory.FABRICATED.color(isDark)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = danger.copy(alpha = if (isDark) 0.16f else 0.10f),
        border = BorderStroke(1.dp, danger.copy(alpha = 0.40f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("fabricated_warning_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "تنبيه",
                tint = danger,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "تنبيه مهم: هذا النص موضوع / مكذوب",
                    style = MaterialTheme.typography.labelLarge,
                    color = danger,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        append("لا يصح نسبة هذا الحديث إلى النبي ﷺ؛ وإنما أُدرج للبيان والتحذير من روايته.")
                        if (scholar.isNotBlank()) append(" (المصدر/المُخرِّج: $scholar)")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Dialog explaining a hadith's authentication grade and full scholar attribution.
 */
@Composable
fun HadithGradeExplanationDialog(
    entry: HadithGradeEntry,
    onDismiss: () -> Unit
) {
    val isDark = LocalMishkatColors.current.isDark
    val accent = entry.category.color(isDark)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Surface(
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Icon(
                    imageVector = entry.category.icon(),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "درجة الحديث: ${entry.category.labelAr}",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (entry.scholar.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "المُخرِّج / المصدر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = entry.scholar,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Text(
                    text = entry.category.explanationAr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (entry.grade != entry.category.labelAr) {
                    Text(
                        text = "النص الأصلي للحكم: ${entry.grade}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("grade_dialog_close_btn")
            ) {
                Text("حسناً")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HadithGradeFilterChipsRow(
    selectedFilterKey: String?,
    onSelectFilter: (String?) -> Unit,
    options: List<Pair<String, String>> = com.example.mishkat.data.grades.HadithGradeFilters.chipOptions,
    modifier: Modifier = Modifier
) {
    val isDark = LocalMishkatColors.current.isDark
    val effective = selectedFilterKey?.takeIf { it.isNotBlank() } ?: com.example.mishkat.data.grades.HadithGradeFilters.ALL
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (key, label) ->
            val selected = effective == key
            val cat = HadithGradeCategory.fromRawGrade(key)
            val tint = cat?.color(isDark) ?: MaterialTheme.colorScheme.primary
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) tint.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = if (selected) 1.2.dp else 1.dp,
                    color = if (selected) tint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .testTag("grade_filter_chip_$key")
                    .clickable {
                        onSelectFilter(if (key == com.example.mishkat.data.grades.HadithGradeFilters.ALL) null else key)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (cat != null) {
                        Icon(
                            imageVector = cat.icon(),
                            contentDescription = null,
                            tint = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
