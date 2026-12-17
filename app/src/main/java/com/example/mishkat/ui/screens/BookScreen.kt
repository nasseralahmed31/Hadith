package com.example.mishkat.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*

@Composable
fun BookScreen(viewModel: MainViewModel) {
    val collection = viewModel.selectedCollection
    val detail = viewModel.collectionDetail
    val selectedBook = viewModel.selectedBook
    val hadiths = viewModel.currentHadiths
    val downloads = viewModel.downloadsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value

    val isBookDownloaded = selectedBook != null && collection != null &&
        downloads.any { it.key == "${collection.id}:${selectedBook.key}" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MishkatTextIconButton(
                text = "جميع المصنفات",
                iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                onClick = { viewModel.currentTab = "home" }
            )

            MishkatSecondaryButton(
                text = when {
                    viewModel.isDownloadingBook -> "جارٍ الحفظ ${(viewModel.downloadProgress * 100).toInt()}%"
                    isBookDownloaded -> "محفوظ محلياً"
                    else -> "حفظ الكتاب"
                },
                iconRes = com.example.R.drawable.ic_lucide_download,
                selected = isBookDownloaded,
                enabled = !viewModel.isDownloadingBook && selectedBook != null,
                reduceMotion = prefs.reduceMotion,
                onClick = { viewModel.downloadCurrentBook() }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = collection?.displayName ?: "المصنف",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = buildString {
                append("${(collection?.hadithCount ?: 0).toLocaleString()} نصاً")
                selectedBook?.let { append(" · ${it.displayName}") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (detail != null && detail.books.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                detail.books.forEach { book ->
                    val isSelected = book.key == selectedBook?.key
                    MishkatCapsuleButton(
                        label = book.displayName,
                        selected = isSelected,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.openBook(book) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                viewModel.isLoadingHadiths -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(4) { MishkatSkeletonCard() }
                    }
                }
                hadiths.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.OfflinePin,
                        title = "لا توجد أحاديث في هذا الباب",
                        subtitle = "اختر باباً آخر من الشريط أعلاه."
                    )
                }
                else -> {
                    val colName = collection?.displayName ?: "مكتبة مشكاة"
                    val siblings = remember(hadiths, colName) { hadiths.map { it to colName } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("book_hadiths_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(hadiths, key = { it.uniqueId }) { h ->
                            HadithCard(
                                hadith = h,
                                collectionName = colName,
                                viewModel = viewModel,
                                onOpenDetail = { viewModel.openHadithDetail(h, colName, siblings) }
                            )
                        }
                    }
                }
            }
        }

        if (selectedBook != null && selectedBook.pages.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MishkatSecondaryButton(
                    text = "السابق",
                    iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                    enabled = viewModel.currentPageIndex > 0,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.setPage(viewModel.currentPageIndex - 1) }
                )
                Text(
                    text = "صفحة ${viewModel.currentPageIndex + 1} من ${selectedBook.pages.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MishkatSecondaryButton(
                    text = "التالي",
                    iconRes = com.example.R.drawable.ic_lucide_arrow_left,
                    enabled = viewModel.currentPageIndex < selectedBook.pages.size - 1,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.setPage(viewModel.currentPageIndex + 1) }
                )
            }
        }
    }
}
