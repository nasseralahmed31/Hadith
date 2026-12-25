package com.example.mishkat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.userdb.UserPalette
import com.example.mishkat.ui.theme.LocalMishkatColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ResolvedAccentColors(
    val container: Color,
    val content: Color
)

@Composable
fun resolveUserAccentColors(colorKey: String): ResolvedAccentColors {
    val isDark = LocalMishkatColors.current.isDark
    return when (colorKey) {
        "gold" -> if (isDark) ResolvedAccentColors(Color(0xFF3D2E0A), Color(0xFFF5CC74))
        else ResolvedAccentColors(Color(0xFFFBF0D5), Color(0xFF6B4B00))
        "teal" -> if (isDark) ResolvedAccentColors(Color(0xFF103838), Color(0xFF8CDAD8))
        else ResolvedAccentColors(Color(0xFFDCEFEF), Color(0xFF0A4F4F))
        "indigo" -> if (isDark) ResolvedAccentColors(Color(0xFF1F2747), Color(0xFFB3C2FA))
        else ResolvedAccentColors(Color(0xFFE4E8F8), Color(0xFF283A7A))
        "amber" -> if (isDark) ResolvedAccentColors(Color(0xFF3E2912), Color(0xFFF9BE7C))
        else ResolvedAccentColors(Color(0xFFFCECD9), Color(0xFF7B4308))
        "rose" -> if (isDark) ResolvedAccentColors(Color(0xFF422128), Color(0xFFF7B5C2))
        else ResolvedAccentColors(Color(0xFFF9E5E9), Color(0xFF7A283A))
        "plum" -> if (isDark) ResolvedAccentColors(Color(0xFF33213F), Color(0xFFDFB8F5))
        else ResolvedAccentColors(Color(0xFFF0E4F7), Color(0xFF552B70))
        "slate" -> if (isDark) ResolvedAccentColors(Color(0xFF252E34), Color(0xFFBCCAD4))
        else ResolvedAccentColors(Color(0xFFE6ECEF), Color(0xFF314452))
        else -> if (isDark) ResolvedAccentColors(Color(0xFF134433), Color(0xFFA2E2C4))
        else ResolvedAccentColors(Color(0xFFDFEFE7), Color(0xFF074732))
    }
}

fun resolveUserIconVector(iconKey: String): ImageVector {
    return when (iconKey) {
        "bookmark" -> Icons.Rounded.Bookmark
        "heart" -> Icons.Rounded.Favorite
        "star" -> Icons.Rounded.Star
        "book" -> Icons.AutoMirrored.Rounded.MenuBook
        "flag" -> Icons.Rounded.Flag
        "tag" -> Icons.AutoMirrored.Rounded.Label
        "sparkles" -> Icons.Rounded.AutoAwesome
        "shield" -> Icons.Rounded.Shield
        "layers" -> Icons.Rounded.Layers
        else -> Icons.Rounded.Folder
    }
}

fun formatArabicDateTime(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("yyyy/MM/dd · HH:mm", Locale.US).format(Date(timestamp))
}

fun formatFileSizeReadable(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes بايت"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f ك.ب", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f م.ب", bytes / (1024.0 * 1024.0))
    }
}

@Composable
fun UserAccentChip(
    label: String,
    colorKey: String,
    iconKey: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val accent = resolveUserAccentColors(colorKey)
    val bg = if (selected) accent.content else accent.container
    val fg = if (selected) MaterialTheme.colorScheme.surface else accent.content
    val border = if (selected) BorderStroke(1.2.dp, accent.content) else BorderStroke(0.7.dp, accent.content.copy(alpha = 0.28f))

    val innerContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = resolveUserIconVector(iconKey),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (count != null) "$label ($count)" else label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = bg,
            border = border,
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) { innerContent() }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = bg,
            border = border,
            modifier = modifier
        ) {
            innerContent()
        }
    }
}

@Composable
fun ColorKeyPickerRow(
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UserPalette.colorKeys.forEach { key ->
            val accent = resolveUserAccentColors(key)
            val isSelected = selectedKey == key
            Surface(
                onClick = { onSelect(key) },
                shape = CircleShape,
                color = accent.container,
                border = BorderStroke(if (isSelected) 2.2.dp else 1.dp, if (isSelected) accent.content else accent.content.copy(alpha = 0.35f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = UserPalette.colorLabels[key],
                            tint = accent.content,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = accent.content,
                            modifier = Modifier.size(16.dp)
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
fun IconKeyPickerRow(
    selectedKey: String,
    colorKey: String,
    onSelect: (String) -> Unit
) {
    val accent = resolveUserAccentColors(colorKey)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UserPalette.iconKeys.forEach { key ->
            val isSelected = selectedKey == key
            Surface(
                onClick = { onSelect(key) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) accent.container else LocalMishkatColors.current.surfaceContainer,
                border = BorderStroke(
                    width = if (isSelected) 1.8.dp else 0.8.dp,
                    color = if (isSelected) accent.content else LocalMishkatColors.current.cardBorder
                ),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = resolveUserIconVector(key),
                        contentDescription = UserPalette.iconLabels[key],
                        tint = if (isSelected) accent.content else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HadithReadStateBadge(
    isRead: Boolean,
    readCount: Int = 0,
    compact: Boolean = false
) {
    val ext = LocalMishkatColors.current
    if (isRead) {
        Surface(
            color = ext.readStateBg,
            shape = CircleShape
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DoneAll,
                    contentDescription = "مقروء",
                    tint = ext.readStateText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (!compact && readCount > 1) "مقروء ($readCount)" else "مقروء",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.readStateText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    } else if (!compact) {
        Surface(
            color = ext.surfaceContainer,
            shape = CircleShape,
            border = BorderStroke(0.6.dp, ext.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = "غير مقروء",
                    tint = ext.unreadIndicator,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "غير مقروء",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ReorderArrowButtons(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onMoveUp,
            enabled = canMoveUp,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "تحريك للأعلى",
                tint = if (canMoveUp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onMoveDown,
            enabled = canMoveDown,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "تحريك للأسفل",
                tint = if (canMoveDown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
