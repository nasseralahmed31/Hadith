package com.example.mishkat.ui.screens.userdata

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.userdb.HadithTag
import com.example.mishkat.data.local.userdb.TagMutationResult
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsScreen(viewModel: MainViewModel) {
    val tags = viewModel.userTagsFlow.collectAsState().value
    val hadithTagsMap = viewModel.hadithTagsMapFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val ext = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current

    var selectedTagIds by remember(viewModel.activeTagFilterId) {
        mutableStateOf(viewModel.activeTagFilterId?.let { setOf(it) } ?: emptySet())
    }
    var matchAllTags by remember { mutableStateOf(false) }
    var searchInTagged by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<HadithTag?>(null) }
    var deletingTag by remember { mutableStateOf<HadithTag?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val matchingUids = remember(selectedTagIds, matchAllTags, hadithTagsMap) {
        if (selectedTagIds.isEmpty()) emptyList()
        else viewModel.userDataRepo.getHadithUidsForTags(selectedTagIds, requireAll = matchAllTags)
    }

    var resolvedTaggedHadiths by remember { mutableStateOf<List<Pair<Hadith, String>>>(emptyList()) }
    var loadingHadiths by remember { mutableStateOf(false) }

    LaunchedEffect(matchingUids) {
        if (matchingUids.isEmpty()) {
            resolvedTaggedHadiths = emptyList()
            return@LaunchedEffect
        }
        loadingHadiths = true
        resolvedTaggedHadiths = viewModel.searchEngine.getHadithsByUids(matchingUids)
        loadingHadiths = false
    }

    val filteredHadiths = remember(resolvedTaggedHadiths, searchInTagged) {
        val q = ArabicNormalizer.normalize(searchInTagged.trim())
        if (q.isBlank()) resolvedTaggedHadiths
        else resolvedTaggedHadiths.filter { (h, col) ->
            ArabicNormalizer.normalize(h.fullText).contains(q) || col.contains(searchInTagged.trim(), true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tags_screen")
    ) {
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
                    onClick = { viewModel.navigateToTab("saved") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "رجوع")
                }
                Column {
                    Text("الوسوم والتصنيفات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${tags.size} وسماً جاهزاً ومخصصاً",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    dialogError = null
                    showCreateDialog = true
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tags_create_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("وسم جديد")
            }
        }

        HorizontalDivider(color = ext.cardBorder)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item(key = "tags_chips", contentType = "chips") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        val isSelected = tag.tagId in selectedTagIds
                        UserAccentChip(
                            label = tag.name,
                            colorKey = tag.colorKey,
                            iconKey = tag.iconKey,
                            count = tag.hadithCount,
                            selected = isSelected,
                            onClick = {
                                selectedTagIds = if (isSelected) selectedTagIds - tag.tagId else selectedTagIds + tag.tagId
                            }
                        )
                    }
                }
            }

            if (selectedTagIds.size > 1) {
                item(key = "tags_match_mode", contentType = "match_mode") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (matchAllTags) "عرض الأحاديث التي تحمل جميع الوسوم" else "عرض الأحاديث التي تحمل أياً من الوسوم",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { matchAllTags = !matchAllTags }) {
                            Text(if (matchAllTags) "أي وسم" else "الكل معاً")
                        }
                    }
                }
            }

            if (selectedTagIds.isNotEmpty()) {
                item(key = "tags_search_box", contentType = "search") {
                    OutlinedTextField(
                        value = searchInTagged,
                        onValueChange = { searchInTagged = it },
                        placeholder = { Text("ابحث داخل الأحاديث الموسومة...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (loadingHadiths) {
                    item(key = "tags_loading", contentType = "loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (filteredHadiths.isEmpty()) {
                    item(key = "tags_empty", contentType = "empty") {
                        MishkatEmptyState(
                            icon = Icons.AutoMirrored.Rounded.Label,
                            title = "لا توجد أحاديث مرتبطة بهذا التحديد",
                            subtitle = "افتح أي حديث وأضف الوسم من قسم الوسوم أسفل النص."
                        )
                    }
                } else {
                    items(filteredHadiths, key = { it.first.uniqueId }, contentType = { "tagged_hadith" }) { (hadith, colName) ->
                        val isRead = readStates.containsKey(hadith.uniqueId)
                        Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
                        MishkatCard(
                            onClick = {
                                viewModel.openHadithDetail(
                                    hadith = hadith,
                                    collectionName = colName,
                                    siblings = filteredHadiths,
                                    sourceLabel = "الوسوم"
                                )
                            },
                            reduceMotion = reducedMotion
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = colName + (hadith.displayNumber?.let { " · #$it" } ?: ""),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    HadithReadStateBadge(isRead = isRead, compact = true)
                                }
                                val tagHadithText = remember(hadith.uniqueId, prefs.showTashkeel) {
                                    if (prefs.showTashkeel) hadith.fullText else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)
                                }
                                Text(
                                    text = tagHadithText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readingFont),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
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
                            }
                        }
                        }
                    }
                }
            } else {
                // Manage all tags list (rename / color / icon / delete)
                item(key = "tags_manage_header", contentType = "header") {
                    Text(
                        text = "إدارة الوسوم (إعادة تسمية أو تغيير اللون والأيقونة)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(tags, key = { "manage_${it.tagId}" }, contentType = { "manage_tag" }) { tag ->
                    val accent = resolveUserAccentColors(tag.colorKey)
                    Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
                    MishkatCard(
                        onClick = { selectedTagIds = setOf(tag.tagId) },
                        reduceMotion = reducedMotion
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = accent.container,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = resolveUserIconVector(tag.iconKey),
                                        contentDescription = null,
                                        tint = accent.content,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tag.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${tag.hadithCount} حديثاً" + if (tag.isPreset) " · وسم جاهز" else " · مخصص",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    dialogError = null
                                    editingTag = tag
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل الوسم", modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { deletingTag = tag },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف الوسم",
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

    if (showCreateDialog) {
        TagEditorDialog(
            title = "إنشاء وسم جديد",
            confirmLabel = "إنشاء",
            errorMessage = dialogError,
            onConfirm = { name, color, icon ->
                when (val res = viewModel.userDataRepo.createTag(name, color, icon)) {
                    is TagMutationResult.Success -> {
                        showCreateDialog = false
                        viewModel.showMessage("تم إنشاء وسم «${res.tag.name}»")
                    }
                    is TagMutationResult.Error -> dialogError = res.messageAr
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingTag?.let { target ->
        TagEditorDialog(
            title = "تعديل وإعادة تسمية الوسم",
            confirmLabel = "حفظ",
            initialName = target.name,
            initialColorKey = target.colorKey,
            initialIconKey = target.iconKey,
            errorMessage = dialogError,
            onConfirm = { name, color, icon ->
                when (val res = viewModel.userDataRepo.updateTag(target.tagId, name, color, icon)) {
                    is TagMutationResult.Success -> {
                        editingTag = null
                        viewModel.showMessage("تم تحديث الوسم مع الحفاظ على جميع الارتباطات")
                    }
                    is TagMutationResult.Error -> dialogError = res.messageAr
                }
            },
            onDismiss = { editingTag = null }
        )
    }

    deletingTag?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            title = { Text("حذف الوسم؟", fontWeight = FontWeight.Bold) },
            text = { Text("سيُحذف الوسم «${target.name}» وتُفك روابطه بالأحاديث فقط، دون المساس بالأحاديث الأصلية أو المفضلة.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.userDataRepo.deleteTag(target.tagId)
                        selectedTagIds = selectedTagIds - target.tagId
                        deletingTag = null
                        viewModel.showMessage("تم حذف الوسم")
                    }
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deletingTag = null }) { Text("إلغاء") } }
        )
    }
}
