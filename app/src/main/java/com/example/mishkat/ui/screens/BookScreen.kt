package com.example.mishkat.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.local.userdb.BookBookmarkKeys
import com.example.mishkat.data.local.userdb.computeClampedProgress
import com.example.mishkat.data.local.userdb.computeScopedReadProgress
import com.example.mishkat.data.local.userdb.resolveResumeTarget
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(FlowPreview::class)
@Composable
fun BookScreen(viewModel: MainViewModel) {
    val collection = viewModel.selectedCollection
    val detail = viewModel.collectionDetail
    val selectedBook = viewModel.selectedBook
    val hadiths = viewModel.currentHadiths
    val prefs = viewModel.prefsFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val bookBookmarks = viewModel.bookBookmarksFlow.collectAsState().value
    val validBookUidsMap = viewModel.validBookUidsCache.collectAsState().value
    val extColors = LocalMishkatColors.current
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val coroutineScope = rememberCoroutineScope()

    // 0 = Current Book Reading, 1 = All Books in Collection
    var levelTab by remember(collection?.id) { mutableStateOf(0) }
    var quickJumpVisible by remember { mutableStateOf(false) }
    var bookSearchQuery by remember(collection?.id) { mutableStateOf("") }
    var unreadOnly by remember(collection?.id, selectedBook?.key) { mutableStateOf(false) }
    var highlightedHadithUid by remember { mutableStateOf<String?>(null) }

    val headerState = rememberCollapsibleHeaderState(maxCollapseDp = 56.dp)
    LaunchedEffect(levelTab, collection?.id, selectedBook?.key) {
        headerState.reset()
        val colId = collection?.id
        val bkKey = selectedBook?.key
        if (!colId.isNullOrBlank() && !bkKey.isNullOrBlank()) {
            viewModel.ensureBookValidUidsLoaded(colId, bkKey)
        }
    }
    val collapseFraction = if (reducedMotion) 0f else headerState.collapseFraction

    val bookScopeKey = remember(collection?.id, selectedBook?.key) {
        val c = collection?.id.orEmpty()
        val b = selectedBook?.key.orEmpty()
        if (c.isNotBlank() && b.isNotBlank()) BookBookmarkKeys.book(c, b) else ""
    }
    val currentBookBookmark = if (bookScopeKey.isNotBlank()) bookBookmarks[bookScopeKey] else null
    val validUidsForSelectedBook = remember(validBookUidsMap, collection?.id, selectedBook?.key) {
        val key = "${collection?.id.orEmpty()}:${selectedBook?.key.orEmpty()}"
        validBookUidsMap[key]
    }
    val bookClampedProgress = remember(readStates, collection?.id, selectedBook?.key, selectedBook?.hadithCount, validUidsForSelectedBook) {
        val total = selectedBook?.hadithCount ?: 0
        if (!validUidsForSelectedBook.isNullOrEmpty()) {
            computeScopedReadProgress(
                userReadUids = readStates.keys,
                validScopeHadithIds = validUidsForSelectedBook,
                displayTotalOverride = total.takeIf { it > 0 } ?: validUidsForSelectedBook.size
            )
        } else {
            val colId = collection?.id.orEmpty()
            val bkKey = selectedBook?.key.orEmpty()
            val count = readStates.values.asSequence()
                .filter { it.collectionId == colId && it.bookKey == bkKey }
                .map { it.hadithUid }
                .toSet()
                .size
            computeClampedProgress(count, total)
        }
    }
    val readCountInSelectedBook = bookClampedProgress.safeReadCount
    val readCountsByBook = remember(readStates, collection?.id, detail?.books) {
        val colId = collection?.id ?: return@remember emptyMap()
        val bookTotals = detail?.books?.associate { it.key to it.hadithCount }.orEmpty()
        readStates.values
            .filter { it.collectionId == colId && !it.bookKey.isNullOrBlank() }
            .groupBy { it.bookKey!! }
            .mapValues { (bk, recs) ->
                val uniqueCount = recs.mapTo(HashSet()) { it.hadithUid }.size
                val maxTotal = bookTotals[bk] ?: uniqueCount
                uniqueCount.coerceIn(0, maxTotal.coerceAtLeast(0))
            }
    }
    val lastReadInBook = remember(readStates, collection?.id, selectedBook?.key) {
        val colId = collection?.id ?: return@remember null
        val bkKey = selectedBook?.key ?: return@remember null
        readStates.values
            .filter { it.collectionId == colId && it.bookKey == bkKey }
            .maxByOrNull { it.lastReadAt }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (reducedMotion) Modifier
                else Modifier.nestedScroll(headerState.nestedScrollConnection)
            )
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

            // Navigation Breadcrumb Path Box (smoothly collapses on scroll down)
            Surface(
                color = extColors.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val collapsedH = (placeable.height * (1f - collapseFraction)).roundToInt().coerceAtLeast(0)
                        layout(placeable.width, collapsedH) {
                            if (collapsedH > 0) {
                                placeable.placeRelative(0, collapsedH - placeable.height)
                            }
                        }
                    }
                    .graphicsLayer {
                        alpha = (1f - collapseFraction * 1.25f).coerceIn(0f, 1f)
                    }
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
                            itemsIndexed(
                                books,
                                key = { _, bk -> bk.key },
                                contentType = { _, _ -> "book_row" }
                            ) { idx, book ->
                            val isSelected = book.key == selectedBook?.key
                            Box(
                                modifier = if (reducedMotion) Modifier else Modifier.animateItem()
                            ) {
                            MishkatCard(
                                onClick = {
                                    viewModel.openBook(book)
                                    levelTab = 0
                                },
                                reduceMotion = reducedMotion,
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
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = book.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val bookRead = readCountsByBook[book.key] ?: 0
                                            Text(
                                                text = "${book.hadithCount.toLocaleString()} حديثاً • ${book.pages.size} صفحات" +
                                                    if (bookRead > 0) " • مقروء $bookRead" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (bookRead > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (book.hadithCount > 0 && bookRead > 0) {
                                                val ratio = (bookRead.toFloat() / book.hadithCount.toFloat()).coerceIn(0f, 1f)
                                                LinearProgressIndicator(
                                                    progress = { ratio },
                                                    modifier = Modifier.fillMaxWidth().height(4.dp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    trackColor = extColors.surfaceContainer
                                                )
                                            }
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
                }
            } else {
                when {
                    viewModel.isLoadingHadiths -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            items(4, key = { "book_skel_$it" }, contentType = { "skeleton" }) {
                                MishkatSkeletonCard()
                            }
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
                        val totalInBook = selectedBook?.hadithCount ?: hadiths.size
                        val displayedHadiths = remember(hadiths, readStates, unreadOnly) {
                            if (!unreadOnly) hadiths else hadiths.filter { !readStates.containsKey(it.uniqueId) }
                        }
                        val siblings = remember(displayedHadiths, colName) { displayedHadiths.map { it to colName } }
                        val ratio = bookClampedProgress.fraction
                        val pct = bookClampedProgress.percentage
                        val entranceTracker = rememberStaggeredEntranceTracker(
                            scopeKey = "${collection?.id}_${selectedBook?.key}_${viewModel.currentPageIndex}_$unreadOnly"
                        )
                        val bookListState = rememberLazyListState()
                        val displayedIds = remember(displayedHadiths) { displayedHadiths.map { it.uniqueId } }
                        val resumeTarget = remember(currentBookBookmark, displayedIds, readStates) {
                            resolveResumeTarget(currentBookBookmark, displayedIds, readStates.keys)
                        }

                        // Save per-book reading position automatically on debounced scroll stop (never marks hadith as read!)
                        LaunchedEffect(bookListState, bookScopeKey, displayedIds) {
                            if (bookScopeKey.isBlank() || displayedIds.isEmpty()) return@LaunchedEffect
                            snapshotFlow { bookListState.firstVisibleItemIndex }
                                .distinctUntilChanged()
                                .debounce(450L)
                                .collect { firstVisible ->
                                    val hadithIdx = (firstVisible - 1).coerceIn(0, displayedIds.lastIndex)
                                    if (firstVisible > 0) {
                                        viewModel.saveBookBookmark(
                                            scopeKey = bookScopeKey,
                                            scopeType = "book",
                                            lastHadithId = displayedIds[hadithIdx],
                                            lastIndex = hadithIdx
                                        )
                                    }
                                }
                        }

                        // Auto-clear 1-second highlight pulse after resuming
                        LaunchedEffect(highlightedHadithUid) {
                            if (highlightedHadithUid != null) {
                                delay(1150L)
                                highlightedHadithUid = null
                            }
                        }

                        LazyColumn(
                            state = bookListState,
                            modifier = Modifier.fillMaxSize().testTag("book_hadiths_list"),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            item(key = "book_progress_card", contentType = "progress") {
                                Surface(
                                    color = extColors.surfaceContainerLow,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, extColors.cardBorder),
                                    modifier = Modifier.fillMaxWidth().testTag("book_read_progress_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "تقدم القراءة في الكتاب: ${bookClampedProgress.safeReadCount} / ${bookClampedProgress.totalCount} ($pct%)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            FilterChip(
                                                selected = unreadOnly,
                                                onClick = { unreadOnly = !unreadOnly },
                                                label = { Text("غير المقروء") },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp).testTag("book_unread_filter_chip")
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { ratio },
                                            modifier = Modifier.fillMaxWidth().height(6.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = extColors.surfaceContainer
                                        )
                                        if (displayedHadiths.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = when {
                                                        resumeTarget.isCompleted && bookClampedProgress.isCompleted -> "اكتملت قراءة الكتاب"
                                                        lastReadInBook != null -> "آخر قراءة: ${formatArabicDateTime(lastReadInBook.lastReadAt)}"
                                                        currentBookBookmark != null -> "آخر موضع محفوظ: الحديث ${resumeTarget.targetIndex + 1}"
                                                        else -> "لم تبدأ القراءة في هذا الكتاب بعد"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(
                                                    onClick = {
                                                        val targetIdx = if (resumeTarget.isCompleted && bookClampedProgress.isCompleted) {
                                                            0
                                                        } else {
                                                            resumeTarget.targetIndex.coerceIn(0, displayedHadiths.lastIndex)
                                                        }
                                                        val targetHadith = displayedHadiths[targetIdx]
                                                        if (bookScopeKey.isNotBlank()) {
                                                            viewModel.saveBookBookmark(
                                                                scopeKey = bookScopeKey,
                                                                scopeType = "book",
                                                                lastHadithId = targetHadith.uniqueId,
                                                                lastIndex = targetIdx
                                                            )
                                                        }
                                                        highlightedHadithUid = targetHadith.uniqueId
                                                        coroutineScope.launch {
                                                            bookListState.animateScrollToItem(targetIdx + 1)
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("book_resume_button")
                                                ) {
                                                    Text(
                                                        when {
                                                            resumeTarget.isCompleted && bookClampedProgress.isCompleted -> "البدء من جديد"
                                                            resumeTarget.isFirstTime && currentBookBookmark == null -> "ابدأ القراءة"
                                                            else -> "متابعة من آخر قراءة"
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (displayedHadiths.isEmpty()) {
                                item(key = "book_empty", contentType = "empty") {
                                    MishkatEmptyState(
                                        icon = Icons.Rounded.OfflinePin,
                                        title = "أتممت قراءة أحاديث هذه الصفحة",
                                        subtitle = "انتقل للصفحة التالية أو ألغِ تصفية «غير المقروء».",
                                        actionLabel = "إظهار الكل",
                                        onAction = { unreadOnly = false }
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    displayedHadiths,
                                    key = { _, h -> h.uniqueId },
                                    contentType = { _, _ -> "hadith_card" }
                                ) { idx, h ->
                                    val isHighlighted = highlightedHadithUid == h.uniqueId
                                    val highlightBg by animateColorAsState(
                                        targetValue = if (isHighlighted) {
                                            androidx.compose.ui.graphics.Color(0x33F59E0B)
                                        } else {
                                            androidx.compose.ui.graphics.Color.Transparent
                                        },
                                        animationSpec = tween(if (reducedMotion) 0 else 200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                        label = "resume_highlight_bg"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .then(if (reducedMotion) Modifier else Modifier.animateItem())
                                            .background(highlightBg, RoundedCornerShape(18.dp))
                                            .padding(if (isHighlighted) 3.dp else 0.dp)
                                            .staggeredEntrance(
                                                key = h.uniqueId,
                                                index = idx,
                                                tracker = entranceTracker,
                                                reducedMotion = reducedMotion
                                            )
                                    ) {
                                        HadithCard(
                                            hadith = h,
                                            collectionName = colName,
                                            viewModel = viewModel,
                                            onOpenDetail = {
                                                if (bookScopeKey.isNotBlank()) {
                                                    viewModel.saveBookBookmark(
                                                        scopeKey = bookScopeKey,
                                                        scopeType = "book",
                                                        lastHadithId = h.uniqueId,
                                                        lastIndex = idx
                                                    )
                                                }
                                                viewModel.openHadithDetail(
                                                    hadith = h,
                                                    collectionName = colName,
                                                    siblings = siblings,
                                                    sourceLabel = selectedBook?.displayName
                                                )
                                            }
                                        )
                                    }
                                }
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
