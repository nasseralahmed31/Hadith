package com.example.mishkat.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.HadithCard

@Composable
fun BookScreen(viewModel: MainViewModel) {
    val collection = viewModel.selectedCollection
    val detail = viewModel.collectionDetail
    val selectedBook = viewModel.selectedBook
    val hadiths = viewModel.currentHadiths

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
                Text(
                    text = "← جميع المصنفات",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(
                onClick = { viewModel.downloadCurrentBook() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (viewModel.isDownloadingBook) "جارٍ التنزيل..." else "تنزيل الكتاب",
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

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

        // Hadith List with Bordered OutlinedCards
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (viewModel.isLoadingHadiths) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (hadiths.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "لا توجد أحاديث متاحة في هذا القسم.",
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(hadiths) { h ->
                        HadithCard(
                            hadith = h,
                            collectionName = collection?.displayName ?: "مجموعة الحديث",
                            viewModel = viewModel
                        )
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
