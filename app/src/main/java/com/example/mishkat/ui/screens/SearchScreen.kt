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
fun SearchScreen(viewModel: MainViewModel) {
    val results = viewModel.searchResults
    val suggestion = viewModel.spellingSuggestion
    val isSearching = viewModel.isSearching

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "محرك البحث الحديثي الذكي",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "بحث شامل في 46,891 حديثاً بالتطابق النصي والمعنوي والموضوعي",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.outline
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Search Input Field
        OutlinedTextField(
            value = viewModel.searchQuery,
            onValueChange = { viewModel.onSearchQueryChanged(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("ابحث بنص الحديث، الراوي، أو المعنى (مثل: فضل الصدقة)...") },
            singleLine = true,
            trailingIcon = {
                if (viewModel.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                        Text("✕", color = MaterialTheme.colorScheme.outline)
                    }
                }
            },
            shape = RoundedCornerShape(14.dp)
        )

        // Spelling Suggestion
        if (!suggestion.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "هل تقصد: ", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                SuggestionChip(
                    onClick = { viewModel.applySpellingSuggestion(suggestion) },
                    label = { Text(suggestion, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips: Collections & Qudsi
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = viewModel.searchFilterCollection == null && !viewModel.searchFilterQudsi,
                onClick = {
                    viewModel.searchFilterCollection = null
                    viewModel.searchFilterQudsi = false
                    viewModel.onSearchQueryChanged(viewModel.searchQuery)
                },
                label = { Text("جميع المصنفات") }
            )

            FilterChip(
                selected = viewModel.searchFilterQudsi,
                onClick = {
                    viewModel.searchFilterQudsi = !viewModel.searchFilterQudsi
                    viewModel.onSearchQueryChanged(viewModel.searchQuery)
                },
                label = { Text("📜 الأحاديث القدسية") }
            )

            val manifest = viewModel.manifest
            if (manifest != null) {
                manifest.collections.take(6).forEach { col ->
                    FilterChip(
                        selected = viewModel.searchFilterCollection == col.id,
                        onClick = {
                            viewModel.searchFilterCollection = if (viewModel.searchFilterCollection == col.id) null else col.id
                            viewModel.onSearchQueryChanged(viewModel.searchQuery)
                        },
                        label = { Text(col.displayName) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Results Header
        if (viewModel.searchQuery.isNotBlank() && !isSearching) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "النتائج (${results.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Results List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isSearching) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("جارٍ البحث في كامل الموسوعة...", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            } else if (viewModel.searchQuery.isBlank()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "🔍", fontSize = 36.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "اكتب كلمة، جزءاً من حديث، أو موضوعاً للبحث الفوري دون إنترنت.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else if (results.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "لا توجد نتائج مطابقة لبحثك.", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "جرّب كلمات أقل، أو تحقق من خلو الكلمة من الأخطاء، أو أزل الفلاتر المحددة.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(results) { res ->
                        HadithCard(
                            hadith = res.hadith,
                            collectionName = res.collectionName,
                            viewModel = viewModel,
                            matchBadge = res.matchType
                        )
                    }
                }
            }
        }
    }
}
