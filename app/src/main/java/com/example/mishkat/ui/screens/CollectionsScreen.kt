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
import androidx.compose.runtime.collectAsState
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
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun CollectionsScreen(viewModel: MainViewModel) {
    val manifest = viewModel.manifest
    val prefs = viewModel.prefsFlow.collectAsState().value
    val planStats = viewModel.readingPlanFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("collections_screen")
    ) {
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

        when {
            viewModel.isLoadingManifest -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(6) { MishkatSkeletonCard() }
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
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("collections_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    // Qudsi Hadiths Featured Shortcut Card
                    item {
                        MishkatCard(
                            onClick = { viewModel.openQudsiScreen() },
                            reduceMotion = prefs.reduceMotion,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            borderColor = extColors.cardBorder,
                            cornerRadius = 18.dp,
                            modifier = Modifier.testTag("open_qudsi_shortcut")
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "الأحاديث القدسية",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "تصفح جميع الأحاديث القدسية من المكتبة الكاملة",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                    contentDescription = "فتح",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Narrators Index Featured Shortcut Card
                    item {
                        MishkatCard(
                            onClick = { viewModel.openNarratorsScreen() },
                            reduceMotion = prefs.reduceMotion,
                            containerColor = extColors.surfaceContainerLow,
                            borderColor = extColors.cardBorder,
                            cornerRadius = 18.dp,
                            modifier = Modifier.testTag("open_narrators_shortcut")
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_library),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "فهرس الرواة والصحابة",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "تصفّح الأحاديث مرتّبة بحسب الصحابي أو الراوي",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                    contentDescription = "فتح",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    items(collections, key = { it.id }) { col ->
                        val isPrimaryTwo = col.id == "bukhari" || col.id == "muslim"
                        val readInCol = planStats.collectionReadUids[col.id]?.size ?: 0
                        CollectionRowCard(
                            collection = col,
                            readCount = readInCol,
                            highlighted = isPrimaryTwo,
                            reduceMotion = prefs.reduceMotion,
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
    highlighted: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(
        onClick = onClick,
        reduceMotion = reduceMotion,
        cornerRadius = 18.dp,
        modifier = Modifier.testTag("collection_row_${collection.id}")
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
                        val ratio = (readCount.toFloat() / collection.hadithCount.toFloat()).coerceIn(0f, 1f)
                        val pct = (ratio * 100f).toInt().coerceAtLeast(if (readCount > 0) 1 else 0)
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = extColors.surfaceContainer
                        )
                        Text(
                            text = "قرأت $readCount من ${collection.hadithCount.toLocaleString()} ($pct%)",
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
