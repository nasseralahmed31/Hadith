package com.nasser.mishkat

import android.content.Intent
import android.os.Build
import android.content.pm.PackageManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.nasser.mishkat.data.*
import kotlinx.coroutines.launch
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{MishkatApp(HadithRepository(applicationContext))}}
}
private val navTabs=listOf("المكتبة","البحث","الأذكار","الرواة","المحفوظات","التنزيلات","الدراسة","الإعدادات")
private fun arNorm(s:String):String=s.lowercase(Locale.ROOT).replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"),"").replace(Regex("[إأآٱ]"),"ا").replace("ى","ي").replace("ؤ","و").replace("ئ","ي").replace(Regex("[،؛,.!?؟]")," ").replace(Regex("\\s+")," ").trim()
private fun dateKey():String=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
private fun JSONObject.array(k:String)=optJSONArray(k)?:JSONArray()
private fun JSONObject.text(k:String)=optString(k,"")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MishkatApp(repo:HadithRepository){
 val ctx=LocalContext.current
 val prefs=ctx.getSharedPreferences("mishkat_native",0)
 val scope=rememberCoroutineScope()
 val gson=remember{Gson()}
 var user by remember{mutableStateOf(runCatching{JSONObject(prefs.getString("user","{}")!!)}.getOrDefault(JSONObject()))}
 fun saveUser(){prefs.edit().putString("user",user.toString()).apply()}
 fun entries(key:String)=user.array(key)
 fun addEntry(key:String,item:JSONObject){val a=entries(key);val id=item.text("id");if((0 until a.length()).none{a.optJSONObject(it)?.text("id")==id})a.put(item);user.put(key,a);saveUser()}
 fun removeEntry(key:String,id:String){val old=entries(key);val next=JSONArray();for(i in 0 until old.length())if(old.optJSONObject(i)?.text("id")!=id)next.put(old.opt(i));user.put(key,next);saveUser()}
 var manifest by remember{mutableStateOf<DatasetManifest?>(null)}
 var collection by remember{mutableStateOf<CollectionIndex?>(null)}
 var book by remember{mutableStateOf<BookIndex?>(null)}
 var hadith by remember{mutableStateOf<Hadith?>(null)}
 var bookRows by remember{mutableStateOf<List<Hadith>>(emptyList())}
 var currentPages by remember{mutableStateOf<List<String>>(emptyList())}
 var currentHashes by remember{mutableStateOf<List<String>>(emptyList())}
 var pageIndex by remember{mutableIntStateOf(0)}
 var tab by remember{mutableStateOf("المكتبة")}
 var moreMenu by remember{mutableStateOf(false)}
 var randomHadith by remember{mutableStateOf<Hadith?>(null)}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf("")}
 var notice by remember{mutableStateOf("")}
 var query by remember{mutableStateOf("")}
 var searchCollection by remember{mutableStateOf("all")}
 var searchGrade by remember{mutableStateOf("all")}
 var results by remember{mutableStateOf<List<SearchRecord>>(emptyList())}
 var compareResults by remember{mutableStateOf<List<SearchRecord>>(emptyList())}
 var compareOpen by remember{mutableStateOf(false)}
 var narratorData by remember{mutableStateOf<NarratorIndex?>(null)}
 var adhkarData by remember{mutableStateOf<AdhkarData?>(null)}
 var fontSize by remember{mutableFloatStateOf(prefs.getFloat("font",22f))}
 var lineSpace by remember{mutableFloatStateOf(prefs.getFloat("line",1.9f))}
 var themeMode by remember{mutableStateOf(prefs.getString("themeMode",if(prefs.getBoolean("dark",true))"dark" else "light")?:"dark")}
 var nightStart by remember{mutableStateOf(prefs.getString("nightStart","19:00")?:"19:00")}
 var nightEnd by remember{mutableStateOf(prefs.getString("nightEnd","06:00")?:"06:00")}
 val nowMinute=java.time.LocalTime.now().toSecondOfDay()/60
 val startMinute=runCatching{java.time.LocalTime.parse(prefs.getString("nightStart","19:00")).toSecondOfDay()/60}.getOrDefault(1140)
 val endMinute=runCatching{java.time.LocalTime.parse(prefs.getString("nightEnd","06:00")).toSecondOfDay()/60}.getOrDefault(360)
 val scheduledDark=if(startMinute>endMinute)nowMinute>=startMinute||nowMinute<endMinute else nowMinute in startMinute until endMinute
 val effectiveDark=when(themeMode){"dark"->true;"light"->false;"system"->isSystemInDarkTheme();else->scheduledDark}
 var font by remember{mutableStateOf(prefs.getString("font","serif")?:"serif")}
 var cacheCount by remember{mutableIntStateOf(0)}
 var dialog by remember{mutableStateOf("")}
 var dialogText by remember{mutableStateOf("")}
 var targetHadith by remember{mutableStateOf<Hadith?>(null)}
 var backupText by remember{mutableStateOf("")}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri:Uri?->if(uri!=null){ctx.contentResolver.openOutputStream(uri)?.use{it.write(backupText.toByteArray())};notice="تم تصدير النسخة الاحتياطية"}}
 val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->if(uri!=null)runCatching{ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()}.onSuccess{raw->scope.launch{runCatching{val root=JSONObject(raw);user=root.optJSONObject("user")?:root.optJSONObject("data")?:root;if(root.has("saved"))user.put("saved",root.optJSONArray("saved"));saveUser();val settings=root.optJSONObject("settings");if(settings!=null){fontSize=settings.optDouble("font",fontSize.toDouble()).toFloat();lineSpace=settings.optDouble("line",lineSpace.toDouble()).toFloat();font=settings.optString("fontFamily",font);themeMode=settings.optString("themeMode",themeMode);nightStart=settings.optString("nightStart",nightStart);nightEnd=settings.optString("nightEnd");prefs.edit().putFloat("font",fontSize).putFloat("line",lineSpace).putString("font",font).putString("themeMode",themeMode).putString("nightStart",nightStart).putString("nightEnd",nightEnd).apply()};val history=root.optJSONArray("searchHistory");if(history!=null)prefs.edit().putStringSet("search_history",(0 until history.length()).map{history.optString(it)}.toSet()).apply();val arr=root.optJSONArray("offlinePages")?:JSONArray();val restored=(0 until arr.length()).mapNotNull{i->arr.optJSONObject(i)?.let{o->CachedPage(o.text("path"),o.text("json"),o.text("sha256"),o.optLong("savedAt",System.currentTimeMillis()))}};repo.restorePages(restored);cacheCount=repo.cachedPageCount();notice="تمت استعادة البيانات و"+restored.size+" صفحة دون اتصال"}.onFailure{error="ملف النسخة الاحتياطية غير صالح"}}}}
 fun refresh(){scope.launch{busy=true;error="";try{manifest=repo.manifest();cacheCount=repo.cachedPageCount()}catch(e:Exception){error="تعذر تحميل فهرس الأحاديث: "+(e.message?:"تحقق من الاتصال")};busy=false}}
 fun loadPage(index:Int){if(index !in currentPages.indices)return;pageIndex=index;scope.launch{busy=true;error="";try{val b=book!!;bookRows=repo.page(currentPages[index],currentHashes.getOrNull(index)?:"").map{it.copy(collection_id=collection?.id?:"",collection_name_ar=collection?.name_ar?:"",book_key=b.key,book_name_ar=b.name_ar)}}catch(e:Exception){error=e.message?:"تعذر تحميل الصفحة"};busy=false;cacheCount=repo.cachedPageCount()}}
 fun openBook(b:BookIndex){book=b;hadith=null;currentPages=b.pages;currentHashes=b.page_sha256;pageIndex=0;bookRows=emptyList();loadPage(0)}
 fun openCollection(id:String){scope.launch{busy=true;error="";try{collection=repo.collection(id);book=null;hadith=null;tab="المكتبة";val first=collection!!.books.firstOrNull();if(first!=null)openBook(first)}catch(e:Exception){error=e.message?:"تعذر فتح المصنف"};busy=false}}
 fun markRead(h:Hadith){val key=h.collection_id+":"+h.id;val a=entries("readIds");if((0 until a.length()).none{a.optString(it)==key}){a.put(key);user.put("readIds",a);val days=user.optJSONObject("days")?:JSONObject();days.put(dateKey(),days.optInt(dateKey())+1);user.put("days",days);saveUser()}}
 fun openHadith(h:Hadith){hadith=h;markRead(h)}
 fun moveHadith(direction:Int){val current=hadith?:return;val index=bookRows.indexOfFirst{it.id==current.id};if(index>=0){val local=bookRows.getOrNull(index+direction);if(local!=null){openHadith(local);return};val nextPage=pageIndex+direction;if(nextPage in currentPages.indices){scope.launch{busy=true;try{val b=book!!;val loaded=repo.page(currentPages[nextPage],currentHashes.getOrNull(nextPage)?:"").map{it.copy(collection_id=collection?.id?:"",collection_name_ar=collection?.name_ar?:"",book_key=b.key,book_name_ar=b.name_ar)};bookRows=loaded;pageIndex=nextPage;loaded.getOrNull(if(direction>0)0 else loaded.lastIndex)?.let{openHadith(it)}}catch(e:Exception){error=e.message?:"تعذر الانتقال"};busy=false}}}}
 fun hJson(h:Hadith)=JSONObject().put("id",h.collection_id+":"+h.id).put("collection_id",h.collection_id).put("collection_name_ar",h.collection_name_ar).put("book_name_ar",h.book_name_ar).put("hadith_number",h.hadith_number).put("reference",h.reference).put("text",h.matn_ar.ifBlank{h.text_ar}).put("isnad",h.isnad_ar).put("narrator",h.narrator).put("grade",h.grade_ar.ifBlank{h.source_grade})
 fun hText(h:Hadith)=h.narrator+"\n"+h.isnad_ar+"\n"+h.matn_ar.ifBlank{h.text_ar}+"\nالدرجة: "+h.grade_ar.ifBlank{h.source_grade}+"\nالمرجع: "+h.reference
 fun compare(h:Hadith){scope.launch{busy=true;try{val all=(manifest?.collections?:emptyList()).flatMap{repo.searchIndex(it.id).records};val narrator=arNorm(h.narrator);val number=h.hadith_number;val words=arNorm(h.matn_ar.ifBlank{h.text_ar}).split(" ").filter{it.length>3};compareResults=all.filter{r->!(r.collection_id==h.collection_id&&r.id==h.id)&&((narrator.isNotBlank()&&arNorm(r.narrator)==narrator&&r.hadith_number==number)||(narrator.isNotBlank()&&arNorm(r.narrator)==narrator&&r.has_variants.equals("true",true))||(narrator.isNotBlank()&&arNorm(r.narrator)==narrator&&words.isNotEmpty()&&words.count{arNorm(r.matn_ar.ifBlank{r.text_ar}).contains(it)}.toDouble()/words.size>=0.65))}.take(40);compareOpen=true}catch(e:Exception){notice="تعذرت مقارنة الروايات"};busy=false}}
 fun review(h:Hadith){val a=user.optJSONObject("review")?:JSONObject();val id=h.collection_id+":"+h.id;if(!a.has(id))a.put(id,JSONObject().put("text",h.matn_ar.ifBlank{h.text_ar}).put("level",0).put("due",System.currentTimeMillis()));user.put("review",a);saveUser();notice="أضيف إلى المراجعة"}
 fun pauseDownloads(){WorkManager.getInstance(ctx).cancelAllWorkByTag("mishkat-download");notice="تم إيقاف التنزيلات مؤقتاً"}
 fun download(paths:List<String>,hashes:List<String>,label:String){val jobs=user.optJSONObject("downloadJobs")?:JSONObject();val jp=JSONArray();paths.forEach{jp.put(it)};val jh=JSONArray();hashes.forEach{jh.put(it)};jobs.put(label,JSONObject().put("pages",jp).put("hashes",jh));user.put("downloadJobs",jobs);saveUser();val requests=paths.indices.toList().chunked(40).map{chunk->val p=JSONArray();val h=JSONArray();chunk.forEach{i->p.put(paths[i]);h.put(hashes.getOrNull(i)?:"")};OneTimeWorkRequestBuilder<DownloadWorker>().setInputData(workDataOf("pages" to p.toString(),"hashes" to h.toString())).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).addTag("mishkat-download").build()};if(requests.isNotEmpty()){var chain=WorkManager.getInstance(ctx).beginUniqueWork("mishkat-download-"+label.replace(Regex("[^A-Za-z0-9_-]"),"_"),ExistingWorkPolicy.KEEP,requests.first());requests.drop(1).forEach{chain=chain.then(it)};chain.enqueue()};notice="بدأ التنزيل في الخلفية؛ سيستأنف بعد عودة الاتصال";}
 fun resumeDownloads(){val jobs=user.optJSONObject("downloadJobs")?:return;jobs.keys().forEach{label->val job=jobs.optJSONObject(label)?:return@forEach;val p=job.optJSONArray("pages")?:JSONArray();val h=job.optJSONArray("hashes")?:JSONArray();download((0 until p.length()).map{p.optString(it)},(0 until h.length()).map{h.optString(it)},label)}}
 fun loadRandomHadith(){scope.launch{busy=true;error="";try{val collections=manifest?.collections?:repo.manifest().collections;var chosen:Hadith?=null;for(c in collections.shuffled()){val records=repo.searchIndex(c.id).records;if(records.isEmpty())continue;val record=records.random();val ci=repo.collection(c.id);val selectedBook=ci.books.find{it.key==record.book_key}?:continue;for(path in selectedBook.pages){val match=repo.page(path).firstOrNull{it.id==record.id};if(match!=null){chosen=match.copy(collection_id=ci.id,collection_name_ar=ci.name_ar,book_key=selectedBook.key,book_name_ar=selectedBook.name_ar);break}};if(chosen!=null)break};randomHadith=chosen;if(chosen==null)error="لم أتمكن من اختيار حديث من الفهرس"}catch(e:Exception){error=e.message?:"تعذر تحميل حديث عشوائي"};busy=false}}
 LaunchedEffect(Unit){refresh()}
 MishkatTheme(darkTheme = effectiveDark) {
 Scaffold(topBar={TopAppBar(title={Text(hadith?.let{"حديث "+it.hadith_number}?:book?.name_ar?:collection?.name_ar?:"مِشكاة",fontWeight=FontWeight.Bold)},navigationIcon={if(hadith!=null||book!=null||collection!=null)IconButton(onClick={when{hadith!=null->hadith=null;book!=null->{book=null;bookRows=emptyList()};else->collection=null}}){Icon(Icons.AutoMirrored.Filled.ArrowBack,"رجوع")}},actions={Box{IconButton(onClick={moreMenu=true}){Icon(Icons.Default.MoreVert,"المزيد")};DropdownMenu(expanded=moreMenu,onDismissRequest={moreMenu=false}){DropdownMenuItem(text={Text("الموسوعة الحديثية")},onClick={moreMenu=false;hadith=null;tab="الموسوعة"});DropdownMenuItem(text={Text("الأحاديث القدسية")},onClick={moreMenu=false;hadith=null;tab="الأحاديث القدسية"});DropdownMenuItem(text={Text("حديث عشوائي")},onClick={moreMenu=false;hadith=null;tab="حديث عشوائي";loadRandomHadith()})}}})},bottomBar={NavigationBar{navTabs.forEach{t->NavigationBarItem(selected=tab==t,onClick={tab=t;hadith=null},icon={Icon(when(t){"المكتبة"->Icons.Default.Home;"البحث"->Icons.Default.Search;"الأذكار"->Icons.Default.Favorite;"الرواة"->Icons.Default.People;"المحفوظات"->Icons.Default.Bookmarks;"التنزيلات"->Icons.Default.CloudDownload;"الدراسة"->Icons.Default.School;else->Icons.Default.Settings},null)},label={Text(t)})}}}){padding->
 Column(Modifier.fillMaxSize().padding(padding)){
 if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
 if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(10.dp))
 if(notice.isNotBlank())Text(notice,Modifier.clickable{notice=""}.padding(8.dp),color=MaterialTheme.colorScheme.primary)
 when{
 hadith!=null->StitchHadithDetail(hadith!!,fontSize,lineSpace,font,
  onSave={addEntry("saved",hJson(it));notice="أُضيف إلى المحفوظات"},
  onDownload={addEntry("offlineHadiths",hJson(it));notice="حُفظ الحديث محلياً دون اتصال"},
  onCopy={val cm=ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("حديث",hText(it)));notice="تم نسخ الحديث"},
  onPrevious={moveHadith(-1)},onNext={moveHadith(1)},
  onCompare={compare(it)},
  onReview={review(it)},
  onNote={targetHadith=it;dialog="note";dialogText=""},
  onHighlight={targetHadith=it;dialog="highlight";dialogText=""},
  onTag={targetHadith=it;dialog="tag";dialogText=""},
  onGroup={targetHadith=it;dialog="group";dialogText=""},
  onShare={ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,hText(it)),"مشاركة الحديث"))})
 tab=="المكتبة"->StitchLibraryScreen(manifest,collection,book,bookRows,pageIndex,currentPages.size,::openCollection,::openBook,::openHadith,::download,::loadPage,{ch->currentPages=ch.pages;currentHashes=ch.page_sha256;loadPage(0)})
 tab=="البحث"->StitchSearchScreen(query,{query=it},manifest,searchCollection,{searchCollection=it},searchGrade,{searchGrade=it},results,{results=it},repo,::openHadith)
 tab=="الأذكار"->AdhkarScreen(adhkarData,{adhkarData=it},user,::saveUser)
 tab=="الرواة"->NarratorsScreen(narratorData,{narratorData=it},repo,::openHadith)
 tab=="المحفوظات"->StitchSavedScreen(entries("saved"),::removeEntry)
 tab=="التنزيلات"->DownloadsScreen(cacheCount,repo,::refresh,::pauseDownloads,::resumeDownloads,entries("offlineHadiths"))
 tab=="الدراسة"->StudyScreen(user,::saveUser)
 tab=="الموسوعة"->StitchEncyclopediaScreen{query=it;tab="البحث"}
 tab=="الأحاديث القدسية"->StitchQudsiScreen(manifest,repo,::openHadith)
 tab=="حديث عشوائي"->StitchRandomScreen(randomHadith,busy,::loadRandomHadith,{addEntry("saved",hJson(it));notice="أُضيف إلى المحفوظات"},{val cm=ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("حديث",hText(it)));notice="تم نسخ الحديث"},{ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,hText(it)),"مشاركة الحديث"))})
 else->StitchSettingsScreen(fontSize,{fontSize=it;prefs.edit().putFloat("font",it).apply()},lineSpace,{lineSpace=it;prefs.edit().putFloat("line",it).apply()},font,{font=it;prefs.edit().putString("font",it).apply()},user,{scope.launch{val arr=JSONArray();repo.cachedPages().forEach{p->arr.put(JSONObject().put("path",p.path).put("json",p.json).put("sha256",p.sha256).put("savedAt",p.savedAt))};val settings=JSONObject().put("font",fontSize).put("line",lineSpace).put("fontFamily",font).put("themeMode",themeMode).put("nightStart",nightStart).put("nightEnd",nightEnd);val history=JSONArray();(prefs.getStringSet("search_history",emptySet())?:emptySet()).forEach{history.put(it)};backupText=JSONObject().put("version",4).put("user",user).put("settings",settings).put("searchHistory",history).put("offlinePages",arr).toString();export.launch("mishkat-backup.json")}},{import.launch(arrayOf("application/json"))},themeMode,{themeMode=it;prefs.edit().putString("themeMode",it).apply()},nightStart,{nightStart=it;prefs.edit().putString("nightStart",it).apply()},nightEnd,{nightEnd=it;prefs.edit().putString("nightEnd",it).apply()})
 }
 }
 }
 }
 if(compareOpen)AlertDialog(onDismissRequest={compareOpen=false},title={Text("الروايات المرشحة للمقارنة")},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){Text("المطابقة آلية اعتماداً على الراوي والرقم وعلامة الطرق وتشابه المتن؛ لا تثبت اتحاد الإسناد أو الحكم.",style=MaterialTheme.typography.bodySmall);if(compareResults.isEmpty())Text("لا توجد روايات مرشحة.");compareResults.forEach{r->Text(r.collection_name_ar+" • "+r.book_name_ar+" • "+r.hadith_number,Modifier.padding(vertical=5.dp),fontWeight=FontWeight.Bold);Text(r.matn_ar.ifBlank{r.text_ar},maxLines=4);HorizontalDivider()}}},confirmButton={TextButton(onClick={compareOpen=false}){Text("إغلاق")}})
 if(dialog.isNotBlank())AlertDialog(onDismissRequest={dialog=""},title={Text(when(dialog){"note"->"ملاحظة شخصية";"highlight"->"تظليل نص";"tag"->"وسم موضوعي";else->"إضافة إلى مجموعة"})},text={OutlinedTextField(dialogText,{dialogText=it},label={Text(when(dialog){"note"->"اكتب الملاحظة";"highlight"->"النص المراد تظليله";"tag"->"اسم الوسم";else->"اسم المجموعة"})})},confirmButton={TextButton(onClick={val h=targetHadith!!;val id=h.collection_id+":"+h.id;when(dialog){"note"->addEntry("notes",JSONObject().put("id",id).put("note",dialogText).put("text",h.matn_ar.ifBlank{h.text_ar}));"highlight"->addEntry("highlights",JSONObject().put("id",id).put("quote",dialogText).put("text",h.matn_ar.ifBlank{h.text_ar}));"tag"->addEntry("tags",JSONObject().put("id",id).put("tag",dialogText));else->{val groups=user.optJSONObject("groups")?:JSONObject();val a=groups.optJSONArray(dialogText)?:JSONArray();a.put(id);groups.put(dialogText,a);user.put("groups",groups);saveUser()}};dialog="";notice="تم الحفظ"}){Text("حفظ")}},dismissButton={TextButton(onClick={dialog=""}){Text("إلغاء")}})
 }

@Composable
private fun LibraryScreen(manifest:DatasetManifest?,collection:CollectionIndex?,book:BookIndex?,rows:List<Hadith>,pageIndex:Int,pageCount:Int,openCollection:(String)->Unit,openBook:(BookIndex)->Unit,openHadith:(Hadith)->Unit,download:(List<String>,List<String>,String)->Unit,onPage:(Int)->Unit,onChapter:(ChapterIndex)->Unit){
 when{
 book!=null->LazyColumn{
  item{Text(book.hadith_count.toString()+" حديثاً • الصفحة "+(pageIndex+1)+" من "+pageCount,Modifier.padding(12.dp));Button(onClick={download(book.pages,book.page_sha256,"book:"+book.key)},Modifier.padding(horizontal=12.dp)){Text("تنزيل الكتاب للعمل دون اتصال")}}
  if(book.chapters.isNotEmpty())item{Text("أبواب الكتاب",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp))}
  items(book.chapters){c->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){TextButton(onClick={onChapter(c)},modifier=Modifier.weight(1f)){Text(c.name_ar+" ("+c.hadith_count+")")};TextButton(onClick={download(c.pages,c.page_sha256,"chapter:"+book.key+":"+c.key)}){Text("تنزيل")}}}
  items(rows){HadithRow(it){openHadith(it)}}
  item{Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){TextButton(enabled=pageIndex>0,onClick={onPage(pageIndex-1)}){Text("السابق")};TextButton(enabled=pageIndex<pageCount-1,onClick={onPage(pageIndex+1)}){Text("التالي")}}}
 }
 collection!=null->{
 var selectedBooks by remember(collection.id){mutableStateOf(setOf<String>())}
 LazyColumn{
  item{Column(Modifier.padding(12.dp)){Button(onClick={download(collection.books.flatMap{it.pages},collection.books.flatMap{it.page_sha256},"collection:"+collection.id)}){Text("تنزيل المصنف كاملاً")};Button(enabled=selectedBooks.isNotEmpty(),onClick={val chosen=collection.books.filter{selectedBooks.contains(it.key)};download(chosen.flatMap{it.pages},chosen.flatMap{it.page_sha256},"selected-books:"+collection.id)}){Text("تنزيل الكتب المحددة ("+selectedBooks.size+")")}}}
  items(collection.books){b->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=selectedBooks.contains(b.key),onCheckedChange={checked->selectedBooks=if(checked)selectedBooks+b.key else selectedBooks-b.key});ListItem(headlineContent={Text(b.name_ar)},supportingContent={Text(b.hadith_count.toString()+" حديثاً")},modifier=Modifier.clickable{openBook(b)})};HorizontalDivider()}
 }
}
 else->LazyColumn{item{Text("مكتبة الحديث النبوي",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.padding(16.dp));Text((manifest?.total_hadiths?:0).toString()+" حديثاً • "+(manifest?.collections?.size?:0)+" مصنفاً",modifier=Modifier.padding(horizontal=16.dp))};items(manifest?.collections?:emptyList()){c->ListItem(headlineContent={Text(c.name_ar,fontWeight=FontWeight.SemiBold)},supportingContent={Text(c.hadith_count.toString()+" حديثاً • "+c.book_count+" كتاباً")},modifier=Modifier.clickable{openCollection(c.id)});HorizontalDivider()}}
 }
}
@Composable private fun HadithRow(h:Hadith,onClick:()->Unit){ListItem(headlineContent={Text("حديث "+h.hadith_number.ifBlank{h.id})},supportingContent={Text(h.matn_ar.ifBlank{h.text_ar},maxLines=3)},modifier=Modifier.clickable { onClick() });HorizontalDivider()}
@Composable private fun HadithDetail(h:Hadith,font:Float,line:Float,family:String,onSave:(Hadith)->Unit,onDownload:(Hadith)->Unit,onCopy:(Hadith)->Unit,onPrevious:()->Unit,onNext:()->Unit,onCompare:(Hadith)->Unit,onReview:(Hadith)->Unit,onNote:(Hadith)->Unit,onHighlight:(Hadith)->Unit,onTag:(Hadith)->Unit,onGroup:(Hadith)->Unit,onShare:(Hadith)->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)){
 Text(h.collection_name_ar+" • "+h.book_name_ar,color=MaterialTheme.colorScheme.primary);Text(h.narrator.ifBlank{"الراوي غير متوفر"},style=MaterialTheme.typography.titleMedium)
 if(h.isnad_ar.isNotBlank())Text(h.isnad_ar,Modifier.padding(vertical=12.dp))
 Text(h.matn_ar.ifBlank{h.text_ar},style=MaterialTheme.typography.bodyLarge.copy(fontSize=font.sp,lineHeight=(font*line).sp,fontFamily=if(family=="sans")androidx.compose.ui.text.font.FontFamily.SansSerif else androidx.compose.ui.text.font.FontFamily.Serif))
 Text("الدرجة: "+h.grade_ar.ifBlank{h.source_grade.ifBlank{"غير متوفرة في المصدر"}},Modifier.padding(top=14.dp));Text("المرجع: "+h.reference.ifBlank{h.source_reference.ifBlank{"غير متوفر"}})
 Row{TextButton(onClick={onPrevious}){Text("السابق")};TextButton(onClick={onNext}){Text("التالي")}};Row{TextButton(onClick={onSave(h)}){Text("مفضلة")};TextButton(onClick={onDownload(h)}){Text("تنزيل الحديث")};TextButton(onClick={onCopy(h)}){Text("نسخ")};TextButton(onClick={onCompare(h)}){Text("مقارنة الروايات")};TextButton(onClick={onReview(h)}){Text("مراجعة")};TextButton(onClick={onShare(h)}){Text("مشاركة")}}
 Row{TextButton(onClick={onNote(h)}){Text("ملاحظة")};TextButton(onClick={onHighlight(h)}){Text("تظليل")};TextButton(onClick={onTag(h)}){Text("وسم")};TextButton(onClick={onGroup(h)}){Text("مجموعة")}}
 }
}

@Composable
private fun SearchScreen(q:String,setQ:(String)->Unit,manifest:DatasetManifest?,collection:String,setCollection:(String)->Unit,grade:String,setGrade:(String)->Unit,results:List<SearchRecord>,setResults:(List<SearchRecord>)->Unit,repo:HadithRepository,onOpen:(Hadith)->Unit){
 val scope=rememberCoroutineScope();val ctx=LocalContext.current;val searchPrefs=ctx.getSharedPreferences("mishkat_native",0);var history by remember{mutableStateOf(searchPrefs.getStringSet("search_history",emptySet())?.toList()?:emptyList())};var chapterQuery by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var selected by remember{mutableStateOf<SearchRecord?>(null)}
 Column{OutlinedTextField(q,setQ,Modifier.fillMaxWidth().padding(10.dp),label={Text("بحث عربي في المتن والإسناد والراوي والمرجع")},trailingIcon={Icon(Icons.Default.Search,null)});OutlinedTextField(chapterQuery,{chapterQuery=it},Modifier.fillMaxWidth().padding(horizontal=10.dp),label={Text("تصفية حسب اسم الباب أو رقمه")});if(history.isNotEmpty())Row(Modifier.fillMaxWidth().padding(horizontal=8.dp)){history.take(4).forEach{TextButton(onClick={setQ(it)}){Text(it,maxLines=1)}}}
 Row(verticalAlignment=Alignment.CenterVertically){var cExpanded by remember{mutableStateOf(false)};Box{TextButton(onClick={cExpanded=true}){Text(if(collection=="all")"كل المصنفات" else manifest?.collections?.find{it.id==collection}?.name_ar?:"مصنف")};DropdownMenu(cExpanded,{cExpanded=false}){DropdownMenuItem(text={Text("كل المصنفات")},onClick={setCollection("all");cExpanded=false});manifest?.collections?.forEach{c->DropdownMenuItem(text={Text(c.name_ar)},onClick={setCollection(c.id);cExpanded=false})}}}
 var gExpanded by remember{mutableStateOf(false)};Box{TextButton(onClick={gExpanded=true}){Text("الدرجة: "+grade)};DropdownMenu(gExpanded,{gExpanded=false}){listOf("all","صحيح","حسن","ضعيف").forEach{g->DropdownMenuItem(text={Text(g)},onClick={setGrade(g);gExpanded=false})}}}
 Button(enabled=q.isNotBlank()&&!busy,onClick={scope.launch{busy=true;try{val cs=if(collection=="all")manifest?.collections?:emptyList() else manifest?.collections?.filter{it.id==collection}?:emptyList();val all=cs.flatMap{repo.searchIndex(it.id).records};val term=arNorm(q);val ch=arNorm(chapterQuery);val found=all.filter{r->arNorm(listOf(r.text_ar,r.matn_ar,r.isnad_ar,r.narrator,r.reference,r.book_name_ar,r.collection_name_ar).joinToString(" ")).contains(term)&&(grade=="all"||arNorm(r.grade_ar+" "+r.source_grade).contains(arNorm(grade)))&&(ch.isBlank()||arNorm(r.chapter_name_ar+" "+r.chapter_number).contains(ch))};setResults(found.sortedByDescending{r->if(arNorm(r.matn_ar.ifBlank{r.text_ar}).contains(term))3 else if(arNorm(r.narrator).contains(term))2 else 1}.take(500));history=(listOf(q)+history).distinct().take(12);searchPrefs.edit().putStringSet("search_history",history.toSet()).apply()}catch(e:Exception){setResults(emptyList())};busy=false}}){Text("بحث")}}
 if(busy)LinearProgressIndicator()
 LazyColumn{items(results){r->ListItem(headlineContent={Text(r.collection_name_ar+" • "+r.hadith_number)},supportingContent={Text(r.matn_ar.ifBlank{r.text_ar},maxLines=3)},modifier=Modifier.clickable{selected=r});HorizontalDivider()}}
 }
 selected?.let{r->AlertDialog(onDismissRequest={selected=null},title={Text(r.collection_name_ar+" • "+r.book_name_ar)},text={Text(r.matn_ar.ifBlank{r.text_ar})},confirmButton={TextButton(onClick={scope.launch{runCatching{val ci=repo.collection(r.collection_id);val b=ci.books.find{it.key==r.book_key};val h=b?.pages?.flatMap{repo.page(it)}?.find{it.id==r.id}?.copy(collection_id=ci.id,collection_name_ar=ci.name_ar,book_key=b.key,book_name_ar=b.name_ar);if(h!=null)onOpen(h)};selected=null}}){Text("فتح الحديث")}},dismissButton={TextButton(onClick={selected=null}){Text("إغلاق")}})}
}

@Composable
private fun AdhkarScreen(data:AdhkarData?,setData:(AdhkarData)->Unit,user:JSONObject,save:()->Unit){
 val ctx=LocalContext.current
 val prefs=ctx.getSharedPreferences("mishkat_native",0)
 val scope=rememberCoroutineScope()
 var q by remember{mutableStateOf("")}
 var chapter by remember{mutableStateOf("")}
 var favOnly by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 LaunchedEffect(Unit){
  if(data==null){
   busy=true
   val cached=prefs.getString("adhkar_cache",null)
   val cachedData=if(cached==null)null else runCatching{Gson().fromJson(cached,AdhkarData::class.java)}.getOrNull()
   if(cachedData!=null)setData(cachedData) else runCatching{val fresh=Network.api.adhkar();setData(fresh);prefs.edit().putString("adhkar_cache",Gson().toJson(fresh)).apply()}
   busy=false
  }
 }
 Column{
  Text("حصن المسلم",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp))
  Text((data?.total?:268).toString()+" دعاء • "+(data?.chapters?:132)+" باباً",Modifier.padding(horizontal=12.dp))
  Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={favOnly=!favOnly}){Text(if(favOnly)"عرض الكل" else "المفضلة")};TextButton(onClick={data?.let{prefs.edit().putString("adhkar_cache",Gson().toJson(it)).apply()}}){Text("حفظ دون اتصال")}}
  OutlinedTextField(q,{q=it},Modifier.fillMaxWidth().padding(8.dp),label={Text("ابحث في الأذكار")})
  Row{var expanded by remember{mutableStateOf(false)};Box{TextButton(onClick={expanded=true}){Text(if(chapter.isBlank())"كل الأبواب" else chapter)};DropdownMenu(expanded,{expanded=false}){DropdownMenuItem(text={Text("كل الأبواب")},onClick={chapter="";expanded=false});data?.items?.map{it.chapter_number to it.chapter_name_ar}?.distinctBy{it.first}?.forEach{c->DropdownMenuItem(text={Text(c.second)},onClick={chapter=c.first;expanded=false})}}}}
  if(busy)LinearProgressIndicator()
  val favs=user.array("duaFavs").let{a->(0 until a.length()).map{a.optString(it)}.toSet()}
  LazyColumn{
   items((data?.items?:emptyList()).filter{(chapter.isBlank()||it.chapter_number==chapter)&&(!favOnly||favs.contains(it.id))&&arNorm(it.text_ar+" "+it.reference+" "+it.chapter_name_ar).contains(arNorm(q))}){d->
    Card(Modifier.fillMaxWidth().padding(8.dp)){Column(Modifier.padding(14.dp)){
     Text(d.chapter_name_ar,color=MaterialTheme.colorScheme.primary)
     Text(d.text_ar,style=MaterialTheme.typography.bodyLarge)
     if(d.transliteration.isNotBlank())Text(d.transliteration)
     if(d.translation.isNotBlank())Text(d.translation)
     Text(d.reference.ifBlank{d.hisn_reference})
     Row{TextButton(onClick={val a=user.array("duaFavs");if(favs.contains(d.id)){val n=JSONArray();for(i in 0 until a.length())if(a.optString(i)!=d.id)n.put(a.opt(i));user.put("duaFavs",n)}else a.put(d.id);save()}){Text(if(favs.contains(d.id))"إزالة من المفضلة" else "إضافة للمفضلة")}
      TextButton(onClick={val cm=ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("ذكر",d.text_ar+"\n"+d.reference));}){Text("نسخ")}
      TextButton(onClick={ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,d.text_ar+"\n"+d.reference),"مشاركة الذكر"))}){Text("مشاركة")}
     }
    }}
   }
  }
 }
}
@Composable
private fun NarratorsScreen(data:NarratorIndex?,setData:(NarratorIndex)->Unit,repo:HadithRepository,onOpen:(Hadith)->Unit){
 val scope=rememberCoroutineScope()
 var q by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 var selectedName by remember{mutableStateOf("")}
 var matches by remember{mutableStateOf<List<SearchRecord>>(emptyList())}
 LaunchedEffect(Unit){if(data==null){busy=true;runCatching{setData(repo.narrators())};busy=false}}
 Column{
  Text(if(selectedName.isBlank())"فهرس الرواة" else "روايات "+selectedName,style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp))
  if(selectedName.isBlank()){
   OutlinedTextField(q,{q=it},Modifier.fillMaxWidth().padding(8.dp),label={Text("ابحث عن راوٍ")})
   if(busy)LinearProgressIndicator()
   LazyColumn{items((data?.items?:emptyList()).filter{arNorm(it.name).contains(arNorm(q))}.take(500)){n->
    ListItem(headlineContent={Text(n.name)},supportingContent={Text(n.count.toString()+" رواية • "+n.collections.size+" مصنفات")},modifier=Modifier.clickable{
     selectedName=n.name;busy=true
     scope.launch{runCatching{val cs=Network.api.manifest().collections.filter{n.collections.contains(it.id)};matches=cs.flatMap{repo.searchIndex(it.id).records}.filter{arNorm(it.narrator)==arNorm(n.name)}};busy=false}
    });HorizontalDivider()
   }}
  }else{
   TextButton(onClick={selectedName="";matches=emptyList()}){Text("العودة إلى الرواة")}
   Text(matches.size.toString()+" رواية مطابقة")
   if(busy)LinearProgressIndicator()
   LazyColumn{items(matches){r->
    ListItem(headlineContent={Text(r.collection_name_ar+" • "+r.book_name_ar+" • "+r.hadith_number)},supportingContent={Text(r.matn_ar.ifBlank{r.text_ar},maxLines=3)},modifier=Modifier.clickable{
     scope.launch{busy=true;runCatching{val ci=repo.collection(r.collection_id);val b=ci.books.find{it.key==r.book_key};val h=b?.pages?.flatMap{repo.page(it)}?.find{it.id==r.id}?.copy(collection_id=ci.id,collection_name_ar=ci.name_ar,book_key=b.key,book_name_ar=b.name_ar);if(h!=null)onOpen(h)};busy=false}
    });HorizontalDivider()
   }}
  }
 }
}
@Composable
private fun SavedScreen(items:JSONArray,remove:(String,String)->Unit){
 LazyColumn{item{Text("المحفوظات",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp))};items((0 until items.length()).mapNotNull{items.optJSONObject(it)}){o->ListItem(headlineContent={Text(o.text("collection_name_ar")+" • "+o.text("hadith_number"))},supportingContent={Text(o.text("text"),maxLines=4)},trailingContent={TextButton(onClick={remove("saved",o.text("id"))}){Text("حذف")}})}}
}

@Composable
private fun DownloadsScreen(count:Int,repo:HadithRepository,refresh:()->Unit,pause:()->Unit,resume:()->Unit,offlineHadiths:JSONArray){
 val scope=rememberCoroutineScope();var pages by remember{mutableStateOf<List<CachedPage>>(emptyList())}
 LaunchedEffect(count){pages=runCatching{repo.cachedPages()}.getOrDefault(emptyList())}
 Column{Text("التنزيلات والعمل دون اتصال",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp));Text(count.toString()+" صفحة محفوظة محلياً",Modifier.padding(12.dp));Text("نزّل الكتاب أو الباب من المكتبة، أو احفظ حديثاً منفرداً من شاشة قراءته.",Modifier.padding(12.dp));Text("الأحاديث المحفوظة دون اتصال: "+offlineHadiths.length(),Modifier.padding(12.dp));Row{TextButton(onClick=refresh){Text("تحديث الفهرس")};TextButton(onClick=pause){Text("إيقاف مؤقت")};TextButton(onClick=resume){Text("استئناف")}};TextButton(onClick={scope.launch{repo.clearCache();pages=emptyList()}}){Text("حذف كل البيانات المنزّلة")};LazyColumn{items((0 until offlineHadiths.length()).mapNotNull{offlineHadiths.optJSONObject(it)}){h->ListItem(headlineContent={Text(h.text("collection_name_ar")+" • "+h.text("hadith_number"))},supportingContent={Text(h.text("text"),maxLines=4)})};items(pages){p->ListItem(headlineContent={Text(p.path.substringAfterLast('/'))},supportingContent={Text(p.path)})}}}
}

@Composable
private fun StudyScreen(user:JSONObject,save:()->Unit){
 val ctx=LocalContext.current
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted)sendReviewNotification(ctx)}
 val days=user.optJSONObject("days")?:JSONObject()
 val review=user.optJSONObject("review")?:JSONObject()
 val goal=user.optInt("goal",5)
 var newGroup by remember{mutableStateOf("")}
 var renameTarget by remember{mutableStateOf("")}
 var renameValue by remember{mutableStateOf("")}
 val importGroup=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->if(uri!=null)runCatching{ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()}.onSuccess{raw->runCatching{val data=JSONObject(raw);val name=data.optString("name","مجموعة مستوردة");val groupsNow=user.optJSONObject("groups")?:JSONObject();groupsNow.put(name,data.optJSONArray("items")?:JSONArray());user.put("groups",groupsNow);save()}}}
 var goalText by remember{mutableStateOf(goal.toString())}
 val total=(0 until days.length()).sumOf{days.optInt(days.names()?.optString(it)?:"")}
 val active=days.length()
 val calendar=java.util.Calendar.getInstance();if(days.optInt(dateKey())==0)calendar.add(java.util.Calendar.DAY_OF_MONTH,-1);var streak=0;var streakContinue=true;while(streakContinue&&streak<400){val key=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(calendar.time);if(days.optInt(key)>0){streak++;calendar.add(java.util.Calendar.DAY_OF_MONTH,-1)}else streakContinue=false}
 val last30=(0..29).sumOf{i->val c=java.util.Calendar.getInstance().apply{add(java.util.Calendar.DAY_OF_MONTH,-i)};days.optInt(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(c.time))}
 val dueIds=review.keys().asSequence().toList().filter{(review.optJSONObject(it)?.optLong("due",Long.MAX_VALUE)?:Long.MAX_VALUE)<=System.currentTimeMillis()}
 val groups=user.optJSONObject("groups")?:JSONObject()
 LaunchedEffect(dueIds.size,user.optBoolean("reminderEnabled",false)){if(dueIds.isNotEmpty()&&user.optBoolean("reminderEnabled",false)&& (Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(ctx,android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED))sendReviewNotification(ctx)}
 LazyColumn{
  item{
   Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){Text("تذكير بالمراجعات المستحقة",Modifier.weight(1f));Switch(checked=user.optBoolean("reminderEnabled",false),onCheckedChange={enabled->user.put("reminderEnabled",enabled);save();if(enabled){if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) else sendReviewNotification(ctx)}})}
   Text("إحصائيات القراءة والدراسة",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp))
   Text("إجمالي قراءات الأحاديث: "+total,Modifier.padding(8.dp))
   Text("أيام النشاط: "+active+" • السلسلة الحالية: "+streak+" يوم • قراءات اليوم: "+days.optInt(dateKey()),Modifier.padding(8.dp));Text("آخر 30 يوماً: "+last30+" قراءة • المتوسط اليومي: "+String.format(Locale.US,"%.1f",last30/30.0),Modifier.padding(8.dp))
   Text("مراجعات مستحقة: "+dueIds.size+" • محفوظات: "+user.array("saved").length(),Modifier.padding(8.dp))
   OutlinedTextField(goalText,{goalText=it},label={Text("الهدف اليومي")})
   Button(onClick={user.put("goal",goalText.toIntOrNull()?.coerceIn(1,100)?:5);save()}){Text("حفظ الهدف")}
   Text("نشاط آخر 7 أيام",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp))
  }
  items((0..6).map{java.util.Calendar.getInstance().apply{add(java.util.Calendar.DAY_OF_MONTH,it-6)}.time}.map{SimpleDateFormat("yyyy-MM-dd",Locale.US).format(it)}){d->
   Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=4.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(d);Text(days.optInt(d).toString()+" قراءة")}
  }
  item{Text("مراجعات التكرار المتباعد",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(12.dp))}
  items(dueIds){id->
   val item=review.optJSONObject(id)?:JSONObject()
   var reveal by remember(id){mutableStateOf(false)}
   var revealChars by remember(id){mutableIntStateOf(0)}
   var answer by remember(id){mutableStateOf("")}
   val originalParts=remember(id){item.text("text").split(Regex("[،؛.!؟\\n]+")).map{it.trim()}.filter{it.isNotBlank()}.ifEmpty{item.text("text").split(" ").filter{it.isNotBlank()}.chunked(8).map{it.joinToString(" ")}}}
   var orderParts by remember(id){mutableStateOf(originalParts.reversed())}
   var orderVisible by remember(id){mutableStateOf(false)}
   var orderCorrect by remember(id){mutableStateOf<Boolean?>(null)}
   Card(Modifier.fillMaxWidth().padding(8.dp)){Column(Modifier.padding(12.dp)){
    Text("مستوى الإتقان: "+item.optInt("level")+"/5")
    Row{TextButton(onClick={reveal=!reveal;revealChars=if(reveal)item.text("text").length else 0}){Text(if(reveal)"إخفاء الحديث" else "إظهار الحديث")};TextButton(onClick={reveal=true;revealChars=(revealChars+maxOf(12,item.text("text").length/5)).coerceAtMost(item.text("text").length)}){Text("إظهار تدريجي")}}
    if(reveal)Text(item.text("text").take(revealChars))
    OutlinedTextField(answer,{answer=it},label={Text("اكتب ما تتذكره")},modifier=Modifier.fillMaxWidth())
    Row{TextButton(onClick={val expected=arNorm(item.text("text")).split(" ").filter{it.isNotBlank()};val given=arNorm(answer).split(" ").filter{it.isNotBlank()};val matched=expected.zip(given).count{it.first==it.second};item.put("lastScore",if(expected.isEmpty())0 else matched*100/expected.size);review.put(id,item);user.put("review",review);save()}){Text("تحقق")};Text("التطابق: "+item.optInt("lastScore")+"٪")}
    Row{listOf("نسيت" to 0,"صعب" to 1,"جيد" to 3,"سهل" to 7).forEach{(label,daysDelay)->TextButton(onClick={val level=if(daysDelay==0)0 else (item.optInt("level")+if(daysDelay==7)2 else 1).coerceAtMost(5);item.put("level",level).put("due",System.currentTimeMillis()+if(daysDelay==0)600000L else daysDelay*86400000L);review.put(id,item);user.put("review",review);save()}){Text(label)}}}
    TextButton(onClick={orderVisible=!orderVisible;orderParts=originalParts.shuffled()}){Text(if(orderVisible)"إخفاء اختبار الترتيب" else "اختبار ترتيب أجزاء الحديث")}
    if(orderVisible){orderParts.forEachIndexed{index,part->Row(verticalAlignment=Alignment.CenterVertically){Text(part,Modifier.weight(1f));TextButton(enabled=index>0,onClick={val copy=orderParts.toMutableList();val temp=copy[index-1];copy[index-1]=copy[index];copy[index]=temp;orderParts=copy}){Text("↑")};TextButton(enabled=index<orderParts.lastIndex,onClick={val copy=orderParts.toMutableList();val temp=copy[index+1];copy[index+1]=copy[index];copy[index]=temp;orderParts=copy}){Text("↓")}}};orderCorrect?.let{Text(if(it)"أحسنت، الترتيب صحيح." else "الترتيب غير صحيح؛ حاول مرة أخرى.",color=if(it)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)};TextButton(onClick={orderCorrect=orderParts==originalParts}){Text("تحقق من الترتيب")}}

   }}
  }
  item{Text("الملاحظات",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp))}
  items((0 until user.array("notes").length()).mapNotNull{user.array("notes").optJSONObject(it)}){o->
   ListItem(headlineContent={Text(o.text("note"))},supportingContent={Text(o.text("text"),maxLines=2)},trailingContent={TextButton(onClick={val a=user.array("notes");val n=JSONArray();for(i in 0 until a.length())if(a.optJSONObject(i)?.text("id")!=o.text("id"))n.put(a.opt(i));user.put("notes",n);save()}){Text("حذف")}})
  }
  item{Text("التظليلات",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp))}
  items((0 until user.array("highlights").length()).mapNotNull{user.array("highlights").optJSONObject(it)}){o->
   ListItem(headlineContent={Text(o.text("quote"))},supportingContent={Text(o.text("text"),maxLines=2)},trailingContent={TextButton(onClick={val a=user.array("highlights");val n=JSONArray();for(i in 0 until a.length())if(a.optJSONObject(i)?.text("id")!=o.text("id"))n.put(a.opt(i));user.put("highlights",n);save()}){Text("حذف")}})
  }
  item{Text("الوسوم الشخصية",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp))}
  items((0 until user.array("tags").length()).mapNotNull{user.array("tags").optJSONObject(it)}){o->
   ListItem(headlineContent={Text(o.text("tag"))},supportingContent={Text(o.text("id"))},trailingContent={TextButton(onClick={val a=user.array("tags");val n=JSONArray();for(i in 0 until a.length())if(a.optJSONObject(i)?.text("id")!=o.text("id"))n.put(a.opt(i));user.put("tags",n);save()}){Text("حذف")}})
  }
  item{Text("المجموعات الشخصية",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(12.dp));OutlinedTextField(newGroup,{newGroup=it},label={Text("اسم مجموعة جديدة")},modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp));Row{TextButton(onClick={if(newGroup.isNotBlank()&&!groups.has(newGroup)){groups.put(newGroup,JSONArray());user.put("groups",groups);save();newGroup=""}}){Text("إنشاء")};TextButton(onClick={importGroup.launch(arrayOf("application/json"))}){Text("استيراد مجموعة")}}}
  items(groups.keys().asSequence().toList()){name->
   val members=groups.optJSONArray(name)?:JSONArray()
   Card(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp)){Column(Modifier.padding(10.dp)){Text(name,fontWeight=FontWeight.Bold);Text(members.length().toString()+" حديثاً");Row{TextButton(onClick={renameTarget=name;renameValue=name}){Text("إعادة تسمية")};TextButton(onClick={val exportData=JSONObject().put("schema","mishkat-group-v1").put("name",name).put("items",members);ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT,exportData.toString()),"تصدير المجموعة"))}){Text("تصدير")};TextButton(onClick={groups.remove(name);user.put("groups",groups);save()}){Text("حذف")}}}}
  }
 }
 if(renameTarget.isNotBlank())AlertDialog(onDismissRequest={renameTarget=""},title={Text("إعادة تسمية المجموعة")},text={OutlinedTextField(renameValue,{renameValue=it})},confirmButton={TextButton(onClick={if(renameValue.isNotBlank()&&!groups.has(renameValue)){val next=JSONObject();groups.keys().forEach{k->next.put(if(k==renameTarget)renameValue else k,groups.opt(k))};user.put("groups",next);save()};renameTarget=""}){Text("حفظ")}},dismissButton={TextButton(onClick={renameTarget=""}){Text("إلغاء")}})
}
private fun sendReviewNotification(context:android.content.Context){
 try{
  val manager=context.getSystemService(NotificationManager::class.java)
  if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel("mishkat_reviews","تذكير المراجعة",NotificationManager.IMPORTANCE_DEFAULT))
  val builder=if(Build.VERSION.SDK_INT>=26)Notification.Builder(context,"mishkat_reviews") else Notification.Builder(context)
  val notification=builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("مِشكاة — تذكير بالمراجعة").setContentText("لديك أحاديث مستحقة للمراجعة.").setAutoCancel(true).build()
  manager.notify(7102,notification)
 }catch(_:Exception){}
}
@Composable
private fun SettingsScreen(fontSize:Float,setFont:(Float)->Unit,line:Float,setLine:(Float)->Unit,font:String,setFontName:(String)->Unit,user:JSONObject,setBackup:(String)->Unit,doImport:()->Unit,themeMode:String,setThemeMode:(String)->Unit,nightStart:String,setNightStart:(String)->Unit,nightEnd:String,setNightEnd:(String)->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)){Text("إعدادات القراءة والمظهر",style=MaterialTheme.typography.titleLarge);Text("حجم الخط: "+fontSize.toInt());Slider(value=fontSize,onValueChange=setFont,valueRange=16f..36f,steps=19);Text("تباعد الأسطر: "+line);Slider(value=line,onValueChange=setLine,valueRange=1.3f..2.6f);Text("المظهر");Row{listOf("system" to "حسب الجهاز","scheduled" to "مجدول","light" to "فاتح","dark" to "داكن").forEach{(key,label)->TextButton(onClick={setThemeMode(key)}){Text((if(themeMode==key)"✓ " else "")+label)}}};if(themeMode=="scheduled"){OutlinedTextField(nightStart,setNightStart,label={Text("بداية الوضع الليلي HH:mm")});OutlinedTextField(nightEnd,setNightEnd,label={Text("نهاية الوضع الليلي HH:mm")})};Row{TextButton(onClick={setFontName("serif")}){Text("خط أميري/سيريف")};TextButton(onClick={setFontName("sans")}){Text("خط واضح")}};HorizontalDivider(Modifier.padding(vertical=12.dp));Text("النسخ الاحتياطي والاستعادة",style=MaterialTheme.typography.titleMedium);Button(onClick={setBackup(JSONObject().put("version",3).put("user",user).toString())}){Text("تصدير نسخة كاملة")};TextButton(onClick=doImport){Text("استيراد نسخة احتياطية")};Text("المصدر: Jaguar16/open-hadith-data v1.1.0",modifier=Modifier.padding(top=12.dp))}
}
