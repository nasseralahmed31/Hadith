package com.example.mishkat.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel

@Composable
fun BookScreen(viewModel: MainViewModel) {
    val collection = viewModel.selectedCollection
    val detail = viewModel.collectionDetail
    val selectedBook = viewModel.selectedBook
    val hadiths = viewModel.currentHadiths
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Top navigation & download
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { viewModel.currentTab = "home" }) {
                Text(text = "← جميع المصنفات", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { viewModel.downloadCurrentBook() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(text = if (viewModel.isDownloadingBook) "جارٍ التنزيل..." else "تنزيل الكتاب", fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = collection?.displayName ?: "الكتاب",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "${collection?.hadithCount ?: 0} حديث",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.outline
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Books Filter Chips
        if (detail != null && detail.books.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                detail.books.forEach { book ->
                    val isSelected = book.key == selectedBook?.key
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.openBook(book) },
                        label = { Text(book.displayName) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Hadith List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (viewModel.isLoadingHadiths) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (hadiths.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "لا توجد أحاديث متاحة في هذا القسم.", color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(hadiths) { h ->
                        val isSaved = savedList.any { it.id == h.uniqueId }
                        HadithItemCard(
                            hadith = h,
                            isSaved = isSaved,
                            viewModel = viewModel,
                            onSaveClick = { viewModel.toggleSaveHadith(h) },
                            onExplainClick = { viewModel.openExplanation(h) },
                            onCopyClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Hadith", h.fullText)
                                clipboard.setPrimaryClip(clip)
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), thickness = 1.dp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Pagination Controls
        if (selectedBook != null && selectedBook.pages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { viewModel.setPage(viewModel.currentPageIndex - 1) },
                    enabled = viewModel.currentPageIndex > 0
                ) {
                    Text("السابق")
                }
                Text(
                    text = "${viewModel.currentPageIndex + 1} / ${selectedBook.pages.size}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(
                    onClick = { viewModel.setPage(viewModel.currentPageIndex + 1) },
                    enabled = viewModel.currentPageIndex < selectedBook.pages.size - 1
                ) {
                    Text("التالي")
                }
            }
        }
    }
}

@Composable
fun HadithItemCard(
    hadith: Hadith,
    isSaved: Boolean,
    viewModel: MainViewModel,
    onSaveClick: () -> Unit,
    onExplainClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = hadith.reference ?: hadith.inBookReference ?: "حديث",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                text = hadith.narrator ?: "",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = hadith.fullText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 32.sp
        )
        if (!hadith.gradeAr.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = hadith.gradeAr!!,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onSaveClick, shape = RoundedCornerShape(8.dp)) {
                Text(if (isSaved) "★ محفوظ" else "☆ حفظ", fontSize = 11.sp)
            }
            OutlinedButton(onClick = onExplainClick, shape = RoundedCornerShape(8.dp)) {
                Text("📖 شرح", fontSize = 11.sp)
            }
            OutlinedButton(onClick = { viewModel.openCardDialog(hadith) }, shape = RoundedCornerShape(8.dp)) {
                Text("🎨 بطاقة", fontSize = 11.sp)
            }
            TextButton(onClick = onCopyClick) {
                Text("نسخ", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
