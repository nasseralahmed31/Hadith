// Native build verification after verticalScroll import fix.
package com.nasser.mishkat

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.nasser.mishkat.data.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Locale

private fun stitchNormalize(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace(Regex("[إأآٱ]"), "ا")
        .replace("ى", "ي").replace("ؤ", "و").replace("ئ", "ي")
        .replace(Regex("[،؛,.!?؟]"), " ").replace(Regex("\\s+"), " ").trim()

@Composable
private fun StitchPill(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceContainerLow,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            color = if (selected) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun StitchOutlineCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
fun StitchLibraryScreen(
    manifest: DatasetManifest?,
    collection: CollectionIndex?,
    book: BookIndex?,
    rows: List<Hadith>,
    pageIndex: Int,
    pageCount: Int,
    openCollection: (String) -> Unit,
    openBook: (BookIndex) -> Unit,
    openHadith: (Hadith) -> Unit,
    download: (List<String>, List<String>, String) -> Unit,
    onPage: (Int) -> Unit,
    onChapter: (ChapterIndex) -> Unit
) {
    when {
        book != null -> LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StitchOutlineCard {
                    Text(book.name_ar, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${book.hadith_count} حديثاً",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { download(book.pages, book.page_sha256, "book:" + book.key) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("تنزيل الكتاب للعمل دون اتصال") }
                }
            }
            if (book.chapters.isNotEmpty()) {
                item { MishkatSectionTitle("أبواب الكتاب") }
                items(book.chapters) { chapter ->
                    StitchOutlineCard(Modifier.clickable { onChapter(chapter) }) {
                        Text(chapter.name_ar, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("${chapter.hadith_count} حديثاً", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { download(chapter.pages, chapter.page_sha256, "chapter:" + book.key + ":" + chapter.key) }) {
                            Text("تنزيل الباب")
                        }
                    }
                }
            }
            item { MishkatSectionTitle("أحاديث الكتاب") }
            items(rows) { hadith ->
                StitchOutlineCard(Modifier.clickable { openHadith(hadith) }) {
                    Text("حديث ${hadith.hadith_number.ifBlank { hadith.id }}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(7.dp))
                    Text(hadith.matn_ar.ifBlank { hadith.text_ar }, style = MaterialTheme.typography.bodyLarge, maxLines = 4)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(enabled = pageIndex > 0, onClick = { onPage(pageIndex - 1) }) { Text("السابق") }
                    Text("صفحة ${pageIndex + 1} من $pageCount", modifier = Modifier.align(Alignment.CenterVertically), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(enabled = pageIndex < pageCount - 1, onClick = { onPage(pageIndex + 1) }) { Text("التالي") }
                }
            }
        }

        collection != null -> {
            var selectedBooks by remember(collection.id) { mutableStateOf(setOf<String>()) }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    StitchOutlineCard {
                        Text(collection.name_ar, style = MaterialTheme.typography.headlineMedium)
                        Text("${collection.hadith_count} حديثاً • ${collection.books.size} كتاباً", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { download(collection.books.flatMap { it.pages }, collection.books.flatMap { it.page_sha256 }, "collection:" + collection.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تنزيل المصنف كاملاً") }
                        OutlinedButton(
                            enabled = selectedBooks.isNotEmpty(),
                            onClick = {
                                val chosen = collection.books.filter { selectedBooks.contains(it.key) }
                                download(chosen.flatMap { it.pages }, chosen.flatMap { it.page_sha256 }, "selected-books:" + collection.id)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تنزيل الكتب المحددة (${selectedBooks.size})") }
                    }
                }
                items(collection.books) { item ->
                    StitchOutlineCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedBooks.contains(item.key),
                                onCheckedChange = { checked ->
                                    selectedBooks = if (checked) selectedBooks + item.key else selectedBooks - item.key
                                }
                            )
                            Column(Modifier.weight(1f).clickable { openBook(item) }) {
                                Text(item.name_ar, style = MaterialTheme.typography.titleMedium)
                                Text("${item.hadith_count} حديثاً", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { openBook(item) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "فتح الكتاب")
                            }
                        }
                    }
                }
            }
        }

        else -> LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MishkatPageHeader(
                    "المصنفات الحديثية",
                    "الكتب المعتمدة وبياناتها من الفهرس الأصلي",
                    Modifier.padding(horizontal = 0.dp)
                )
                Text(
                    "${manifest?.total_hadiths ?: 0} حديثاً • ${manifest?.collections?.size ?: 0} مصنفاً",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(manifest?.collections ?: emptyList()) { item ->
                StitchOutlineCard(Modifier.clickable { openCollection(item.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text("ك", modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name_ar, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("${item.hadith_count} حديثاً • ${item.book_count} كتاباً", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "فتح المصنف", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun StitchSearchScreen(
    q: String,
    setQ: (String) -> Unit,
    manifest: DatasetManifest?,
    collection: String,
    setCollection: (String) -> Unit,
    grade: String,
    setGrade: (String) -> Unit,
    results: List<SearchRecord>,
    setResults: (List<SearchRecord>) -> Unit,
    repo: HadithRepository,
    onOpen: (Hadith) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mishkat_native", Context.MODE_PRIVATE) }
    var history by remember { mutableStateOf(prefs.getStringSet("search_history", emptySet())?.toList() ?: emptyList()) }
    var chapterQuery by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var filterExpanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<SearchRecord?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("البحث في الأحاديث", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                Text("${results.size} نتيجة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = q,
                onValueChange = setQ,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("ابحث في المتن أو الإسناد أو الراوي") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = {
                    if (q.isNotEmpty()) IconButton(onClick = { setQ("") }) {
                        Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                    }
                },
                shape = CircleShape,
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StitchPill("تصفية", selected = true) { filterExpanded = !filterExpanded }
                StitchPill(if (collection == "all") "المصنف: الكل" else manifest?.collections?.find { it.id == collection }?.name_ar ?: "المصنف")
                StitchPill("الدرجة: $grade")
                StitchPill("الكتاب والباب")
            }
            if (filterExpanded) {
                StitchOutlineCard {
                    Text("تصفية النتائج", style = MaterialTheme.typography.titleMedium)
                    var cExpanded by remember { mutableStateOf(false) }
                    var gExpanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { cExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (collection == "all") "كل المصنفات" else manifest?.collections?.find { it.id == collection }?.name_ar ?: "اختر المصنف")
                        }
                        DropdownMenu(expanded = cExpanded, onDismissRequest = { cExpanded = false }) {
                            DropdownMenuItem(text = { Text("كل المصنفات") }, onClick = { setCollection("all"); cExpanded = false })
                            manifest?.collections?.forEach { item ->
                                DropdownMenuItem(text = { Text(item.name_ar) }, onClick = { setCollection(item.id); cExpanded = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { gExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("درجة الحديث: $grade") }
                        DropdownMenu(expanded = gExpanded, onDismissRequest = { gExpanded = false }) {
                            listOf("all", "صحيح", "حسن", "ضعيف").forEach { value ->
                                DropdownMenuItem(text = { Text(if (value == "all") "كل الدرجات" else value) }, onClick = { setGrade(value); gExpanded = false })
                            }
                        }
                    }
                    OutlinedTextField(chapterQuery, { chapterQuery = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم الكتاب أو الباب") })
                }
            }
        }
        if (history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("عمليات بحث سابقة", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { history = emptyList(); prefs.edit().remove("search_history").apply() }) { Text("مسح السجل") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    history.take(8).forEach { term -> StitchPill(term) { setQ(term) } }
                }
            }
        }
        item {
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val collections = if (collection == "all") manifest?.collections ?: emptyList()
                            else manifest?.collections?.filter { it.id == collection } ?: emptyList()
                            val all = collections.flatMap { repo.searchIndex(it.id).records }
                            val term = stitchNormalize(q)
                            val chapter = stitchNormalize(chapterQuery)
                            val found = all.filter { row ->
                                stitchNormalize(listOf(row.text_ar, row.matn_ar, row.isnad_ar, row.narrator, row.reference, row.book_name_ar, row.collection_name_ar).joinToString(" ")).contains(term) &&
                                    (grade == "all" || stitchNormalize(row.grade_ar + " " + row.source_grade).contains(stitchNormalize(grade))) &&
                                    (chapter.isBlank() || stitchNormalize(row.book_name_ar + " " + row.chapter_name_ar + " " + row.chapter_number).contains(chapter))
                            }
                            setResults(found.sortedByDescending { row ->
                                if (stitchNormalize(row.matn_ar.ifBlank { row.text_ar }).contains(term)) 3
                                else if (stitchNormalize(row.narrator).contains(term)) 2 else 1
                            }.take(500))
                            history = (listOf(q) + history).distinct().take(12)
                            prefs.edit().putStringSet("search_history", history.toSet()).apply()
                        } catch (_: Exception) {
                            setResults(emptyList())
                        }
                        busy = false
                    }
                },
                enabled = q.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text(if (busy) "جارٍ البحث..." else "بحث") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            MishkatSectionTitle("نتائج البحث")
        }
        if (results.isEmpty() && q.isNotBlank() && !busy) {
            item {
                StitchOutlineCard {
                    Text("لم نعثر على نتائج مطابقة", style = MaterialTheme.typography.titleMedium)
                    Text("جرّب كلمة أخرى أو أزل بعض الفلاتر.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(results) { row ->
            StitchOutlineCard(Modifier.clickable { selected = row }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${row.collection_name_ar} • حديث ${row.hadith_number}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    if (row.grade_ar.isNotBlank() || row.source_grade.isNotBlank()) StitchPill(row.grade_ar.ifBlank { row.source_grade })
                }
                Spacer(Modifier.height(9.dp))
                if (row.narrator.isNotBlank()) Text(row.narrator, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(7.dp))
                MishkatMatnSurface {
                    Text(row.matn_ar.ifBlank { row.text_ar }, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(8.dp))
                Text(row.book_name_ar, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    selected?.let { row ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(row.collection_name_ar + " • " + row.book_name_ar) },
            text = { Text(row.matn_ar.ifBlank { row.text_ar }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching {
                            val index = repo.collection(row.collection_id)
                            val selectedBook = index.books.find { it.key == row.book_key }
                            val hadith = selectedBook?.pages?.flatMap { repo.page(it) }?.find { it.id == row.id }
                                ?.copy(collection_id = index.id, collection_name_ar = index.name_ar, book_key = selectedBook.key, book_name_ar = selectedBook.name_ar)
                            if (hadith != null) onOpen(hadith)
                        }
                        selected = null
                    }
                }) { Text("قراءة الحديث") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("إغلاق") } }
        )
    }
}

@Composable
fun StitchHadithDetail(
    h: Hadith,
    font: Float,
    line: Float,
    family: String,
    onSave: (Hadith) -> Unit,
    onDownload: (Hadith) -> Unit,
    onCopy: (Hadith) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCompare: (Hadith) -> Unit,
    onReview: (Hadith) -> Unit,
    onNote: (Hadith) -> Unit,
    onHighlight: (Hadith) -> Unit,
    onTag: (Hadith) -> Unit,
    onGroup: (Hadith) -> Unit,
    onShare: (Hadith) -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(h.collection_name_ar, style = MaterialTheme.typography.titleLarge)
                Text(
                    h.book_name_ar + " • حديث " + h.hadith_number,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onSave(h) }) { Icon(Icons.Default.Bookmark, contentDescription = "حفظ الحديث") }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (h.narrator.isNotBlank()) Text(h.narrator, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (h.isnad_ar.isNotBlank()) {
                StitchOutlineCard {
                    Text("الإسناد", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text(h.isnad_ar, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            StitchOutlineCard {
                Text("نص الحديث", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
                MishkatMatnSurface {
                    Text(
                        h.matn_ar.ifBlank { h.text_ar },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = font.sp,
                            lineHeight = (font * line).sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            StitchOutlineCard {
                Text("التخريج والدرجة", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("الدرجة: " + h.grade_ar.ifBlank { h.source_grade.ifBlank { "غير متوفرة في المصدر" } })
                Text("المرجع: " + h.reference.ifBlank { h.source_reference.ifBlank { "غير متوفر" } }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPrevious, modifier = Modifier.weight(1f)) { Text("الحديث السابق") }
                Button(onClick = onNext, modifier = Modifier.weight(1f)) { Text("الحديث التالي") }
            }
            StitchOutlineCard {
                Text("إجراءات الحديث", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = { onCopy(h) }) { Icon(Icons.Default.ContentCopy, contentDescription = "نسخ") }
                    IconButton(onClick = { onShare(h) }) { Icon(Icons.Default.Share, contentDescription = "مشاركة") }
                    IconButton(onClick = { onSave(h) }) { Icon(Icons.Default.Bookmark, contentDescription = "حفظ") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { onReview(h) }) { Text("مراجعة") }
                    TextButton(onClick = { onCompare(h) }) { Text("مقارنة الروايات") }
                    TextButton(onClick = { onDownload(h) }) { Text("حفظ دون اتصال") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { onNote(h) }) { Text("ملاحظة") }
                    TextButton(onClick = { onHighlight(h) }) { Text("تظليل") }
                    TextButton(onClick = { onTag(h) }) { Text("وسم") }
                    TextButton(onClick = { onGroup(h) }) { Text("مجموعة") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun StitchSavedScreen(items: JSONArray, remove: (String, String) -> Unit) {
    val saved = remember(items.toString()) { (0 until items.length()).mapNotNull { items.optJSONObject(it) } }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { MishkatPageHeader("مكتبتي والمفضلة", "${saved.size} حديثاً محفوظاً على جهازك") }
        if (saved.isEmpty()) {
            item {
                StitchOutlineCard {
                    Text("لا توجد أحاديث محفوظة", style = MaterialTheme.typography.titleMedium)
                    Text("احفظ الأحاديث التي ترغب في الرجوع إليها لتظهر هنا.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(saved) { item ->
            StitchOutlineCard {
                Text(item.optString("collection_name_ar") + " • حديث " + item.optString("hadith_number"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                MishkatMatnSurface {
                    Text(item.optString("text"), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { remove("saved", item.optString("id")) }) {
                        Icon(Icons.Default.BookmarkBorder, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("إزالة من المحفوظات")
                    }
                }
            }
        }
    }
}

@Composable
fun StitchSettingsScreen(
    fontSize: Float,
    setFont: (Float) -> Unit,
    line: Float,
    setLine: (Float) -> Unit,
    font: String,
    setFontName: (String) -> Unit,
    user: org.json.JSONObject,
    setBackup: (String) -> Unit,
    doImport: () -> Unit,
    themeMode: String,
    setThemeMode: (String) -> Unit,
    nightStart: String,
    setNightStart: (String) -> Unit,
    nightEnd: String,
    setNightEnd: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { MishkatPageHeader("الإعدادات", "خصص تجربة القراءة والمظهر في مِشكاة") }
        item {
            StitchOutlineCard {
                Text("المظهر والوضع الليلي", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                listOf("system" to "حسب الجهاز", "scheduled" to "مجدول", "light" to "فاتح", "dark" to "داكن").forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().clickable { setThemeMode(key) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = themeMode == key, onClick = { setThemeMode(key) })
                        Text(label)
                    }
                }
                if (themeMode == "scheduled") {
                    OutlinedTextField(nightStart, setNightStart, modifier = Modifier.fillMaxWidth(), label = { Text("بداية الوضع الليلي") })
                    OutlinedTextField(nightEnd, setNightEnd, modifier = Modifier.fillMaxWidth(), label = { Text("نهاية الوضع الليلي") })
                }
            }
        }
        item {
            StitchOutlineCard {
                Text("حجم خط الأحاديث والقراءة", style = MaterialTheme.typography.titleMedium)
                Text("${fontSize.toInt()} px", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(value = fontSize, onValueChange = setFont, valueRange = 16f..36f, steps = 19)
                Text("تباعد الأسطر: ${String.format(Locale.US, "%.1f", line)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(value = line, onValueChange = setLine, valueRange = 1.3f..2.6f)
                Text("عائلة الخط", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StitchPill("سيريف", selected = font == "serif") { setFontName("serif") }
                    StitchPill("واضح", selected = font == "sans") { setFontName("sans") }
                }
            }
        }
        item {
            StitchOutlineCard {
                Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { setBackup(org.json.JSONObject().put("version", 4).put("user", user).toString()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("تصدير نسخة احتياطية")
                }
                OutlinedButton(onClick = doImport, modifier = Modifier.fillMaxWidth()) { Text("استيراد نسخة احتياطية") }
            }
        }
        item {
            StitchOutlineCard {
                Text("معلومات التطبيق", style = MaterialTheme.typography.titleMedium)
                Text("مِشكاة • مكتبة حديثية رقمية", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("المصدر: Jaguar16/open-hadith-data v1.1.0", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}


@Composable
fun StitchEncyclopediaScreen(onTopicSelected: (String) -> Unit) {
    val topics = listOf(
        "العقيدة والإيمان" to listOf("الإيمان بالله", "التوحيد", "الإيمان بالملائكة", "الإيمان باليوم الآخر"),
        "الأخلاق والآداب" to listOf("بر الوالدين وصلة الرحم", "الصدق والأمانة", "حسن الخلق", "التواضع ولين الجانب"),
        "الطهارة والصلاة" to listOf("الطهارة", "الوضوء", "الصلاة", "الخشوع في الصلاة"),
        "المعاملات والبيوع" to listOf("البيع والشراء", "الأمانة في المعاملات", "الربا", "الحقوق المالية")
    )
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { MishkatPageHeader("الموسوعة الحديثية", "تصفح الأحاديث حسب الموضوعات، بالبحث في نصوص المصدر") }
        items(topics) { (title, children) ->
            StitchOutlineCard {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                children.forEach { child ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onTopicSelected(child) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(child, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بحث في الموضوع", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (child != children.last()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        item {
            Text(
                "تُستخدم الموضوعات كعبارات بحث في فهرس الأحاديث؛ لا تُعرض أعداد موضوعية غير موجودة في مصدر البيانات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StitchQudsiScreen(
    manifest: DatasetManifest?,
    repo: HadithRepository,
    onOpen: (Hadith) -> Unit
) {
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<SearchRecord>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val markers = remember {
        listOf("فيما يرويه عن ربه", "عن ربه عز وجل", "عن الله تبارك وتعالى", "قال الله تعالى", "قال الله عز وجل", "يقول الله عز وجل")
    }
    LaunchedEffect(manifest?.collections?.map { it.id }) {
        val collections = manifest?.collections ?: emptyList()
        if (collections.isNotEmpty() && records.isEmpty()) {
            busy = true
            try {
                records = collections.flatMap { repo.searchIndex(it.id).records }
                    .filter { row ->
                        val text = stitchNormalize(row.text_ar + " " + row.matn_ar + " " + row.isnad_ar)
                        markers.any { text.contains(stitchNormalize(it)) }
                    }
                    .distinctBy { it.collection_id + ":" + it.id }
            } catch (e: Exception) {
                error = e.message ?: "تعذر تحميل المرشحات"
            }
            busy = false
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MishkatPageHeader("الأحاديث القدسية", "مرشحات نصية من فهرس المصدر")
            StitchOutlineCard {
                Text(
                    "تنبيه: لا يتضمن الفهرس الحالي تصنيفاً مستقلاً موثّقاً للأحاديث القدسية؛ لذلك تعرض هذه الصفحة الروايات التي تطابق صيغاً نصية محددة، ولا تدّعي حصر جميع الأحاديث القدسية.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            Text("${records.size} رواية مرشحة", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
        items(records) { row ->
            StitchOutlineCard(Modifier.clickable {
                scope.launch {
                    runCatching {
                        val index = repo.collection(row.collection_id)
                        val selectedBook = index.books.find { it.key == row.book_key }
                        val hadith = selectedBook?.pages?.flatMap { repo.page(it) }?.find { it.id == row.id }
                            ?.copy(collection_id = index.id, collection_name_ar = index.name_ar, book_key = selectedBook.key, book_name_ar = selectedBook.name_ar)
                        if (hadith != null) onOpen(hadith)
                    }
                }
            }) {
                Text(row.collection_name_ar + " • " + row.hadith_number, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                MishkatMatnSurface {
                    Text(row.matn_ar.ifBlank { row.text_ar }, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 32.sp))
                }
            }
        }
    }
}

@Composable
fun StitchRandomScreen(
    hadith: Hadith?,
    busy: Boolean,
    onNext: () -> Unit,
    onSave: (Hadith) -> Unit,
    onCopy: (Hadith) -> Unit,
    onShare: (Hadith) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { MishkatPageHeader("حديث للتأمل", "حديث مختار من بيانات المكتبة") }
        if (hadith == null) {
            item {
                StitchOutlineCard {
                    Text(if (busy) "جارٍ اختيار الحديث..." else "اضغط للحصول على حديث")
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                    else Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("حديث عشوائي") }
                }
            }
        } else {
            item {
                StitchOutlineCard {
                    Text(hadith.collection_name_ar + " • " + hadith.book_name_ar, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    if (hadith.narrator.isNotBlank()) Text(hadith.narrator, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MishkatMatnSurface {
                        Text(
                            hadith.matn_ar.ifBlank { hadith.text_ar },
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Text("المرجع: " + hadith.reference.ifBlank { hadith.source_reference }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = { onCopy(hadith) }) { Icon(Icons.Default.ContentCopy, contentDescription = "نسخ") }
                        IconButton(onClick = { onShare(hadith) }) { Icon(Icons.Default.Share, contentDescription = "مشاركة") }
                        IconButton(onClick = { onSave(hadith) }) { Icon(Icons.Default.Bookmark, contentDescription = "حفظ") }
                    }
                }
            }
            item {
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text("حديث آخر")
                }
            }
        }
    }
}
