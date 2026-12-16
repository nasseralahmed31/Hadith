package com.example.mishkat.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mishkat.data.local.DownloadRecord
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.local.SavedHadithRecord
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.util.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = HadithRepository(application)
    val searchEngine = SearchEngine(application)
    val extendedStorage = ExtendedStorage(application)

    var manifest by mutableStateOf<ManifestResponse?>(null)
        private set
    var isLoadingManifest by mutableStateOf(false)
        private set
    var manifestError by mutableStateOf<String?>(null)
        private set

    // Navigation & active views
    var currentTab by mutableStateOf("home") // home, book, search, encyclopedia, saved, settings
    var selectedCollection by mutableStateOf<CollectionItem?>(null)
        private set
    var collectionDetail by mutableStateOf<CollectionDetail?>(null)
        private set
    var selectedBook by mutableStateOf<BookItem?>(null)
        private set
    var currentPageIndex by mutableStateOf(0)
        private set
    var currentHadiths by mutableStateOf<List<Hadith>>(emptyList())
        private set
    var isLoadingHadiths by mutableStateOf(false)
        private set

    // Explanation Modal
    var explanationModalVisible by mutableStateOf(false)
        private set
    var explanationLoading by mutableStateOf(false)
        private set
    var currentExplanation by mutableStateOf<ExplanationResponse?>(null)
        private set
    var explanationError by mutableStateOf<String?>(null)
        private set
    var activeExplanationTab by mutableStateOf("explanation")

    // Card Dialog State
    var cardDialogHadith by mutableStateOf<Hadith?>(null)

    fun openCardDialog(hadith: Hadith) {
        cardDialogHadith = hadith
    }

    // Downloads & Saved flows
    val savedHadithsFlow: StateFlow<List<SavedHadithRecord>> = repository.savedHadiths
    val downloadsFlow: StateFlow<List<DownloadRecord>> = repository.downloads

    // Download progress
    var isDownloadingBook by mutableStateOf(false)
        private set
    var downloadProgress by mutableStateOf(0f)
        private set

    // Theme Mode: "system", "light", "dark"
    var themeMode by mutableStateOf(extendedStorage.getThemeMode())
        private set

    fun setTheme(mode: String) {
        themeMode = mode
        extendedStorage.setThemeMode(mode)
    }

    // Notifications
    var notificationsEnabled by mutableStateOf(extendedStorage.getNotificationsEnabled())
        private set

    fun toggleNotifications(enabled: Boolean) {
        notificationsEnabled = enabled
        extendedStorage.setNotificationsEnabled(enabled)
    }

    fun testNotification() {
        val daily = dailyHadith
        val h = daily?.first ?: currentHadiths.firstOrNull() ?: Hadith(
            id = "1", hadithId = "1", reference = "صحيح البخاري ١",
            inBookReference = "١", hadithNumber = "1", narrator = "عمر بن الخطاب رضي الله عنه",
            textAr = "إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى.",
            matnAr = "إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى.",
            gradeAr = "صحيح", hadeethencId1 = "1", explanationId = "1", hadeethencId2 = "1"
        )
        NotificationHelper.showHadithNotification(
            context = getApplication(),
            title = "حديث اليوم · مِشكاة",
            hadithText = h.fullText,
            narrator = h.narrator,
            source = daily?.second ?: "مِشكاة",
            hadithId = h.uniqueId
        )
    }

    // Search State
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf<List<SearchResult>>(emptyList())
        private set
    var spellingSuggestion by mutableStateOf<String?>(null)
        private set
    var isSearching by mutableStateOf(false)
        private set
    var searchFilterCollection by mutableStateOf<String?>(null)
    var searchFilterQudsi by mutableStateOf(false)
    private var searchJob: Job? = null

    // Topics & Encyclopedia State
    var topicsList by mutableStateOf<List<TopicItem>>(emptyList())
        private set
    var selectedTopic by mutableStateOf<TopicItem?>(null)
        private set
    var topicHadiths by mutableStateOf<List<Hadith>>(emptyList())
        private set
    var isLoadingTopicHadiths by mutableStateOf(false)
        private set

    // Daily Hadith
    var dailyHadith by mutableStateOf<Pair<Hadith, String>?>(null)
        private set

    init {
        loadManifest()
        loadTopics()
        loadDailyHadith()
    }

    fun loadManifest() {
        viewModelScope.launch {
            isLoadingManifest = true
            manifestError = null
            try {
                manifest = repository.getManifest()
            } catch (e: Exception) {
                manifestError = "تعذّر تحميل الفهرس: ${e.localizedMessage}"
            } finally {
                isLoadingManifest = false
            }
        }
    }

    private fun loadTopics() {
        viewModelScope.launch {
            topicsList = searchEngine.getTopics()
        }
    }

    private fun loadDailyHadith() {
        viewModelScope.launch {
            dailyHadith = searchEngine.getDailyHadith()
        }
    }

    fun selectTopic(topic: TopicItem?) {
        selectedTopic = topic
        if (topic == null) {
            topicHadiths = emptyList()
            return
        }
        viewModelScope.launch {
            isLoadingTopicHadiths = true
            try {
                topicHadiths = searchEngine.getHadithsForTopic(topic.id)
            } finally {
                isLoadingTopicHadiths = false
            }
        }
    }

    fun onSearchQueryChanged(q: String) {
        searchQuery = q
        searchJob?.cancel()
        if (q.isBlank()) {
            searchResults = emptyList()
            spellingSuggestion = null
            isSearching = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // Debounce 300ms
            isSearching = true
            try {
                val (res, sug) = searchEngine.search(
                    rawQuery = q,
                    collectionFilter = searchFilterCollection,
                    qudsiOnly = searchFilterQudsi
                )
                searchResults = res
                spellingSuggestion = sug
            } finally {
                isSearching = false
            }
        }
    }

    fun applySpellingSuggestion(sug: String) {
        searchQuery = sug
        onSearchQueryChanged(sug)
    }

    fun openCollection(collection: CollectionItem) {
        selectedCollection = collection
        currentTab = "book"
        viewModelScope.launch {
            try {
                val detail = repository.getCollectionDetail(collection.id)
                collectionDetail = detail
                if (detail.books.isNotEmpty()) {
                    openBook(detail.books[0])
                }
            } catch (e: Exception) {
                collectionDetail = null
            }
        }
    }

    fun openBook(book: BookItem) {
        selectedBook = book
        currentPageIndex = 0
        loadCurrentPageHadiths()
    }

    fun setPage(index: Int) {
        val book = selectedBook ?: return
        if (index in book.pages.indices) {
            currentPageIndex = index
            loadCurrentPageHadiths()
        }
    }

    private fun loadCurrentPageHadiths() {
        val book = selectedBook ?: return
        val pagePath = book.pages.getOrNull(currentPageIndex) ?: return
        viewModelScope.launch {
            isLoadingHadiths = true
            try {
                currentHadiths = repository.getPageHadiths(pagePath)
            } catch (e: Exception) {
                currentHadiths = emptyList()
            } finally {
                isLoadingHadiths = false
            }
        }
    }

    fun toggleSaveHadith(hadith: Hadith) {
        viewModelScope.launch {
            val id = hadith.uniqueId
            val isAlreadySaved = repository.isSaved(id)
            if (isAlreadySaved) {
                repository.removeSavedHadith(id)
            } else {
                repository.saveHadith(hadith, selectedCollection?.displayName ?: "مجموعة عامة")
            }
        }
    }

    fun removeSaved(id: String) {
        viewModelScope.launch {
            repository.removeSavedHadith(id)
        }
    }

    fun removeDownload(key: String) {
        viewModelScope.launch {
            repository.removeDownload(key)
        }
    }

    fun openExplanation(hadith: Hadith) {
        explanationModalVisible = true
        currentExplanation = null
        explanationError = null
        activeExplanationTab = "explanation"

        val encId = hadith.resolvedHadeethEncId
        if (encId.isNullOrBlank()) {
            explanationError = "لم يُربط هذا الحديث بمعرّف في موسوعة HadeethEnc."
            return
        }

        viewModelScope.launch {
            explanationLoading = true
            try {
                val resp = repository.getExplanation(encId)
                currentExplanation = resp
            } catch (e: Exception) {
                explanationError = "تعذّر جلب الشرح. تحقق من الاتصال."
            } finally {
                explanationLoading = false
            }
        }
    }

    fun closeExplanation() {
        explanationModalVisible = false
    }

    fun downloadCurrentBook() {
        val col = selectedCollection ?: return
        val book = selectedBook ?: return
        if (book.pages.isEmpty()) return

        viewModelScope.launch {
            isDownloadingBook = true
            downloadProgress = 0f
            try {
                var done = 0
                for (p in book.pages) {
                    repository.getPageHadiths(p)
                    done++
                    downloadProgress = done.toFloat() / book.pages.size.toFloat()
                }
                repository.saveDownload(
                    key = "${col.id}:${book.key}",
                    name = book.displayName,
                    collectionName = col.displayName,
                    pages = book.pages
                )
            } catch (e: Exception) {
                // failed
            } finally {
                isDownloadingBook = false
            }
        }
    }
}
