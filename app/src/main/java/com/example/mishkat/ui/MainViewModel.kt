package com.example.mishkat.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mishkat.data.ai.FirebaseWordMeaningRepository
import com.example.mishkat.data.ai.HadithAiExplanation
import com.example.mishkat.data.ai.HadithAiExplanationRepository
import com.example.mishkat.data.ai.HadithAiRepository
import com.example.mishkat.data.ai.HadithAiUiState
import com.example.mishkat.data.ai.TappedWordToken
import com.example.mishkat.data.ai.WordMeaningAiRepository
import com.example.mishkat.data.ai.WordMeaningExplanation
import com.example.mishkat.data.ai.WordMeaningUiState
import com.example.mishkat.data.local.*
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.util.NotificationHelper
import com.example.mishkat.util.NotificationScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HadithDetailContext(
    val hadith: Hadith,
    val collectionName: String,
    val siblings: List<Pair<Hadith, String>>,
    val currentIndex: Int
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = HadithRepository(application)
    val searchEngine = SearchEngine(application)
    val extendedStorage = ExtendedStorage(application)
    private val wordMeaningRepository: WordMeaningAiRepository = FirebaseWordMeaningRepository()
    private val hadithAiRepository: HadithAiRepository = HadithAiExplanationRepository()

    // Flows
    val savedHadithsFlow: StateFlow<List<SavedHadithRecord>> = repository.savedHadiths
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = repository.progressFlow
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = repository.bookmarkFlow
    val notesFlow: StateFlow<List<NoteRecord>> = repository.notesFlow
    val historyFlow: StateFlow<List<SavedHadithRecord>> = repository.historyFlow
    val prefsFlow: StateFlow<AppPreferences> = extendedStorage.prefsFlow

    // Manifest & Library
    var manifest by mutableStateOf<ManifestResponse?>(null)
        private set
    var isLoadingManifest by mutableStateOf(false)
        private set
    var manifestError by mutableStateOf<String?>(null)
        private set

    // Navigation
    var currentTab by mutableStateOf("home")
    var previousTab by mutableStateOf("home")
    var detailContext by mutableStateOf<HadithDetailContext?>(null)
        private set
    var detailRelatedTopics by mutableStateOf<List<TopicItem>>(emptyList())
        private set
    var detailRelatedHadiths by mutableStateOf<List<TopicHadithItem>>(emptyList())
        private set

    // Book Reader state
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

    // Random Hadith state
    var randomHadith by mutableStateOf<Pair<Hadith, String>?>(null)
        private set
    var isLoadingRandomHadith by mutableStateOf(false)
        private set
    private val recentRandomUids = ArrayDeque<String>()

    // Daily Hadith
    var dailyHadith by mutableStateOf<Pair<Hadith, String>?>(null)
        private set

    // Explanation Modal
    var explanationModalVisible by mutableStateOf(false)
        private set
    var explanationLoading by mutableStateOf(false)
        private set
    var explanationHadith by mutableStateOf<Hadith?>(null)
        private set
    var explanationCollectionName by mutableStateOf("")
        private set
    var currentExplanation by mutableStateOf<ExplanationResponse?>(null)
        private set
    var explanationError by mutableStateOf<String?>(null)
        private set
    var activeExplanationTab by mutableStateOf("explanation")

    // Card Dialog State
    var cardDialogHadith by mutableStateOf<Pair<Hadith, String>?>(null)

    // AI Tap-Word Meaning State
    private val _wordMeaningUiState = MutableStateFlow<WordMeaningUiState>(WordMeaningUiState.Idle)
    val wordMeaningUiState: StateFlow<WordMeaningUiState> = _wordMeaningUiState.asStateFlow()
    var wordMeaningSheetVisible by mutableStateOf(false)
        private set
    var selectedWordToken by mutableStateOf<TappedWordToken?>(null)
        private set
    var selectedWordHadith by mutableStateOf<Hadith?>(null)
        private set
    var selectedWordCollectionName by mutableStateOf("")
        private set
    var cachedWordsForDetailHadith by mutableStateOf<List<WordMeaningExplanation>>(emptyList())
        private set
    private var wordMeaningJob: Job? = null
 
    // Hadith AI Explanation State
    private val _hadithAiUiState = MutableStateFlow<HadithAiUiState>(HadithAiUiState.Idle)
    val hadithAiUiState: StateFlow<HadithAiUiState> = _hadithAiUiState.asStateFlow()
    var hadithAiSheetVisible by mutableStateOf(false)
        private set
    var selectedAiHadith by mutableStateOf<Hadith?>(null)
        private set
    var selectedAiCollectionName by mutableStateOf("")
        private set
    private var hadithAiJob: Job? = null

    // Search State
    var searchQuery by mutableStateOf("")
    var withinResultsQuery by mutableStateOf("")
    var searchResults by mutableStateOf<List<SearchResult>>(emptyList())
        private set
    var totalSearchMatches by mutableStateOf(0)
        private set
    var searchDurationMs by mutableStateOf(0L)
        private set
    var highlightTokens by mutableStateOf<List<String>>(emptyList())
        private set
    var spellingSuggestion by mutableStateOf<String?>(null)
        private set
    var liveSuggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var isSearching by mutableStateOf(false)
        private set
    var searchLimit by mutableStateOf(60)
        private set
    var searchFilterCollection by mutableStateOf<String?>(null)
    var searchFilterQudsi by mutableStateOf(false)
    var searchFilterGrade by mutableStateOf<String?>(null)
    var searchFilterTopicId by mutableStateOf<String?>(null)
    var searchFilterNarrator by mutableStateOf("")
    private var searchJob: Job? = null

    // Encyclopedia State
    var encyclopediaCategories by mutableStateOf<List<EncyclopediaCategory>>(emptyList())
        private set
    var topicsList by mutableStateOf<List<TopicItem>>(emptyList())
        private set
    var selectedCategory by mutableStateOf<EncyclopediaCategory?>(null)
        private set
    var selectedTopic by mutableStateOf<TopicItem?>(null)
        private set
    var topicHadiths by mutableStateOf<List<TopicHadithItem>>(emptyList())
        private set
    var topicSearchQuery by mutableStateOf("")
    var topicCollectionFilter by mutableStateOf<String?>(null)
    var isLoadingTopicHadiths by mutableStateOf(false)
        private set

    // Qudsi Screen State
    var qudsiHadiths by mutableStateOf<List<TopicHadithItem>>(emptyList())
        private set
    var qudsiQuery by mutableStateOf("")
    var qudsiCollectionFilter by mutableStateOf<String?>(null)
    var isLoadingQudsi by mutableStateOf(false)
        private set

    // Encyclopedia topic filter query (level 0)
    var encyclopediaSearchQuery by mutableStateOf("")

    // Snackbar feedback
    var snackbarMessage by mutableStateOf<String?>(null)
        private set

    init {
        loadManifest()
        loadEncyclopedia()
        loadDailyHadith()
        restoreOrPickRandomHadith()
        if (prefsFlow.value.notificationsEnabled) {
            NotificationScheduler.scheduleDaily(
                getApplication(),
                prefsFlow.value.notificationHour,
                prefsFlow.value.notificationMinute
            )
        }
    }

    fun showMessage(msg: String) {
        snackbarMessage = msg
    }

    fun clearMessage() {
        snackbarMessage = null
    }

    fun loadManifest() {
        viewModelScope.launch {
            isLoadingManifest = true
            manifestError = null
            try {
                manifest = repository.getManifest()
            } catch (e: Exception) {
                manifestError = "تعذّر تحميل فهرس المصنفات: ${e.localizedMessage ?: "خطأ غير معروف"}"
            } finally {
                isLoadingManifest = false
            }
        }
    }

    private fun loadEncyclopedia() {
        viewModelScope.launch {
            topicsList = searchEngine.getTopics()
            encyclopediaCategories = searchEngine.getEncyclopediaCategories()
        }
    }

    private fun loadDailyHadith() {
        viewModelScope.launch {
            dailyHadith = searchEngine.getDailyHadith()
        }
    }

    private fun restoreOrPickRandomHadith() {
        viewModelScope.launch {
            val savedUid = prefsFlow.value.lastRandomHadithUid
            if (!savedUid.isNullOrBlank()) {
                val restored = searchEngine.getHadithByUid(savedUid)
                if (restored != null) {
                    randomHadith = restored
                    recentRandomUids.addLast(savedUid)
                    return@launch
                }
            }
            pickNextRandomHadith(saveToRecent = false)
        }
    }

    fun pickNextRandomHadith(saveToRecent: Boolean = true) {
        if (isLoadingRandomHadith) return
        viewModelScope.launch {
            isLoadingRandomHadith = true
            try {
                val exclude = recentRandomUids.toSet()
                val picked = searchEngine.getRandomHadith(exclude, repository)
                randomHadith = picked
                val uid = picked.first.uniqueId
                if (recentRandomUids.size >= 16) recentRandomUids.removeFirst()
                recentRandomUids.addLast(uid)
                if (saveToRecent) {
                    extendedStorage.setLastRandomHadithUid(uid)
                } else if (prefsFlow.value.lastRandomHadithUid == null) {
                    extendedStorage.setLastRandomHadithUid(uid)
                }
            } finally {
                isLoadingRandomHadith = false
            }
        }
    }

    // Preferences Actions
    fun setTheme(mode: String) = extendedStorage.setThemeMode(mode)
    fun setReadingFontSize(sizeSp: Float) = extendedStorage.setReadingFontSize(sizeSp)
    fun setComfortableReadingMode(enabled: Boolean) = extendedStorage.setComfortableReadingMode(enabled)
    fun setHighlightMatnEnabled(enabled: Boolean) = extendedStorage.setHighlightMatnEnabled(enabled)
    fun setShowTashkeel(enabled: Boolean) = extendedStorage.setShowTashkeel(enabled)
    fun setReduceMotion(enabled: Boolean) = extendedStorage.setReduceMotion(enabled)

    fun navigateToTab(tab: String) {
        if (currentTab != tab) {
            previousTab = currentTab
            currentTab = tab
        }
    }

    fun openSettingsScreen() {
        navigateToTab("settings")
    }

    fun openRandomHadithScreen() {
        navigateToTab("random")
        if (randomHadith == null) {
            pickNextRandomHadith()
        }
    }

    fun openQudsiScreen() {
        navigateToTab("qudsi")
        if (qudsiHadiths.isEmpty()) {
            loadQudsiHadiths()
        }
    }

    fun onQudsiFilterChanged(query: String = qudsiQuery, collectionId: String? = qudsiCollectionFilter) {
        qudsiQuery = query
        qudsiCollectionFilter = collectionId
        loadQudsiHadiths()
    }

    private fun loadQudsiHadiths() {
        viewModelScope.launch {
            isLoadingQudsi = true
            try {
                qudsiHadiths = searchEngine.getQudsiHadiths(
                    collectionFilter = qudsiCollectionFilter,
                    queryFilter = qudsiQuery
                )
            } finally {
                isLoadingQudsi = false
            }
        }
    }

    fun openSearchWithCollection(collectionId: String?) {
        searchFilterCollection = collectionId
        navigateToTab("search")
        refreshSearchFilters()
    }

    fun toggleNotifications(enabled: Boolean) {
        extendedStorage.setNotificationsEnabled(enabled)
        if (enabled) {
            NotificationScheduler.scheduleDaily(
                getApplication(),
                prefsFlow.value.notificationHour,
                prefsFlow.value.notificationMinute
            )
            showMessage("تم تفعيل تذكير حديث اليوم")
        } else {
            NotificationScheduler.cancelDaily(getApplication())
            showMessage("تم إيقاف الإشعارات اليومية")
        }
    }

    fun updateNotificationTime(hour: Int, minute: Int) {
        extendedStorage.setNotificationTime(hour, minute)
        if (prefsFlow.value.notificationsEnabled) {
            NotificationScheduler.scheduleDaily(getApplication(), hour, minute)
        }
        showMessage("تم تحديث موعد الإشعار اليومي")
    }

    fun testNotification(): Boolean {
        val daily = dailyHadith ?: randomHadith
        val h = daily?.first ?: currentHadiths.firstOrNull() ?: return false
        val sent = NotificationHelper.showHadithNotification(
            context = getApplication(),
            title = "حديث اليوم · مِشكاة",
            hadithText = h.fullText,
            narrator = h.cleanNarrator,
            source = daily?.second ?: "مِشكاة",
            hadithId = h.uniqueId
        )
        showMessage(if (sent) "تم إرسال إشعار حديث اليوم" else "يرجى السماح بصلاحية الإشعارات أولاً")
        return sent
    }

    // Independent Hadith Detail Navigation
    fun openHadithDetail(
        hadith: Hadith,
        collectionName: String,
        siblings: List<Pair<Hadith, String>> = listOf(hadith to collectionName)
    ) {
        val list = if (siblings.isEmpty()) listOf(hadith to collectionName) else siblings
        val idx = list.indexOfFirst { it.first.uniqueId == hadith.uniqueId }.coerceAtLeast(0)
        detailContext = HadithDetailContext(
            hadith = hadith,
            collectionName = collectionName,
            siblings = list,
            currentIndex = idx
        )
        clearWordMeaningSelection()
        cachedWordsForDetailHadith = extendedStorage.getCachedWordsForHadith(hadith.uniqueId)
        repository.recordHistory(hadith, collectionName)
        loadDetailRelations(hadith)
    }

    fun openHadithByUid(uid: String) {
        viewModelScope.launch {
            val found = searchEngine.getHadithByUid(uid)
            if (found != null) {
                openHadithDetail(found.first, found.second)
            }
        }
    }

    fun navigateDetailSibling(delta: Int) {
        val ctx = detailContext ?: return
        val newIdx = ctx.currentIndex + delta
        if (newIdx !in ctx.siblings.indices) return
        val (h, col) = ctx.siblings[newIdx]
        detailContext = ctx.copy(hadith = h, collectionName = col, currentIndex = newIdx)
        clearWordMeaningSelection()
        cachedWordsForDetailHadith = extendedStorage.getCachedWordsForHadith(h.uniqueId)
        repository.recordHistory(h, col)
        loadDetailRelations(h)
    }

    fun closeHadithDetail() {
        detailContext = null
        detailRelatedTopics = emptyList()
        detailRelatedHadiths = emptyList()
        clearWordMeaningSelection()
        cachedWordsForDetailHadith = emptyList()
    }

    private fun clearWordMeaningSelection() {
        wordMeaningJob?.cancel()
        wordMeaningSheetVisible = false
        selectedWordToken = null
        selectedWordHadith = null
        _wordMeaningUiState.value = WordMeaningUiState.Idle
    }

    fun explainHadithWord(
        hadith: Hadith,
        collectionName: String,
        token: TappedWordToken,
        forceRefresh: Boolean = false
    ) {
        wordMeaningJob?.cancel()
        selectedWordToken = token
        selectedWordHadith = hadith
        selectedWordCollectionName = collectionName
        wordMeaningSheetVisible = true

        if (!forceRefresh) {
            val cached = extendedStorage.getCachedWordMeaning(hadith.uniqueId, token.normalizedWord)
            if (cached != null) {
                _wordMeaningUiState.value = WordMeaningUiState.Success(cached, fromCache = true)
                return
            }
        }

        _wordMeaningUiState.value = WordMeaningUiState.Loading(token.surfaceWord)
        wordMeaningJob = viewModelScope.launch {
            try {
                val explanation = wordMeaningRepository.explainWordInHadith(
                    hadith = hadith,
                    collectionName = collectionName,
                    tappedToken = token
                )
                extendedStorage.saveWordMeaning(explanation)
                if (detailContext?.hadith?.uniqueId == hadith.uniqueId) {
                    cachedWordsForDetailHadith = extendedStorage.getCachedWordsForHadith(hadith.uniqueId)
                }
                _wordMeaningUiState.value = WordMeaningUiState.Success(explanation, fromCache = false)
            } catch (e: TimeoutCancellationException) {
                Log.e("MishkatAiWordMeaning", "Word meaning generation timed out", e)
                _wordMeaningUiState.value = WordMeaningUiState.Error(
                    word = token.surfaceWord,
                    message = "استغرق تحليل الكلمة وقتاً أطول من المعتاد. يرجى التحقق من الاتصال والمحاولة مجدداً."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MishkatAiWordMeaning", "Word meaning generation failed", e)
                val detailMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
                _wordMeaningUiState.value = WordMeaningUiState.Error(
                    word = token.surfaceWord,
                    message = detailMsg?.let { "تعذّر توليد معنى الكلمة حالياً: $it" }
                        ?: "تعذّر توليد معنى الكلمة بالذكاء الاصطناعي. يرجى المحاولة مرة أخرى."
                )
            }
        }
    }

    fun openCachedWordMeaning(explanation: WordMeaningExplanation) {
        val ctx = detailContext ?: return
        val token = TappedWordToken(
            surfaceWord = explanation.word,
            normalizedWord = explanation.normalizedWord,
            range = IntRange.EMPTY
        )
        selectedWordToken = token
        selectedWordHadith = ctx.hadith
        selectedWordCollectionName = ctx.collectionName
        wordMeaningSheetVisible = true
        _wordMeaningUiState.value = WordMeaningUiState.Success(explanation, fromCache = true)
    }

    fun retryWordMeaning(forceRefresh: Boolean = true) {
        val hadith = selectedWordHadith ?: detailContext?.hadith ?: return
        val colName = selectedWordCollectionName.ifBlank { detailContext?.collectionName ?: "مكتبة مشكاة" }
        val token = selectedWordToken ?: return
        explainHadithWord(hadith, colName, token, forceRefresh = forceRefresh)
    }

    fun dismissWordMeaningSheet() {
        wordMeaningJob?.cancel()
        wordMeaningSheetVisible = false
        selectedWordToken = null
    }

    private fun loadDetailRelations(hadith: Hadith) {
        viewModelScope.launch {
            detailRelatedTopics = searchEngine.getTopicsForHadith(hadith)
            detailRelatedHadiths = searchEngine.getRelatedHadiths(hadith, limit = 4)
        }
    }

    // Encyclopedia Actions
    fun selectCategory(category: EncyclopediaCategory?) {
        selectedCategory = category
        selectedTopic = null
        topicHadiths = emptyList()
    }

    fun selectTopic(topic: TopicItem?, fromOutside: Boolean = false) {
        selectedTopic = topic
        topicSearchQuery = ""
        topicCollectionFilter = null
        if (topic == null) {
            topicHadiths = emptyList()
            return
        }
        if (fromOutside) {
            currentTab = "encyclopedia"
            selectedCategory = encyclopediaCategories.find { it.id == topic.categoryId }
        }
        extendedStorage.setLastVisitedTopicId(topic.id)
        loadCurrentTopicHadiths()
    }

    fun onTopicFilterChanged(query: String = topicSearchQuery, collectionId: String? = topicCollectionFilter) {
        topicSearchQuery = query
        topicCollectionFilter = collectionId
        loadCurrentTopicHadiths()
    }

    private fun loadCurrentTopicHadiths() {
        val topic = selectedTopic ?: return
        viewModelScope.launch {
            isLoadingTopicHadiths = true
            try {
                topicHadiths = searchEngine.getTopicHadiths(
                    topicId = topic.id,
                    collectionFilter = topicCollectionFilter,
                    queryFilter = topicSearchQuery
                )
            } finally {
                isLoadingTopicHadiths = false
            }
        }
    }

    fun toggleFavoriteTopic(topicId: String) {
        extendedStorage.toggleFavoriteTopic(topicId)
    }

    // Search Actions
    fun onSearchQueryChanged(q: String, saveHistory: Boolean = false) {
        searchQuery = q
        searchLimit = 60
        runSearch(q, saveHistory)
    }

    fun onWithinQueryChanged(q: String) {
        withinResultsQuery = q
        runSearch(searchQuery, saveHistory = false)
    }

    fun loadMoreSearchResults() {
        searchLimit += 60
        runSearch(searchQuery, saveHistory = false)
    }

    fun refreshSearchFilters() {
        searchLimit = 60
        if (searchQuery.isNotBlank()) {
            runSearch(searchQuery, saveHistory = false)
        }
    }

    private fun runSearch(q: String, saveHistory: Boolean) {
        searchJob?.cancel()
        if (q.isBlank()) {
            searchResults = emptyList()
            totalSearchMatches = 0
            spellingSuggestion = null
            liveSuggestions = emptyList()
            highlightTokens = emptyList()
            isSearching = false
            return
        }
        searchJob = viewModelScope.launch {
            liveSuggestions = searchEngine.getLiveSuggestions(q)
            delay(260)
            isSearching = true
            try {
                if (saveHistory) extendedStorage.addRecentSearch(q)
                val resp = searchEngine.search(
                    rawQuery = q,
                    collectionFilter = searchFilterCollection,
                    qudsiOnly = searchFilterQudsi,
                    gradeFilter = searchFilterGrade,
                    topicFilter = searchFilterTopicId,
                    narratorFilter = searchFilterNarrator,
                    withinQuery = withinResultsQuery,
                    limit = searchLimit
                )
                searchResults = resp.results
                totalSearchMatches = resp.totalMatches
                spellingSuggestion = resp.spellingSuggestion
                highlightTokens = resp.queryTokensForHighlight
                searchDurationMs = resp.searchDurationMs
                if (resp.results.isNotEmpty() && q.trim().length >= 3) {
                    extendedStorage.addRecentSearch(q)
                }
            } finally {
                isSearching = false
            }
        }
    }

    fun applySpellingSuggestion(sug: String) {
        onSearchQueryChanged(sug, saveHistory = true)
    }

    fun clearAllSearchFilters() {
        searchFilterCollection = null
        searchFilterQudsi = false
        searchFilterGrade = null
        searchFilterTopicId = null
        searchFilterNarrator = ""
        withinResultsQuery = ""
        refreshSearchFilters()
    }

    // Collection & Book Reader Actions
    fun openCollection(collection: CollectionItem, initialBookKey: String? = null, initialPage: Int = 0) {
        selectedCollection = collection
        currentTab = "book"
        viewModelScope.launch {
            try {
                val detail = repository.getCollectionDetail(collection.id)
                collectionDetail = detail
                if (detail.books.isNotEmpty()) {
                    val targetBook = if (initialBookKey != null) {
                        detail.books.find { it.key == initialBookKey } ?: detail.books[0]
                    } else {
                        detail.books[0]
                    }
                    openBook(targetBook, initialPage)
                }
            } catch (_: Exception) {
                collectionDetail = null
            }
        }
    }

    fun resumeReading(progress: ReadingProgressRecord) {
        val col = manifest?.collections?.find { it.id == progress.collectionId }
            ?: CollectionItem(progress.collectionId, progress.collectionName, progress.collectionName)
        openCollection(col, initialBookKey = progress.bookKey, initialPage = progress.pageIndex)
    }

    fun openBook(book: BookItem, startPage: Int = 0) {
        selectedBook = book
        currentPageIndex = startPage.coerceIn(0, (book.pages.size - 1).coerceAtLeast(0))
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
        val col = selectedCollection ?: return
        val book = selectedBook ?: return
        val pagePath = book.pages.getOrNull(currentPageIndex) ?: return
        viewModelScope.launch {
            isLoadingHadiths = true
            try {
                currentHadiths = repository.getPageHadiths(pagePath)
                repository.saveProgress(
                    ReadingProgressRecord(
                        collectionId = col.id,
                        collectionName = col.displayName,
                        bookKey = book.key,
                        bookName = book.displayName,
                        pageIndex = currentPageIndex,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } catch (_: Exception) {
                currentHadiths = emptyList()
            } finally {
                isLoadingHadiths = false
            }
        }
    }

    // Favorites, Bookmarks, Notes
    fun toggleSaveHadith(hadith: Hadith, collectionName: String? = null) {
        val colName = collectionName ?: selectedCollection?.displayName ?: "مكتبة مشكاة"
        viewModelScope.launch {
            val id = hadith.uniqueId
            if (repository.isSaved(id)) {
                repository.removeSavedHadith(id)
                showMessage("تمت إزالة الحديث من المفضلة")
            } else {
                repository.saveHadith(hadith, colName)
                showMessage("تم حفظ الحديث في المفضلة")
            }
        }
    }

    fun toggleBookmarkHadith(hadith: Hadith, collectionName: String, bookName: String) {
        val id = hadith.uniqueId
        val exists = bookmarkFlow.value.any { it.id == id }
        if (exists) {
            repository.removeBookmark(id)
            showMessage("تمت إزالة العلامة المرجعية")
        } else {
            val json = com.google.gson.Gson().toJson(hadith)
            repository.addBookmark(
                BookmarkRecord(
                    id = id,
                    collectionName = collectionName,
                    bookName = bookName,
                    hadithJson = json,
                    label = hadith.displayNumber?.let { "حديث $it" } ?: "علامة مرجعية",
                    createdAt = System.currentTimeMillis()
                )
            )
            showMessage("تمت إضافة العلامة المرجعية")
        }
    }

    fun saveHadithNote(hadithId: String, note: String) {
        repository.saveNote(hadithId, note)
        showMessage("تم حفظ الفائدة الشخصية")
    }

    fun openCardDialog(hadith: Hadith, collectionName: String) {
        cardDialogHadith = hadith to collectionName
    }

    fun openExplanation(hadith: Hadith, collectionName: String = "") {
        explanationModalVisible = true
        explanationHadith = hadith
        explanationCollectionName = collectionName
        currentExplanation = null
        explanationError = null
        activeExplanationTab = "explanation"

        val encId = hadith.resolvedHadeethEncId
        if (encId.isNullOrBlank()) {
            // Do NOT show a dead-end error; display rich offline information tab cleanly
            activeExplanationTab = "source"
            return
        }

        viewModelScope.launch {
            explanationLoading = true
            try {
                currentExplanation = repository.getExplanation(encId)
            } catch (_: Exception) {
                explanationError = "تعذّر الاتصال بموسوعة الشروح. يمكنك تصفح التخريج والمعلومات المحلية."
            } finally {
                explanationLoading = false
            }
        }
    }

    fun closeExplanation() {
        explanationModalVisible = false
    }

    fun openHadithAiExplanation(
        hadith: Hadith,
        collectionName: String = "",
        forceRefresh: Boolean = false
    ) {
        hadithAiJob?.cancel()
        selectedAiHadith = hadith
        val resolvedCol = collectionName.ifBlank { detailContext?.collectionName ?: "مكتبة مشكاة" }
        selectedAiCollectionName = resolvedCol
        hadithAiSheetVisible = true

        if (!forceRefresh) {
            val cached = extendedStorage.getCachedHadithAiExplanation(hadith.uniqueId)
            if (cached != null) {
                _hadithAiUiState.value = HadithAiUiState.Success(cached, fromCache = true)
                return
            }
        }

        val title = hadith.bookNameAr ?: resolvedCol
        _hadithAiUiState.value = HadithAiUiState.Loading(title)
        hadithAiJob = viewModelScope.launch {
            try {
                val exp = hadithAiRepository.explainHadith(hadith, resolvedCol)
                extendedStorage.saveHadithAiExplanation(exp)
                _hadithAiUiState.value = HadithAiUiState.Success(exp, fromCache = false)
            } catch (e: Exception) {
                Log.e("MishkatAiExplanation", "Failed to generate Hadith AI explanation", e)
                _hadithAiUiState.value = HadithAiUiState.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "تعذّر توليد شرح الحديث حالياً. يرجى المحاولة مرة أخرى."
                )
            }
        }
    }

    fun retryHadithAiExplanation(forceRefresh: Boolean = true) {
        val h = selectedAiHadith ?: detailContext?.hadith ?: return
        openHadithAiExplanation(h, selectedAiCollectionName, forceRefresh = forceRefresh)
    }

    fun dismissHadithAiSheet() {
        hadithAiJob?.cancel()
        hadithAiSheetVisible = false
    }
}
