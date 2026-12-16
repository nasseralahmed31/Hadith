package com.example.mishkat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.ui.MainViewModel

data class TopicCategory(val title: String, val desc: String, val icon: String)

@Composable
fun EncyclopediaScreen(viewModel: MainViewModel) {
    val topics = listOf(
        TopicCategory("العقيدة والإيمان", "التوحيد، الإيمان، اليقين، والقدر", "✨"),
        TopicCategory("العبادات", "الطهارة، الصلاة، الصيام، والزكاة والحج", "🕌"),
        TopicCategory("الأخلاق والآداب", "الصدق، الأمانة، الصبر، وحسن الخلق", "💎"),
        TopicCategory("المعاملات", "البيع والشراء، الكسب الحلال، وتحريم الظلم", "⚖️"),
        TopicCategory("الأسرة والمجتمع", "الزواج، تربية الأبناء، وصلة الرحم", "👨‍👩‍👧‍👦"),
        TopicCategory("الدعاء والأذكار", "أذكار الصباح والمساء وفضائل الأعمال", "🤲")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(text = "الموسوعة الحديثية الموضوعية", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(text = "استكشف الأحاديث الشريفة مصنفة حسب الموضوعات الشرعية", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)

        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(topics) { t ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = t.icon, fontSize = 24.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = t.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = t.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}
