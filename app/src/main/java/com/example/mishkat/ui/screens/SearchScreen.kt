package com.example.mishkat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel

@Composable
fun SearchScreen(viewModel: MainViewModel) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<Hadith, String>>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(text = "محرك البحث الحديثي المتقدم", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(text = "ابحث في نصوص الأحاديث، الرواة، والمصادر", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("اكتب كلمة مفتاحية، راوياً، أو نصاً...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                isSearching = true
                val q = query.trim().lowercase()
                val found = mutableListOf<Pair<Hadith, String>>()
                for (h in viewModel.currentHadiths) {
                    if (h.fullText.lowercase().contains(q) || (h.narrator ?: "").lowercase().contains(q)) {
                        found.add(h to (viewModel.selectedCollection?.displayName ?: "مجموعة عامة"))
                    }
                }
                results = found
                isSearching = false
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text("بحث في الأحاديث النشطة")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (isSearching) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (results.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "النتائج ستظهر هنا. افتح كتاباً وابحث ضمن نصوصه.", color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(results) { (h, colName) ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(text = colName, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = h.fullText, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 26.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { viewModel.openExplanation(h) }) {
                                    Text("📖 شرح", fontSize = 11.sp)
                                }
                                TextButton(onClick = { viewModel.toggleSaveHadith(h) }) {
                                    Text("⭐ حفظ", fontSize = 11.sp)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        }
    }
}
