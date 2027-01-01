package com.example.mishkat.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.model.CollectionItem
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.data.local.userdb.computeClampedProgress
import com.example.mishkat.data.local.userdb.computeScopedReadProgress
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun CollectionsScreen(
    viewModel: MainViewModel,
    embedded: Boolean = false,
    headerContent: (@Composable () -> Unit)? = null
) {
    val manifest = viewModel.manifest
    val prefs = viewModel.prefsFlow.collectAsState().value
    val planStats = viewModel.readingPlanFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val validByCol = viewModel.validUidsByCollectionFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (embedded) Modifier else Modifier.padding(horizontal = 16.dp))
            .testTag("collections_screen")
    ) {
        if (!embedded) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "المصنفات الحديثية",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الكتب المعتمدة متاحة كاملة دون إنترنت (${manifest?.collections?.size ?: 18} مصنفاً)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_library),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        when {
            viewModel.isLoadingManifest -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(6, key = { "col_skel_$it" }, contentType = { "skeleton" }) {
                        MishkatSkeletonCard()
                    }
                }
            }
            viewModel.manifestError != null -> {
                MishkatEmptyState(
                    icon = Icons.Rounded.CloudOff,
                    title = "تعذّر تحميل المصنفات",
                    subtitle = viewModel.manifestError!!,
                    actionLabel = "إعادة المحاولة",
                    onAction = { viewModel.loadManifest() }
                )
            }
            else -> {
                val collections = manifest?.collections.orEmpty()
                val colListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val spotlightCtrl = com.example.mishkat.ui.components.spotlight.LocalSpotlightController.current
                val spKey = spotlightCtrl?.currentStep?.key
                val spToken = spotlightCtrl?.scrollRequestToken ?: 0
                val hasHeader = headerContent != null
                val headerOffset = if (hasHeader) 1 else 0
                val reducedMotion = com.example.mishkat.ui.components.LocalReducedMotion.current || prefs.reduceMotion
                LaunchedEffect(spKey, spToken, hasHeader, collections.size) {
                    val totalItems = colListState.layoutInfo.totalItemsCount
                    if (totalItems <= 0) return@LaunchedEffect
                    val targetIdx = when (spKey) {
                        SpotlightKeys.ENC_STATS -> 0
                        SpotlightKeys.ENC_QUDSI_NARRATORS -> headerOffset.coerceIn(0, totalItems - 1)
                        SpotlightKeys.ENC_FIRST_COLLECTION -> (headerOffset + 1).coerceIn(0, totalItems - 1)
                        else -> null
                    }
                    if (targetIdx != null) {
                        if (reducedMotion) {
                            colListState.scrollToItem(targetIdx)
                        } else {
                            colListState.animateScrollToItem(targetIdx)
                        }
                        withFrameNanos { }
                        withFrameNanos { }
                        kotlinx.coroutines.delay(40L)
                        withFrameNanos { }
                    }
                }
                LazyColumn(
                    state = colListState,
                    modifier = Modifier.fillMaxSize().testTag("collections_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = if (spotlightCtrl?.isActive == true) 180.dp else 24.dp)
                ) {
                    if (headerContent != null) {
                        item(key = "collections_header", contentType = "header") {
                            headerContent()
                        }
                    }
                    // Compact Encyclopedia Special Sections Row (Qudsi + Narrators)
                    item(key = "collections_shortcuts", contentType = "shortcuts") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .spotlightTarget(SpotlightKeys.ENC_QUDSI_NARRATORS, 18f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MishkatCard(
                                onClick = { viewModel.openQudsiScreen() },
                                reduceMotion = prefs.reduceMotion,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                borderColor = extColors.cardBorder,
                                cornerRadius = 16.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_qudsi_shortcut")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "القدسية",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "الأحاديث القدسية",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            MishkatCard(
                                onClick = { viewModel.openNarratorsScreen() },
                                reduceMotion = prefs.reduceMotion,
                                containerColor = extColors.surfaceContainerLow,
                                borderColor = extColors.cardBorder,
                                cornerRadius = 16.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_narrators_shortcut")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lucide_library),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "الرواة",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "فهرس الصحابة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(collections, key = { it.id }, contentType = { "collection_row" }) { col ->
                        val isFirst = collections.firstOrNull()?.id == col.id
                        val isPrimaryTwo = col.id == "bukhari" || col.id == "muslim"
                        val allUserReadUids = remember(col.id, readStates, planStats) {
                            buildSet {
                                addAll(readStates.keys)
                                planStats.collectionReadUids[col.id]?.forEach { add(it) }
                            }
                        }
                        val validColUids = validByCol[col.id]
                        val clamped = if (!validColUids.isNullOrEmpty()) {
                            computeScopedReadProgress(
                                userReadUids = allUserReadUids,
                                validScopeHadithIds = validColUids,
                                displayTotalOverride = col.hadithCount.takeIf { it > 0 } ?: validColUids.size
                            )
                        } else {
                            // Fallback before catalog finishes loading: strictly unique & clamped to collection total
                            val uniqueForCol = buildSet {
                                planStats.collectionReadUids[col.id]?.forEach { if (it.isNotBlank()) add(it) }
                                readStates.values.forEach { if (it.collectionId == col.id) add(it.hadithUid) }
                            }.size
                            computeClampedProgress(uniqueForCol, col.hadithCount)
                        }
                        CollectionRowCard(
                            collection = col,
                            readCount = clamped.safeReadCount,
                            clampedPercentage = clamped.percentage,
                            highlighted = isPrimaryTwo,
                            reduceMotion = prefs.reduceMotion,
                            modifier = if (isFirst) Modifier.spotlightTarget(SpotlightKeys.ENC_FIRST_COLLECTION, 18f) else Modifier,
                            onClick = { viewModel.openCollection(col) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionRowCard(
    collection: CollectionItem,
    readCount: Int,
    clampedPercentage: Int,
    highlighted: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(
        onClick = onClick,
        reduceMotion = reduceMotion,
        cornerRadius = 18.dp,
        modifier = modifier.testTag("collection_row_${collection.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else extColors.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = if (highlighted) null else BorderStroke(1.dp, extColors.cardBorder),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_book_open),
                            contentDescription = null,
                            tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = collection.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else extColors.surfaceContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${collection.hadithCount.toLocaleString()} نصاً",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = collectionSubtitle(collection),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (collection.hadithCount > 0 && readCount > 0) {
                        val safeRead = readCount.coerceIn(0, collection.hadithCount)
                        val ratio = (safeRead.toFloat() / collection.hadithCount.toFloat()).coerceIn(0f, 1f)
                        val pct = clampedPercentage.coerceIn(0, 100)
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = extColors.surfaceContainer
                        )
                        Text(
                            text = "قرأت $safeRead من ${collection.hadithCount.toLocaleString()} ($pct%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                contentDescription = "تصفح",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun collectionSubtitle(c: CollectionItem): String {
    val books = "${c.bookCount} كتاباً / باباً"
    val desc = when (c.id) {
        "bukhari" -> "الجامع المسند الصحيح المختصر"
        "muslim" -> "المسند الصحيح المختصر بنقل العدل"
        "abudawud" -> "مختص بأحاديث الأحكام والفقه"
        "tirmidhi" -> "الجامع الكبير مع بيان درجات الأحاديث"
        "nasai" -> "المجتبى من السنن"
        "ibnmajah" -> "سنن الإمام ابن ماجه"
        "malik" -> "أول مصنف جامع في الحديث والفقه"
        "ahmad" -> "مسند الإمام أحمد بن حنبل"
        "darimi" -> "السنن المسند المرفوع والموقوف"
        "nawawi40" -> "متون جوامع الكلم في أربعين حديثاً"
        "qudsi40" -> "الأحاديث القدسية المختارة"
        "hisn" -> "أذكار وأدعية من الكتاب والسنة"
        else -> "مصنف حديثي متاح كاملاً دون إنترنت"
    }
    return "$desc — $books"
}
