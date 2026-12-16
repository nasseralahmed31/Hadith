package com.example.mishkat.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.HadithCard
import com.google.gson.Gson

@Composable
fun SavedScreen(viewModel: MainViewModel) {
    val savedItems = viewModel.savedHadithsFlow.collectAsState().value

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "المحفوظات (${savedItems.size})",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "الأحاديث التي قمت بحفظها للرجوع إليها دون اتصال",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.outline
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (savedItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "⭐", fontSize = 36.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "الأحاديث التي تحفظها ستظهر هنا.",
                        fontSize = 14.sp,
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
                items(savedItems) { s ->
                    val hadith = try {
                        Gson().fromJson(s.hadithJson, Hadith::class.java)
                    } catch (e: Exception) {
                        null
                    }
                    if (hadith != null) {
                        HadithCard(
                            hadith = hadith,
                            collectionName = s.collectionName,
                            viewModel = viewModel,
                            matchBadge = "محفوظ"
                        )
                    }
                }
            }
        }
    }
}
