package com.example.mishkat.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.HadithNoteEntry
import com.example.mishkat.ui.theme.LocalMishkatColors

/**
 * Reusable Multiple Personal Notes section for a single Hadith.
 * - Supports unlimited independent notes per hadith (newest-first chronological order).
 * - Highlights the newest note with a clear «الأحدث» badge.
 * - Smooth spring/animated expand-collapse for the section and add-note composer.
 * - Independent inline edit and delete-with-confirmation dialog for every note.
 */
@Composable
fun HadithNotesSection(
    hadithUid: String,
    notes: List<HadithNoteEntry>,
    reduceMotion: Boolean,
    onAddNote: (String) -> Boolean,
    onUpdateNote: (String, String) -> Boolean,
    onDeleteNote: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    val extColors = LocalMishkatColors.current
    val effectiveReduced = LocalReducedMotion.current || reduceMotion

    var sectionExpanded by rememberSaveable(hadithUid) { mutableStateOf(true) }
    var showAddComposer by rememberSaveable(hadithUid) { mutableStateOf(false) }
    var newNoteDraft by rememberSaveable(hadithUid) { mutableStateOf("") }
    var editingNoteId by remember(hadithUid) { mutableStateOf<String?>(null) }
    var editDraft by remember(hadithUid) { mutableStateOf("") }
    var pendingDeleteNote by remember(hadithUid) { mutableStateOf<HadithNoteEntry?>(null) }

    val sortedNotes = remember(notes) {
        notes.sortedWith(
            compareByDescending<HadithNoteEntry> { it.createdAt }
                .thenByDescending { it.updatedAt }
        )
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (sectionExpanded) 180f else 0f,
        animationSpec = MishkatMotion.standardTween(if (effectiveReduced) 0 else MishkatMotion.STANDARD_MS),
        label = "NotesChevronRotation"
    )

    MishkatCard(
        reduceMotion = effectiveReduced,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (effectiveReduced) Modifier
                else Modifier.animateContentSize(animationSpec = MishkatMotion.contentSpring)
            )
            .testTag("hadith_notes_section_$hadithUid")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row (expand/collapse + note count badge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { sectionExpanded = !sectionExpanded }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NoteAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "فوائدي وملاحظاتي على الحديث",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (sortedNotes.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${sortedNotes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if ((!sectionExpanded || !showAddComposer) && newNoteDraft.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.testTag("unsaved_note_draft_badge")
                        ) {
                            Text(
                                text = "مسودة غير محفوظة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (sectionExpanded) "طي الملاحظات" else "عرض الملاحظات",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }

            AnimatedVisibility(
                visible = sectionExpanded,
                enter = if (effectiveReduced) EnterTransition.None
                else expandVertically(MishkatMotion.contentSpring) + fadeIn(MishkatMotion.standardTween()),
                exit = if (effectiveReduced) ExitTransition.None
                else shrinkVertically(MishkatMotion.contentSpring) + fadeOut(MishkatMotion.standardTween(MishkatMotion.FAST_MS))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Add Note toggle button
                    if (!showAddComposer) {
                        OutlinedButton(
                            onClick = { showAddComposer = true },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("add_note_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إضافة ملاحظة",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Expandable new note composer
                    AnimatedVisibility(
                        visible = showAddComposer,
                        enter = if (effectiveReduced) EnterTransition.None
                        else expandVertically(MishkatMotion.contentSpring) + fadeIn(MishkatMotion.standardTween()),
                        exit = if (effectiveReduced) ExitTransition.None
                        else shrinkVertically(MishkatMotion.contentSpring) + fadeOut(MishkatMotion.standardTween(MishkatMotion.FAST_MS))
                    ) {
                        Surface(
                            color = extColors.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = newNoteDraft,
                                    onValueChange = { newNoteDraft = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_note_input"),
                                    placeholder = { Text("اكتب فائدة أو تأملاً شخصياً جديداً...") },
                                    minLines = 2,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MishkatPrimaryButton(
                                        text = "حفظ الملاحظة",
                                        icon = Icons.Rounded.Save,
                                        pillShape = true,
                                        enabled = newNoteDraft.isNotBlank(),
                                        reduceMotion = effectiveReduced,
                                        onClick = {
                                            if (onAddNote(newNoteDraft)) {
                                                newNoteDraft = ""
                                                showAddComposer = false
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("save_new_note_btn")
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            newNoteDraft = ""
                                            showAddComposer = false
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("cancel_new_note_btn")
                                    ) {
                                        Text("إلغاء")
                                    }
                                }
                            }
                        }
                    }

                    // Empty state or list of independent notes
                    if (sortedNotes.isEmpty()) {
                        Text(
                            text = "لا توجد ملاحظات مسجلة لهذا الحديث بعد. أضف فوائدك وتأملاتك وستُحفظ محلياً دون الكتابة فوق ما سبق.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sortedNotes.forEachIndexed { index, noteEntry ->
                                val isNewest = index == 0
                                val isEditing = editingNoteId == noteEntry.noteId
                                val wasEdited = noteEntry.updatedAt > noteEntry.createdAt + 1500L

                                key(noteEntry.noteId) {
                                    Surface(
                                        color = if (isNewest) {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.50f)
                                        } else {
                                            extColors.surfaceContainer
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            width = if (isNewest) 1.dp else 0.7.dp,
                                            color = if (isNewest) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                            } else {
                                                extColors.cardBorder
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (effectiveReduced) Modifier
                                                else Modifier.animateContentSize(MishkatMotion.contentSpring)
                                            )
                                            .testTag("note_item_${noteEntry.noteId}")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Meta header: newest badge + timestamps
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isNewest) {
                                                            Surface(
                                                                color = MaterialTheme.colorScheme.primary,
                                                                shape = CircleShape,
                                                                modifier = Modifier.testTag("newest_note_badge")
                                                            ) {
                                                                Text(
                                                                    text = "الأحدث",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = formatArabicDateTime(noteEntry.createdAt),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (wasEdited) {
                                                        Text(
                                                            text = "مُعدّلة: ${formatArabicDateTime(noteEntry.updatedAt)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                                        )
                                                    }
                                                }

                                                if (!isEditing) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = {
                                                                editingNoteId = noteEntry.noteId
                                                                editDraft = noteEntry.note
                                                            },
                                                            modifier = Modifier.testTag("edit_note_btn_${noteEntry.noteId}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Edit,
                                                                contentDescription = "تعديل الملاحظة",
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(19.dp)
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { pendingDeleteNote = noteEntry },
                                                            modifier = Modifier.testTag("delete_note_btn_${noteEntry.noteId}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = "حذف الملاحظة",
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(19.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // Note body OR inline editor
                                            if (isEditing) {
                                                OutlinedTextField(
                                                    value = editDraft,
                                                    onValueChange = { editDraft = it },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("edit_note_input_${noteEntry.noteId}"),
                                                    minLines = 2,
                                                    maxLines = 5,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Button(
                                                        onClick = {
                                                            if (onUpdateNote(noteEntry.noteId, editDraft)) {
                                                                editingNoteId = null
                                                                editDraft = ""
                                                            }
                                                        },
                                                        enabled = editDraft.isNotBlank(),
                                                        shape = CircleShape,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .testTag("save_edit_note_btn_${noteEntry.noteId}")
                                                    ) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("حفظ التعديل")
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            editingNoteId = null
                                                            editDraft = ""
                                                        },
                                                        shape = CircleShape,
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("إلغاء")
                                                    }
                                                }
                                            } else {
                                                Text(
                                                    text = noteEntry.note,
                                                    style = MaterialTheme.typography.bodyMedium,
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
        }
    }

    // Delete confirmation dialog
    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = {
                Text(
                    text = "حذف الملاحظة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "هل أنت متأكد من حذف هذه الملاحظة نهائياً؟ لن تتأثر الملاحظات الأخرى لهذا الحديث.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(target.noteId)
                        pendingDeleteNote = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_note_btn")
                ) {
                    Text("حذف", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteNote = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_delete_note_btn")
                ) {
                    Text("إلغاء")
                }
            }
        )
    }
}
