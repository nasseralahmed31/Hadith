package com.example.mishkat.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun BookScreen(viewModel: MainViewModel) {
    val collection = viewModel.selectedCollection
    val detail = viewModel.collectionDetail
    val selectedBook = viewModel.selectedBook
    val hadiths = viewModel.currentHadiths
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    // 0 = Current Book Reading, 1 = All Books in Collection
    var levelTab by remember(collection?.id) { mutableStateOf(0) }
    var quickJumpVisible by remember { mutableStateOf(false) }
    var bookSearchQuery by remember(collection?.id) { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("book_screen")
    ) {
        // 1. Contextual Header + Breadcrumb Path
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        contentDescription = "رجوع إلى المصنفات",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.navigateToTab("collections") }
                    )
                    Text(
                        text = "الكتب والأبواب",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_book_open,
                        contentDescription = "انتقال سريع برقم الحديث أو الباب",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("book_quick_jump_btn"),
                        onClick = { quickJumpVisible = true }
                    )
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_search,
                        contentDescription = "بحث في المصنف",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.openSearchWithCollection(collection?.id) }
                    )
                }
            }

            // Navigation Breadcrumb Path Box
            Surface(
                color = extColors.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "المصنفات",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { viewModel.navigateToTab("collections") }
                    )
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = collection?.displayName ?: "المصنف",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    selectedBook?.let { bk ->
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = bk.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2-Pill Level Switcher
            val booksCount = detail?.books?.size ?: 0
            Surface(
                color = extColors.surfaceContainer,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isHadithView = levelTab == 0
                    Surface(
                        onClick = { levelTab = 0 },
                        color = if (isHadithView) extColors.surfaceBright else extColors.surfaceContainer,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "أحاديث الباب (${hadiths.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isHadithView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = { levelTab = 1 },
                        color = if (!isHadithView) extColors.surfaceBright else extColors.surfaceContainer,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "كل الكتب ($booksCount)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!isHadithView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        // 2. Content Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            if (levelTab == 1) {
                val allBooks = detail?.books.orEmpty()
                val books = remember(allBooks, bookSearchQuery) {
                    val q = bookSearchQuery.trim()
                    if (q.isEmpty()) allBooks
                    else allBooks.filter {
                        it.displayName.contains(q, ignoreCase = true) || it.key == q
                    }
                }
                if (allBooks.isEmpty()) {
                    MishkatEmptyState(
                        icon = Icons.Rounded.OfflinePin,
                        title = "لا توجد كتب مسجلة",
                        subtitle = "اختر مصنفاً آخر من القائمة."
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        MishkatRoundedSearchBar(
                            query = bookSearchQuery,
                            onQueryChange = { bookSearchQuery = it },
                            placeholder = "ابحث عن كتاب أو أدخل رقمه..."
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag("books_index_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            itemsIndexed(books, key = { _, bk -> bk.key }) { idx, book ->
                            val isSelected = book.key == selectedBook?.key
                            MishkatCard(
                                onClick = {
                                    viewModel.openBook(book)
                                    levelTab = 0
                                },
                                reduceMotion = prefs.reduceMotion,
                                cornerRadius = 16.dp,
                                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else extColors.cardBorder
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else extColors.surfaceContainer,
                                            shape = CircleShape,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = book.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${book.hadithCount.toLocaleString()} حديثاً • ${book.pages.size} صفحات",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                        contentDescription = "فتح",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            } else {
                when {
                    viewModel.isLoadingHadiths -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            items(4) { MishkatSkeletonCard() }
                        }
                    }
                    hadiths.isEmpty() -> {
                        Box(modifier = Modifier.padding(top = 24.dp)) {
                            MishkatEmptyState(
                                icon = Icons.Rounded.OfflinePin,
                                title = "لا توجد أحاديث في هذا الباب",
                                subtitle = "اختر كتاباً آخر من تبويب كل الكتب."
                            )
                        }
                    }
                    else -> {
                        val colName = collection?.displayName ?: "مكتبة مشكاة"
                        val siblings = remember(hadiths, colName) { hadiths.map { it to colName } }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().testTag("book_hadiths_list"),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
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
        }

        // 3. Pagination Footer
        if (levelTab == 0 && selectedBook != null && selectedBook.pages.isNotEmpty()) {
            HorizontalDivider(color = extColors.cardBorder)
            Surface(color = extColors.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatSecondaryButton(
                        text = "السابق",
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        enabled = viewModel.currentPageIndex > 0,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.setPage(viewModel.currentPageIndex - 1) }
                    )
                    Text(
                        text = "صفحة ${viewModel.currentPageIndex + 1} من ${selectedBook.pages.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MishkatSecondaryButton(
                        text = "التالي",
                        trailingIconRes = R.drawable.ic_lucide_arrow_left,
                        enabled = viewModel.currentPageIndex < selectedBook.pages.size - 1,
                        selected = true,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.setPage(viewModel.currentPageIndex + 1) }
                    )
                }
            }
        }
    }

    if (quickJumpVisible) {
        QuickJumpDialog(
            viewModel = viewModel,
            initialCollectionId = collection?.id,
            books = detail?.books.orEmpty(),
            onBookSelected = { bk ->
                viewModel.openBook(bk)
                levelTab = 0
            },
            onDismiss = { quickJumpVisible = false }
        )
    }
}
