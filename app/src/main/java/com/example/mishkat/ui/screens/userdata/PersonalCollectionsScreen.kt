package com.example.mishkat.ui.screens.userdata

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily

@Composable
fun PersonalCollectionsScreen(viewModel: MainViewModel) {
    val collections = viewModel.personalCollectionsFlow.collectAsState().value
    val linksMap = viewModel.collectionLinksMapFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val view = LocalView.current
    val ext = LocalMishkatColors.current

    val activeColId = viewModel.activePersonalCollectionId
    val activeCollection = collections.find { it.collectionId == activeColId }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCollection by remember { mutableStateOf<PersonalCollection?>(null) }
    var deletingCollection by remember { mutableStateOf<PersonalCollection?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("personal_collections_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = {
                        if (activeCollection != null) {
                            viewModel.activePersonalCollectionId = null
                        } else {
                            viewModel.navigateToTab("saved")
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "رجوع",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeCollection?.name ?: "المجموعات الشخصية",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeCollection?.let { "${it.hadithCount} حديثاً · اسحب مطولاً أو استخدم الأسهم للترتيب" }
                            ?: "${collections.size} مجموعة · المثبتة تظهر أولاً",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (activeCollection == null) {
                FilledTonalButton(
                    onClick = {
                        dialogError = null
                        showCreateDialog = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pcol_create_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("جديدة")
                }
            }
        }

        HorizontalDivider(color = ext.cardBorder)

        if (activeCollection == null) {
            if (collections.isEmpty()) {
                MishkatEmptyState(
                    icon = Icons.Rounded.CreateNewFolder,
                    title = "لا توجد مجموعات شخصية بعد",
                    subtitle = "نظّم أحاديثك المفضلة في مجموعات خاصة مثل «أحاديث الأخلاق» أو «مراجعة الأسبوع» دون إنترنت.",
                    actionLabel = "إنشاء أول مجموعة",
                    onAction = { showCreateDialog = true }
                )
            } else {
                // Drag & drop reorderable list of collections (persisted in SQLite)
                var draggingIdx by remember { mutableStateOf<Int?>(null) }
                var dragDeltaY by remember { mutableFloatStateOf(0f) }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("pcol_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    itemsIndexed(collections, key = { _, c -> c.collectionId }) { idx, col ->
                        val accent = resolveUserAccentColors(col.colorKey)
                        val isDragging = draggingIdx == idx
                        MishkatCard(
                            onClick = {
                                viewModel.userDataRepo.incrementCollectionUsage(col.collectionId)
                                viewModel.activePersonalCollectionId = col.collectionId
                            },
                            reduceMotion = reducedMotion,
                            cornerRadius = 18.dp,
                            borderColor = if (isDragging) accent.content else if (col.isPinned) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f) else ext.cardBorder,
                            modifier = Modifier
                                .then(if (reducedMotion || isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragDeltaY else 0f
                                    scaleX = if (isDragging && !reducedMotion) 1.02f else 1f
                                    scaleY = if (isDragging && !reducedMotion) 1.02f else 1f
                                }
                                .pointerInput(collections) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            view.performSubtleLongPressHaptic()
                                            draggingIdx = idx
                                            dragDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            val from = draggingIdx
                                            if (from != null) {
                                                val steps = (dragDeltaY / 110f).toInt()
                                                val to = (from + steps).coerceIn(0, collections.lastIndex)
                                                if (to != from) {
                                                    val next = collections.map { it.collectionId }.toMutableList()
                                                    val moved = next.removeAt(from)
                                                    next.add(to, moved)
                                                    viewModel.userDataRepo.reorderPersonalCollections(next)
                                                }
                                            }
                                            draggingIdx = null
                                            dragDeltaY = 0f
                                        },
                                        onDragCancel = {
                                            draggingIdx = null
                                            dragDeltaY = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragDeltaY += amount.y
                                        }
                                    )
                                }
                                .testTag("pcol_card_${col.collectionId}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = accent.container,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = resolveUserIconVector(col.iconKey),
                                                contentDescription = null,
                                                tint = accent.content,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (col.isPinned) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PushPin,
                                                    contentDescription = "مثبتة",
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            Text(
                                                text = col.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (col.description.isNotBlank()) {
                                            Text(
                                                text = col.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${col.hadithCount} حديثاً · استخدام ${col.usageCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent.content
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ReorderArrowButtons(
                                        canMoveUp = idx > 0,
                                        canMoveDown = idx < collections.lastIndex,
                                        onMoveUp = {
                                            val next = collections.map { it.collectionId }.toMutableList()
                                            val moved = next.removeAt(idx)
                                            next.add(idx - 1, moved)
                                            viewModel.userDataRepo.reorderPersonalCollections(next)
                                        },
                                        onMoveDown = {
                                            val next = collections.map { it.collectionId }.toMutableList()
                                            val moved = next.removeAt(idx)
                                            next.add(idx + 1, moved)
                                            viewModel.userDataRepo.reorderPersonalCollections(next)
                                        }
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val pinned = viewModel.userDataRepo.togglePinCollection(col.collectionId)
                                                viewModel.showMessage(if (pinned) "تم تثبيت المجموعة أولاً" else "تم إلغاء التثبيت")
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("pcol_pin_${col.collectionId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PushPin,
                                                contentDescription = if (col.isPinned) "إلغاء التثبيت" else "تثبيت",
                                                tint = if (col.isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                dialogError = null
                                                editingCollection = col
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "تعديل",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingCollection = col },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "حذف المجموعة",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Inside a Personal Collection: load its hadiths in saved sort_order
            val links = linksMap[activeCollection.collectionId].orEmpty()
            var resolvedHadiths by remember(activeCollection.collectionId) {
                mutableStateOf<List<Pair<Hadith, String>>>(emptyList())
            }
            var loading by remember(activeCollection.collectionId) { mutableStateOf(true) }
            var missingUids by remember(activeCollection.collectionId) { mutableStateOf<List<String>>(emptyList()) }

            LaunchedEffect(activeCollection.collectionId, links) {
                loading = true
                val uids = links.map { it.hadithUid }
                val fetched = viewModel.searchEngine.getHadithsByUids(uids)
                val byUid = fetched.associateBy { it.first.uniqueId }
                resolvedHadiths = uids.mapNotNull { byUid[it] }
                missingUids = uids.filter { it !in byUid }
                loading = false
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (links.isEmpty()) {
                MishkatEmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "المجموعة فارغة",
                    subtitle = "افتح أي حديث واضغط على أيقونة «مجموعة» أسفل النص لإضافته إلى هذه المجموعة."
                )
            } else {
                val readFont = LocalReadingFontFamily.current
                var dragFromIdx by remember { mutableStateOf<Int?>(null) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("pcol_hadiths_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (missingUids.isNotEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ملاحظة: توجد ${missingUids.size} معرفات محفوظة غير موجودة في إصدار قاعدة الأحاديث الحالي، وتم الاحتفاظ بها بأمان دون حذف.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(resolvedHadiths, key = { _, pair -> pair.first.uniqueId }) { idx, (hadith, colName) ->
                        val isRead = readStates.containsKey(hadith.uniqueId)
                        val isDragging = dragFromIdx == idx
                        val displayBody = if (prefs.showTashkeel) hadith.fullText
                        else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)

                        val collectionSourceKey = SharedHadithSource.personalCollection(activeCollection.collectionId)
                        MishkatCard(
                            onClick = {
                                viewModel.openHadithDetail(
                                    hadith = hadith,
                                    collectionName = colName,
                                    siblings = resolvedHadiths,
                                    sourceLabel = activeCollection.name,
                                    sharedSourceKey = collectionSourceKey
                                )
                            },
                            reduceMotion = reducedMotion,
                            cornerRadius = 18.dp,
                            borderColor = if (isDragging) MaterialTheme.colorScheme.primary else ext.cardBorder,
                            modifier = Modifier
                                .then(if (reducedMotion || isDragging) Modifier else Modifier.animateItem())
                                .mishkatSharedHadithBounds(
                                    hadithUid = hadith.uniqueId,
                                    reducedMotion = reducedMotion,
                                    sourceKey = collectionSourceKey,
                                    cornerRadius = 18.dp
                                )
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer { translationY = if (isDragging) dragOffsetY else 0f }
                                .pointerInput(resolvedHadiths) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            view.performSubtleLongPressHaptic()
                                            dragFromIdx = idx
                                            dragOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            val from = dragFromIdx
                                            if (from != null) {
                                                val steps = (dragOffsetY / 130f).toInt()
                                                val to = (from + steps).coerceIn(0, resolvedHadiths.lastIndex)
                                                if (to != from) {
                                                    val nextUids = links.map { it.hadithUid }.toMutableList()
                                                    val movingUid = resolvedHadiths[from].first.uniqueId
                                                    val curPos = nextUids.indexOf(movingUid)
                                                    val targetUid = resolvedHadiths[to].first.uniqueId
                                                    val tgtPos = nextUids.indexOf(targetUid)
                                                    if (curPos >= 0 && tgtPos >= 0) {
                                                        nextUids.removeAt(curPos)
                                                        nextUids.add(tgtPos, movingUid)
                                                        viewModel.userDataRepo.reorderHadithsInCollection(activeCollection.collectionId, nextUids)
                                                    }
                                                }
                                            }
                                            dragFromIdx = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            dragFromIdx = null
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffsetY += amount.y
                                        }
                                    )
                                }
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
                                        text = "${idx + 1}. $colName" + (hadith.displayNumber?.let { " · #$it" } ?: ""),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    HadithReadStateBadge(isRead = isRead, compact = true)
                                }
                                Text(
                                    text = displayBody,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readFont),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                HorizontalDivider(
                                    thickness = 0.7.dp,
                                    color = ext.cardBorder.copy(alpha = 0.55f)
                                )
                                HadithActionsGrid(
                                    hadith = hadith,
                                    collectionName = colName,
                                    viewModel = viewModel
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ReorderArrowButtons(
                                        canMoveUp = idx > 0,
                                        canMoveDown = idx < resolvedHadiths.lastIndex,
                                        onMoveUp = {
                                            val nextUids = links.map { it.hadithUid }.toMutableList()
                                            val a = resolvedHadiths[idx].first.uniqueId
                                            val b = resolvedHadiths[idx - 1].first.uniqueId
                                            val ia = nextUids.indexOf(a)
                                            val ib = nextUids.indexOf(b)
                                            if (ia >= 0 && ib >= 0) {
                                                nextUids[ia] = b
                                                nextUids[ib] = a
                                                viewModel.userDataRepo.reorderHadithsInCollection(activeCollection.collectionId, nextUids)
                                            }
                                        },
                                        onMoveDown = {
                                            val nextUids = links.map { it.hadithUid }.toMutableList()
                                            val a = resolvedHadiths[idx].first.uniqueId
                                            val b = resolvedHadiths[idx + 1].first.uniqueId
                                            val ia = nextUids.indexOf(a)
                                            val ib = nextUids.indexOf(b)
                                            if (ia >= 0 && ib >= 0) {
                                                nextUids[ia] = b
                                                nextUids[ib] = a
                                                viewModel.userDataRepo.reorderHadithsInCollection(activeCollection.collectionId, nextUids)
                                            }
                                        }
                                    )
                                    TextButton(
                                        onClick = {
                                            viewModel.userDataRepo.removeHadithFromCollection(
                                                activeCollection.collectionId,
                                                hadith.uniqueId
                                            )
                                            viewModel.showMessage("أُزيل الحديث من المجموعة دون حذفه من المكتبة")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("إزالة من المجموعة", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PersonalCollectionEditorDialog(
            title = "إنشاء مجموعة شخصية جديدة",
            confirmLabel = "إنشاء",
            errorMessage = dialogError,
            onConfirm = { name, desc, icon, color ->
                when (val res = viewModel.userDataRepo.createPersonalCollection(name, desc, icon, color)) {
                    is CollectionMutationResult.Success -> {
                        showCreateDialog = false
                        viewModel.showMessage("تم إنشاء مجموعة «${res.collection.name}»")
                    }
                    is CollectionMutationResult.Error -> dialogError = res.messageAr
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingCollection?.let { target ->
        PersonalCollectionEditorDialog(
            title = "تعديل المجموعة",
            confirmLabel = "حفظ التعديلات",
            initialName = target.name,
            initialDescription = target.description,
            initialIconKey = target.iconKey,
            initialColorKey = target.colorKey,
            errorMessage = dialogError,
            onConfirm = { name, desc, icon, color ->
                when (val res = viewModel.userDataRepo.updatePersonalCollection(target.collectionId, name, desc, icon, color)) {
                    is CollectionMutationResult.Success -> {
                        editingCollection = null
                        viewModel.showMessage("تم تحديث المجموعة بنجاح")
                    }
                    is CollectionMutationResult.Error -> dialogError = res.messageAr
                }
            },
            onDismiss = { editingCollection = null }
        )
    }

    deletingCollection?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCollection = null },
            title = { Text("حذف المجموعة الشخصية؟", fontWeight = FontWeight.Bold) },
            text = {
                Text("سيُحذف فقط غلاف مجموعة «${target.name}» وارتباطاتها. لن تُحذف الأحاديث الأصلية أو المفضلة أو الوسوم أو سجل القراءة.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.userDataRepo.deletePersonalCollection(target.collectionId)
                        if (viewModel.activePersonalCollectionId == target.collectionId) {
                            viewModel.activePersonalCollectionId = null
                        }
                        deletingCollection = null
                        viewModel.showMessage("تم حذف المجموعة بأمان")
                    }
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCollection = null }) { Text("إلغاء") }
            }
        )
    }
}
