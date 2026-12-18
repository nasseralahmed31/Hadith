package com.example.mishkat.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.model.BookItem
import com.example.mishkat.ui.MainViewModel

@Composable
fun QuickJumpDialog(
    viewModel: MainViewModel,
    initialCollectionId: String? = null,
    books: List<BookItem> = emptyList(),
    onBookSelected: ((BookItem) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val collections = viewModel.manifest?.collections.orEmpty()
    val prefs = viewModel.prefsFlow.collectAsState().value

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Hadith Number, 1 = Book/Chapter
    var hadithNumInput by remember { mutableStateOf("") }
    var selectedColId by remember(initialCollectionId) { mutableStateOf(initialCollectionId) }
    var bookQuery by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "الانتقال السريع",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (books.isNotEmpty() && onBookSelected != null) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = modeTab == 0,
                            onClick = { modeTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("رقم الحديث")
                        }
                        SegmentedButton(
                            selected = modeTab == 1,
                            onClick = { modeTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("الكتاب / الباب")
                        }
                    }
                }

                if (modeTab == 0) {
                    OutlinedTextField(
                        value = hadithNumInput,
                        onValueChange = { hadithNumInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("رقم الحديث") },
                        placeholder = { Text("مثال: 1 أو 520") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_jump_number_input")
                    )

                    if (collections.isNotEmpty()) {
                        Text(
                            text = "نطاق البحث:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MishkatCapsuleButton(
                                label = "الكل",
                                selected = selectedColId == null,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { selectedColId = null }
                            )
                            collections.forEach { col ->
                                MishkatCapsuleButton(
                                    label = col.displayName,
                                    selected = selectedColId == col.id,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = { selectedColId = col.id }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = bookQuery,
                        onValueChange = { bookQuery = it },
                        label = { Text("رقم أو اسم الكتاب/الباب") },
                        placeholder = { Text("مثال: 2 أو الإيمان") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val matched = remember(books, bookQuery) {
                        val q = bookQuery.trim()
                        if (q.isEmpty()) books.take(6)
                        else books.filterIndexed { idx, bk ->
                            bk.displayName.contains(q, ignoreCase = true) ||
                                bk.key == q ||
                                "${idx + 1}" == q
                        }.take(6)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        matched.forEach { bk ->
                            MishkatSecondaryButton(
                                text = "${bk.key}. ${bk.displayName}",
                                pillShape = true,
                                modifier = Modifier.fillMaxWidth(),
                                reduceMotion = prefs.reduceMotion,
                                onClick = {
                                    onBookSelected?.invoke(bk)
                                    onDismiss()
                                }
                            )
                        }
                        if (matched.isEmpty()) {
                            Text(
                                text = "لا يوجد كتاب مطابق",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (modeTab == 0) {
                Button(
                    onClick = {
                        viewModel.quickJumpToHadithNumber(hadithNumInput, selectedColId)
                        onDismiss()
                    },
                    enabled = hadithNumInput.isNotBlank() && !viewModel.isQuickJumping,
                    modifier = Modifier.testTag("quick_jump_confirm_btn")
                ) {
                    Text("انتقال")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}
