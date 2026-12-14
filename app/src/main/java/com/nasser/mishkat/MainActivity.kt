package com.nasser.mishkat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nasser.mishkat.data.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val repo = HadithRepository(applicationContext)
  setContent { MishkatScreen(repo) }
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MishkatScreen(repo: HadithRepository) {
 val scope = rememberCoroutineScope()
 var manifest by remember { mutableStateOf<DatasetManifest?>(null) }
 var collection by remember { mutableStateOf<CollectionIndex?>(null) }
 var book by remember { mutableStateOf<BookIndex?>(null) }
 var hadiths by remember { mutableStateOf<List<Hadith>>(emptyList()) }
 var opened by remember { mutableStateOf<Hadith?>(null) }
 var busy by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf<String?>(null) }
 fun refresh() { scope.launch { busy=true; error=null; try { manifest=repo.manifest() } catch(e:Exception) { error=e.message ?: "تعذر الاتصال بمصدر البيانات" }; busy=false } }
 LaunchedEffect(Unit) { refresh() }
 MaterialTheme(colorScheme=darkColorScheme(primary=androidx.compose.ui.graphics.Color(0xFFD4A65A))) {
  Scaffold(topBar={ TopAppBar(title={ Text(opened?.let { "الحديث " + it.hadith_number } ?: book?.name_ar ?: collection?.name_ar ?: "مِشكاة") }, navigationIcon={ if(opened!=null || book!=null || collection!=null) TextButton(onClick={ when { opened!=null -> opened=null; book!=null -> {book=null;hadiths= emptyList()}; else -> collection=null } }) { Text("رجوع") } }) } }) { pad ->
   Column(Modifier.fillMaxSize().padding(pad)) {
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let { Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(12.dp)) }
    when {
     opened!=null -> {
      val h=opened!!
      LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
       item { Text(h.narrator.ifBlank { "الراوي غير متوفر" },color=MaterialTheme.colorScheme.primary); Spacer(Modifier.height(12.dp)); Text(h.isnad_ar); Spacer(Modifier.height(12.dp)); Text(h.matn_ar.ifBlank { h.text_ar },style=MaterialTheme.typography.bodyLarge); Spacer(Modifier.height(16.dp)); Text("الدرجة: "+h.grade_ar.ifBlank { h.source_grade.ifBlank { "غير متوفرة" } }); Text("المرجع: "+h.reference.ifBlank { h.source_reference.ifBlank { "غير متوفر" } }) }
      }
     }
     book!=null -> LazyColumn {
      items(hadiths) { h -> ListItem(headlineContent={ Text("حديث "+h.hadith_number.ifBlank { h.id }) },supportingContent={ Text(h.matn_ar.ifBlank { h.text_ar },maxLines=3) },modifier=Modifier.clickable { opened=h }); HorizontalDivider() }
     }
     collection!=null -> LazyColumn {
      items(collection!!.books) { b -> ListItem(headlineContent={ Text(b.name_ar) },supportingContent={ Text(b.hadith_count.toString()+" حديثاً") },modifier=Modifier.clickable { book=b; scope.launch { busy=true; error=null; try { hadiths=b.pages.flatMap { repo.page(it) } } catch(e:Exception) { error=e.message ?: "فشل تحميل أحاديث الكتاب" }; busy=false } }); HorizontalDivider() }
     }
     else -> LazyColumn {
      item { Text("مكتبة الحديث النبوي",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.padding(16.dp)); Text((manifest?.total_hadiths ?: 0).toString()+" حديثاً في "+(manifest?.collections?.size ?: 0)+" مصنفاً",modifier=Modifier.padding(horizontal=16.dp)) }
      items(manifest?.collections ?: emptyList()) { c -> ListItem(headlineContent={ Text(c.name_ar) },supportingContent={ Text(c.hadith_count.toString()+" حديثاً • "+c.book_count+" كتاباً") },modifier=Modifier.clickable { scope.launch { busy=true;error=null;try { collection=repo.collection(c.id) } catch(e:Exception) { error=e.message ?: "تعذر فتح المصنف" };busy=false } }); HorizontalDivider() }
     }
    }
   }
  }
 }
}
