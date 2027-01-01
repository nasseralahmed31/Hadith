package com.example.mishkat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.userdb.HadithTag
import com.example.mishkat.data.local.userdb.normalizeUserLabel
import com.example.mishkat.ui.theme.LocalMishkatColors

/**
 * Inline Tags management bottom sheet from HadithDetailScreen:
 * search existing tags, multi-toggle tags on the current hadith, or create a new tag directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HadithTagsBottomSheet(
    tags: List<HadithTag>,
    assignedTagIds: Set<String>,
    onToggleTag: (HadithTag, Boolean) -> Unit,
    onCreateTagAndAssign: (name: String, colorKey: String, iconKey: String) -> String?,
    onDismiss: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    var search by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }

    val filtered = remember(tags, search) {
        val q = normalizeUserLabel(search)
        if (q.isBlank()) tags else tags.filter { it.normalizedName.contains(q) || it.name.contains(search.trim(), true) }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extColors.surfaceBright
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("hadith_tags_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("إدارة وسوم الحديث", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "اختر وسماً أو أكثر، أو أنشئ وسماً جديداً",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) { Text("تم") }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("ابحث عن وسم...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tags_sheet_search_input")
            )

            Surface(
                onClick = {
                    createError = null
                    showCreateDialog = true
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("tags_sheet_create_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        text = if (search.trim().isNotEmpty()) "إنشاء وسم «${search.trim()}» وربطه" else "إنشاء وسم جديد",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.tagId }, contentType = { "sheet_tag" }) { tag ->
                    val isAssigned = tag.tagId in assignedTagIds
                    val accent = resolveUserAccentColors(tag.colorKey)
                    Surface(
                        onClick = { onToggleTag(tag, !isAssigned) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isAssigned) accent.container.copy(alpha = 0.72f) else extColors.surfaceContainerLow,
                        border = BorderStroke(if (isAssigned) 1.4.dp else 0.8.dp, if (isAssigned) accent.content.copy(alpha = 0.5f) else extColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("tags_sheet_row_${tag.tagId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = accent.container,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = resolveUserIconVector(tag.iconKey),
                                        contentDescription = null,
                                        tint = accent.content,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tag.hadithCount} حديثاً" + if (tag.isPreset) " · جاهز" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Checkbox(
                                checked = isAssigned,
                                onCheckedChange = { checked -> onToggleTag(tag, checked) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        TagEditorDialog(
            title = "إنشاء وسم جديد",
            confirmLabel = "إنشاء وربط",
            initialName = search.trim(),
            errorMessage = createError,
            onConfirm = { name, colorKey, iconKey ->
                val err = onCreateTagAndAssign(name, colorKey, iconKey)
                if (err == null) {
                    showCreateDialog = false
                    search = ""
                } else {
                    createError = err
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
fun TagEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    initialColorKey: String = "emerald",
    initialIconKey: String = "tag",
    errorMessage: String? = null,
    onConfirm: (name: String, colorKey: String, iconKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var colorKey by remember { mutableStateOf(initialColorKey) }
    var iconKey by remember { mutableStateOf(initialIconKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الوسم") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_editor_name_input")
                )
                Text("لون الوسم", style = MaterialTheme.typography.labelMedium)
                ColorKeyPickerRow(selectedKey = colorKey, onSelect = { colorKey = it })
                Text("أيقونة الوسم", style = MaterialTheme.typography.labelMedium)
                IconKeyPickerRow(selectedKey = iconKey, colorKey = colorKey, onSelect = { iconKey = it })
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, colorKey, iconKey) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("tag_editor_save_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
