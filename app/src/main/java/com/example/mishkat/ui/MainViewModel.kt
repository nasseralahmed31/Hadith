package com.example.mishkat.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mishkat.data.backup.BackupManager
import com.example.mishkat.data.local.*
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.util.NotificationHelper
import com.example.mishkat.util.NotificationScheduler
import com.example.mishkat.util.WirdReminderScheduler
import com.example.mishkat.widget.DailyHadithWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class HadithDetailContext(
    val hadith: Hadith,
    val collectionName: String,
    val siblings: List<Pair<Hadith, String>>,
    val currentIndex: Int,
    val highlightQueryTerms: List<String> = emptyList(),
    val sourceLabel: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val userDataRepo = UserDataRepository(application)
    val backupManager = BackupManager(application, userDataRepo)
    private val repository = HadithRepository(application, userDataRepo)
    val searchEngine = SearchEngine(application)
    val extendedStorage = ExtendedStorage(userDataRepo)
    val wirdStorage = WirdStorage(application)

    // Flows
    val savedHadithsFlow: StateFlow<List<SavedHadithRecord>> = repository.savedHadiths
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = repository.progressFlow
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = repository.bookmarkFlow
    val notesFlow: StateFlow<List<NoteRecord>> = repository.notesFlow
    val historyFlow: StateFlow<List<SavedHadithRecord>> = repository.historyFlow
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = extendedStorage.scheduleFlow
    val readingPlanFlow: StateFlow<ReadingPlanStats> = extendedStorage.readingPlanFlow
    val prefsFlow: StateFlow<AppPreferences> = extendedStorage.prefsFlow
    val wirdConfigFlow: StateFlow<WirdConfig> = wirdStorage.configFlow
    val wirdSessionFlow: StateFlow<WirdDailySession> = wirdStorage.sessionFlow
    val wirdHistoryFlow: StateFlow<List<WirdReadEntry>> = wirdStorage.historyFlow

    // Local-First User Data Flows
    val userTagsFlow: StateFlow<List<HadithTag>> = userDataRepo.tagsFlow
    val hadithTagsMapFlow: StateFlow<Map<String, List<String>>> = userDataRepo.hadithTagsMapFlow
    val personalCollectionsFlow: StateFlow<List<PersonalCollection>> = userDataRepo.collectionsFlow
    val collectionLinksMapFlow: StateFlow<Map<String, List<CollectionHadithLink>>> = userDataRepo.collectionLinksMapFlow
    val hadithCollectionsMapFlow: StateFlow<Map<String, List<String>>> = userDataRepo.hadithCollectionsMapFlow
    val readStatesFlow: StateFlow<Map<String, ReadStateRecord>> = userDataRepo.readStatesFlow
    val lastReadingPositionFlow: StateFlow<LastReadingPosition?> = userDataRepo.lastReadingPositionFlow
    val memorizationFlow: StateFlow<List<MemorizationItem>> = userDataRepo.memorizationFlow
    val reviewLogsFlow: StateFlow<List<ReviewLogRecord>> = userDataRepo.reviewLogsFlow
    val backupLogsFlow: StateFlow<List<BackupOperationLog>> = userDataRepo.backupLogsFlow
    val autoBackupConfigFlow: StateFlow<AutoBackupConfig> = userDataRepo.autoBackupConfigFlow

    // Selected Personal Collection / Tag navigation targets
    var activePersonalCollectionId by mutableStateOf<String?>(null)
    var activeTagFilterId by mutableStateOf<String?>(null)
    var pendingDetailScrollOffset by mutableStateOf(0)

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
    var searchScope by mutableStateOf("all") // all, matn, isnad, narrator
    var searchSort by mutableStateOf("relevance") // relevance, number, collection
    var searchOpenAdvancedRequested by mutableStateOf(false)
    private var searchJob: Job? = null
    private var lastSearchSignature: String? = null
    private var openingHadithUidInFlight: String? = null

    // Encyclopedia State (0 = المصنفات, 1 = الموضوعات)
    var encyclopediaHubTab by mutableStateOf(0)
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

    // Narrators Index State
    var narratorsList by mutableStateOf<List<NarratorIndexItem>>(emptyList())
        private set
    var selectedNarrator by mutableStateOf<NarratorIndexItem?>(null)
        private set
    var narratorHadiths by mutableStateOf<List<TopicHadithItem>>(emptyList())
        private set
    var narratorSearchQuery by mutableStateOf("")
    var narratorCollectionFilter by mutableStateOf<String?>(null)
    var isLoadingNarrators by mutableStateOf(false)
        private set
    var isLoadingNarratorHadiths by mutableStateOf(false)
        private set

    // Quick Jump State
    var isQuickJumping by mutableStateOf(false)
        private set

    // Wirdi Hadithi (Daily Reading Plan) State
    var wirdSubScreen by mutableStateOf("overview") // overview, reader, stats, settings
    var wirdHadiths by mutableStateOf<List<Pair<Hadith, String>>>(emptyList())
        private set
    var isLoadingWird by mutableStateOf(false)
        private set
    var wirdAvailableBooks by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    var isLoadingWirdBooks by mutableStateOf(false)
        private set
    var wirdCompletionDialogVisible by mutableStateOf(false)
    var wirdStatsSummary by mutableStateOf(wirdStorage.computeStats())
        private set
    var wirdTotalUniqueInSource by mutableStateOf(0)
        private set
    var wirdRemainingUnreadInSource by mutableStateOf(0)
        private set
    var wirdShortageNotice by mutableStateOf<String?>(null)
        private set
    private val wirdLoadMutex = Mutex()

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
        scheduleFlow.value.filter { it.enabled }.forEach { rec ->
            NotificationScheduler.scheduleReminder(getApplication(), rec)
        }
        if (wirdConfigFlow.value.reminderEnabled) {
            WirdReminderScheduler.schedule(
                getApplication(),
                wirdConfigFlow.value.reminderHour,
                wirdConfigFlow.value.reminderMinute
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
            val daily = searchEngine.getDailyHadith()
            dailyHadith = daily
            try {
                DailyHadithWidgetProvider.syncDailyHadith(getApplication(), daily.first, daily.second)
            } catch (_: Exception) {}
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
    fun setReadingFontFamily(fontKey: String) = extendedStorage.setReadingFontFamily(fontKey)
    fun setReadingLineSpacing(multiplier: Float) = extendedStorage.setReadingLineSpacing(multiplier)
    fun setShowIsnad(show: Boolean) = extendedStorage.setShowIsnad(show)
    fun setDailyGoalTarget(target: Int) = extendedStorage.setDailyGoalTarget(target)
    fun setComfortableReadingMode(enabled: Boolean) = extendedStorage.setComfortableReadingMode(enabled)
    fun setHighlightMatnEnabled(enabled: Boolean) = extendedStorage.setHighlightMatnEnabled(enabled)
    fun setShowTashkeel(enabled: Boolean) = extendedStorage.setShowTashkeel(enabled)
    fun setReduceMotion(enabled: Boolean) = extendedStorage.setReduceMotion(enabled)

    fun navigateToTab(tab: String) {
        val resolved = if (tab == "collections") {
            encyclopediaHubTab = 0
            "encyclopedia"
        } else {
            tab
        }
        if (currentTab != resolved) {
            previousTab = currentTab
            currentTab = resolved
        }
    }

    fun openEncyclopediaHub(hubTab: Int) {
        encyclopediaHubTab = hubTab
        if (hubTab == 0) {
            selectedCategory = null
            selectedTopic = null
        }
        if (currentTab != "encyclopedia") {
            previousTab = currentTab
            currentTab = "encyclopedia"
        }
    }

    fun openSearchWithScope(scope: String, openAdvanced: Boolean = false) {
        searchScope = scope
        searchOpenAdvancedRequested = openAdvanced
        navigateToTab("search")
        if (searchQuery.isNotBlank()) refreshSearchFilters()
    }

    fun openSettingsScreen() {
        navigateToTab("settings")
    }

    fun openNarratorsScreen() {
        navigateToTab("narrators")
        if (narratorsList.isEmpty() && !isLoadingNarrators) {
            loadNarratorsIndex()
        }
    }

    fun loadNarratorsIndex() {
        viewModelScope.launch {
            isLoadingNarrators = true
            try {
                narratorsList = searchEngine.getNarratorsIndex()
            } finally {
                isLoadingNarrators = false
            }
        }
    }

    fun selectNarrator(item: NarratorIndexItem?) {
        selectedNarrator = item
        narratorCollectionFilter = null
        if (item == null) {
            narratorHadiths = emptyList()
            return
        }
        loadNarratorHadiths()
    }

    fun onNarratorCollectionFilterChanged(collectionId: String?) {
        narratorCollectionFilter = collectionId
        loadNarratorHadiths()
    }

    private fun loadNarratorHadiths() {
        val target = selectedNarrator ?: return
        viewModelScope.launch {
            isLoadingNarratorHadiths = true
            try {
                narratorHadiths = searchEngine.getHadithsByNarrator(
                    normalizedName = target.normalizedName,
                    collectionFilter = narratorCollectionFilter
                )
            } finally {
                isLoadingNarratorHadiths = false
            }
        }
    }

    fun quickJumpToHadithNumber(numberRaw: String, collectionId: String?, onNotFound: () -> Unit = {}) {
        val digits = numberRaw.trim().filter { it.isDigit() }
        if (digits.isEmpty()) {
            showMessage("أدخل رقم الحديث بشكل صحيح")
            return
        }
        viewModelScope.launch {
            isQuickJumping = true
            try {
                val hits = searchEngine.findHadithsByNumber(digits, collectionId)
                if (hits.isNotEmpty()) {
                    val siblings = hits.map { it.hadith to it.collectionName }
                    openHadithDetail(hits.first().hadith, hits.first().collectionName, siblings)
                } else {
                    showMessage("لم يُعثر على حديث برقم $digits")
                    onNotFound()
                }
            } finally {
                isQuickJumping = false
            }
        }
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

    fun addOrUpdateReminder(
        hour: Int,
        minute: Int,
        mode: String,
        targetValue: String = "",
        existingId: String? = null
    ) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val id = existingId ?: "rem_${System.currentTimeMillis()}"
        val record = NotificationScheduleRecord(
            id = id,
            timeStr = String.format("%02d:%02d", h, m),
            hour = h,
            minute = m,
            mode = mode,
            targetValue = targetValue,
            enabled = true
        )
        extendedStorage.saveSchedule(record)
        NotificationScheduler.scheduleReminder(getApplication(), record)
        showMessage("تم حفظ التذكير الساعة ${record.timeStr}")
    }

    fun toggleReminder(record: NotificationScheduleRecord, enabled: Boolean) {
        val updated = record.copy(enabled = enabled)
        extendedStorage.saveSchedule(updated)
        NotificationScheduler.scheduleReminder(getApplication(), updated)
    }

    fun deleteReminder(record: NotificationScheduleRecord) {
        extendedStorage.removeSchedule(record.id)
        NotificationScheduler.cancelReminder(getApplication(), record.id)
        showMessage("تم حذف التذكير")
    }

    fun testReminder(record: NotificationScheduleRecord) {
        viewModelScope.launch {
            val (h, src) = searchEngine.getFilteredRandomHadith(
                mode = record.mode,
                targetValue = record.targetValue,
                excludeUids = emptySet(),
                repository = repository
            )
            val title = when (record.mode) {
                "qudsi" -> "تذكير حديث قدسي · مِشكاة"
                "collection" -> "ورد $src · مِشكاة"
                "topic" -> "تذكير موضوعي · مِشكاة"
                else -> "تذكير مِشكاة · ${record.timeStr}"
            }
            val sent = NotificationHelper.showHadithNotification(
                context = getApplication(),
                title = title,
                hadithText = h.fullText,
                narrator = h.cleanNarrator,
                source = src,
                hadithId = h.uniqueId,
                notificationId = record.id.hashCode()
            )
            showMessage(if (sent) "تم إرسال تجربة التذكير" else "يرجى السماح بصلاحية الإشعارات أولاً")
        }
    }

    // Independent Hadith Detail Navigation
    fun openHadithDetail(
        hadith: Hadith,
        collectionName: String,
        siblings: List<Pair<Hadith, String>> = listOf(hadith to collectionName),
        highlightQueryTerms: List<String> = emptyList(),
        sourceLabel: String? = null,
        initialScrollOffset: Int = 0
    ) {
        val list = if (siblings.isEmpty()) listOf(hadith to collectionName) else siblings
        val idx = list.indexOfFirst { it.first.uniqueId == hadith.uniqueId }.coerceAtLeast(0)
        pendingDetailScrollOffset = initialScrollOffset
        detailContext = HadithDetailContext(
            hadith = hadith,
            collectionName = collectionName,
            siblings = list,
            currentIndex = idx,
            highlightQueryTerms = highlightQueryTerms,
            sourceLabel = sourceLabel
        )
        repository.recordHistory(hadith, collectionName)
        extendedStorage.recordHadithRead(hadith.uniqueId, hadith.collectionId)
        userDataRepo.markHadithRead(
            hadithUid = hadith.uniqueId,
            collectionId = hadith.collectionId,
            bookKey = hadith.bookNumber ?: hadith.bookNameAr
        )
        loadDetailRelations(hadith)
    }

    fun clearDetailHighlight() {
        detailContext = detailContext?.copy(highlightQueryTerms = emptyList())
    }

    fun openHadithByUid(uid: String) {
        if (detailContext?.hadith?.uniqueId == uid || openingHadithUidInFlight == uid) return
        openingHadithUidInFlight = uid
        viewModelScope.launch {
            try {
                val found = searchEngine.getHadithByUid(uid)
                if (found != null) {
                    openHadithDetail(found.first, found.second)
                }
            } finally {
                if (openingHadithUidInFlight == uid) {
                    openingHadithUidInFlight = null
                }
            }
        }
    }

    fun navigateDetailSibling(delta: Int) {
        val ctx = detailContext ?: return
        val newIdx = ctx.currentIndex + delta
        if (newIdx !in ctx.siblings.indices) return
        val (h, col) = ctx.siblings[newIdx]
        pendingDetailScrollOffset = 0
        detailContext = ctx.copy(
            hadith = h,
            collectionName = col,
            currentIndex = newIdx,
            highlightQueryTerms = emptyList()
        )
        repository.recordHistory(h, col)
        extendedStorage.recordHadithRead(h.uniqueId, h.collectionId)
        userDataRepo.markHadithRead(
            hadithUid = h.uniqueId,
            collectionId = h.collectionId,
            bookKey = h.bookNumber ?: h.bookNameAr
        )
        loadDetailRelations(h)
    }

    fun closeHadithDetail() {
        if (detailContext == null) return
        detailContext = null
        detailRelatedTopics = emptyList()
        detailRelatedHadiths = emptyList()
        pendingDetailScrollOffset = 0
    }

    fun openPersonalCollectionsScreen(collectionId: String? = null) {
        activePersonalCollectionId = collectionId
        navigateToTab("personal_collections")
    }

    fun openTagsScreen(tagId: String? = null) {
        activeTagFilterId = tagId
        navigateToTab("tags")
    }

    fun openMemorizationScreen() {
        navigateToTab("memorization")
    }

    fun openBackupRestoreScreen() {
        navigateToTab("backup")
    }

    fun openUserDataOverviewScreen() {
        navigateToTab("user_data")
    }

    fun resumeLastReadingPosition() {
        val pos = lastReadingPositionFlow.value
        if (pos != null && !pos.hadithUid.isNullOrBlank()) {
            viewModelScope.launch {
                val found = searchEngine.getHadithByUid(pos.hadithUid)
                if (found != null) {
                    openHadithDetail(
                        hadith = found.first,
                        collectionName = pos.collectionName.ifBlank { found.second },
                        sourceLabel = "متابعة القراءة",
                        initialScrollOffset = pos.scrollOffset
                    )
                } else {
                    val col = manifest?.collections?.find { it.id == pos.collectionId }
                        ?: CollectionItem(pos.collectionId, pos.collectionName, pos.collectionName)
                    openCollection(col, initialBookKey = pos.bookKey, initialPage = pos.pageIndex)
                }
            }
            return
        }
        progressFlow.value.firstOrNull()?.let { resumeReading(it) }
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

    private fun currentSearchSignature(q: String): String =
        listOf(
            q.trim(),
            searchFilterCollection.orEmpty(),
            searchFilterQudsi.toString(),
            searchFilterGrade.orEmpty(),
            searchFilterTopicId.orEmpty(),
            searchFilterNarrator.trim(),
            withinResultsQuery.trim(),
            searchLimit.toString(),
            searchScope,
            searchSort
        ).joinToString("|")

    private fun runSearch(q: String, saveHistory: Boolean) {
        if (q.isBlank()) {
            searchJob?.cancel()
            lastSearchSignature = null
            searchResults = emptyList()
            totalSearchMatches = 0
            spellingSuggestion = null
            liveSuggestions = emptyList()
            highlightTokens = emptyList()
            isSearching = false
            return
        }
        val signature = currentSearchSignature(q)
        if (!saveHistory && signature == lastSearchSignature && searchJob?.isActive != true) {
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            liveSuggestions = searchEngine.getLiveSuggestions(q)
            delay(220)
            val skeletonJob = launch {
                delay(140)
                isSearching = true
            }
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
                    limit = searchLimit,
                    searchScope = searchScope,
                    sortMode = searchSort
                )
                lastSearchSignature = signature
                searchResults = resp.results
                totalSearchMatches = resp.totalMatches
                spellingSuggestion = resp.spellingSuggestion
                highlightTokens = resp.queryTokensForHighlight
                searchDurationMs = resp.searchDurationMs
                if (resp.results.isNotEmpty() && q.trim().length >= 3) {
                    extendedStorage.addRecentSearch(q)
                }
            } finally {
                skeletonJob.cancel()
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
        searchScope = "all"
        searchSort = "relevance"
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
        if (cardDialogHadith?.first?.uniqueId == hadith.uniqueId) return
        cardDialogHadith = hadith to collectionName
    }

    fun openExplanation(hadith: Hadith, collectionName: String = "") {
        if (explanationModalVisible && explanationHadith?.uniqueId == hadith.uniqueId) return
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
        if (!explanationModalVisible) return
        explanationModalVisible = false
    }

    // ==================== Wirdi Hadithi Actions ====================

    private fun formatArabicHadithCount(count: Int): String = when (count) {
        1 -> "حديث واحد"
        2 -> "حديثان"
        in 3..10 -> "$count أحاديث"
        else -> "$count حديثاً"
    }

    fun openWirdScreen(subScreen: String = "overview") {
        wirdSubScreen = subScreen
        wirdStatsSummary = wirdStorage.computeStats()
        if (currentTab != "wird") {
            previousTab = currentTab
            currentTab = "wird"
        }
        val todayKey = wirdStorage.todayDateKey()
        val cur = wirdSessionFlow.value
        val cfg = wirdConfigFlow.value
        if (subScreen == "reader" ||
            wirdHadiths.isEmpty() ||
            cur.dateKey != todayKey ||
            cur.sourceSignature != cfg.sourceSignature
        ) {
            viewModelScope.launch { ensureTodayWirdLoaded() }
        }
    }

    fun openWirdReader() {
        wirdSubScreen = "reader"
        viewModelScope.launch {
            ensureTodayWirdLoaded()
            val todayKey = wirdStorage.todayDateKey()
            val session = wirdSessionFlow.value
            if (session.dateKey == todayKey && session.hadithUids.isNotEmpty()) {
                val curIdx = session.currentIndex.coerceIn(0, session.hadithUids.lastIndex)
                val curUid = session.hadithUids[curIdx]
                if (curUid in session.completedUids) {
                    val firstUnread = session.hadithUids.indexOfFirst { it !in session.completedUids }
                    if (firstUnread >= 0) {
                        wirdStorage.saveCurrentIndex(firstUnread, todayKey)
                    }
                }
                wirdStorage.markCurrentIndexViewed(todayKey)
            }
        }
    }

    fun refreshWirdStats() {
        wirdStatsSummary = wirdStorage.computeStats()
    }

    internal suspend fun ensureTodayWirdLoaded(
        forceRefreshSource: Boolean = false,
        dateKeyOverride: String? = null
    ) = wirdLoadMutex.withLock {
        isLoadingWird = true
        try {
            val todayKey = dateKeyOverride ?: wirdStorage.todayDateKey()
            val cfg = wirdConfigFlow.value
            val cur = wirdSessionFlow.value
            val target = cfg.dailyTarget.coerceIn(1, 200)
            val sig = cfg.sourceSignature
            val seed = todayKey.hashCode()
            val allReadUids = wirdStorage.getAllReadUids()

            val needsFullRebuild = forceRefreshSource ||
                cur.dateKey != todayKey ||
                cur.sourceSignature != sig ||
                cur.hadithUids.isEmpty()

            if (needsFullRebuild) {
                val sameContext = cur.dateKey == todayKey && cur.sourceSignature == sig
                val exclude = if (sameContext) {
                    allReadUids + cur.completedUids + cur.viewedUids
                } else {
                    allReadUids
                }
                val pickResult = searchEngine.pickWirdHadiths(
                    count = target,
                    sourceMode = cfg.sourceMode,
                    collectionId = cfg.sourceCollectionId,
                    bookKey = cfg.sourceBookKey,
                    excludeUids = exclude,
                    seed = seed
                )
                wirdStorage.saveSessionQueue(
                    dateKey = todayKey,
                    targetCount = target,
                    sourceSignature = sig,
                    queueUids = pickResult.pickedUids,
                    preserveExistingProgress = true
                )
                wirdTotalUniqueInSource = pickResult.totalUniqueInSource
                wirdRemainingUnreadInSource = pickResult.remainingUnreadAfterPick
            } else {
                val sanitized = searchEngine.sanitizeWirdQueueUids(cur.hadithUids)
                if (sanitized != cur.hadithUids) {
                    wirdStorage.replaceQueueUids(sanitized, todayKey)
                }

                if (sanitized.size < target) {
                    val needed = target - sanitized.size
                    val exclude = allReadUids + sanitized + cur.completedUids + cur.viewedUids
                    val pickResult = searchEngine.pickWirdHadiths(
                        count = needed,
                        sourceMode = cfg.sourceMode,
                        collectionId = cfg.sourceCollectionId,
                        bookKey = cfg.sourceBookKey,
                        excludeUids = exclude,
                        seed = seed + sanitized.size
                    )
                    wirdStorage.appendQueueUids(pickResult.pickedUids, todayKey)
                    wirdTotalUniqueInSource = pickResult.totalUniqueInSource
                    wirdRemainingUnreadInSource = pickResult.remainingUnreadAfterPick
                } else {
                    if (sanitized.size > maxOf(target, cur.completedUids.size)) {
                        wirdStorage.trimQueueToTarget(target, todayKey)
                    }
                    val activeSession = wirdStorage.sessionFlow.value
                    val exclude = allReadUids + activeSession.hadithUids + activeSession.viewedUids
                    val availability = searchEngine.getWirdSourceAvailability(
                        sourceMode = cfg.sourceMode,
                        collectionId = cfg.sourceCollectionId,
                        bookKey = cfg.sourceBookKey,
                        excludeUids = exclude
                    )
                    wirdTotalUniqueInSource = availability.totalUniqueInSource
                    wirdRemainingUnreadInSource = availability.remainingUnreadAfterPick
                }
            }

            val updatedUids = wirdStorage.sessionFlow.value.hadithUids
            wirdHadiths = searchEngine.getHadithsByUids(updatedUids)
            wirdStatsSummary = wirdStorage.computeStats(todayKey)

            val queueSize = wirdHadiths.size
            wirdShortageNotice = when {
                wirdTotalUniqueInSource <= 0 -> null
                queueSize == 0 ->
                    "أتممت جميع الأحاديث غير المكررة في ${cfg.sourceDisplayLabel} ($wirdTotalUniqueInSource حديثاً). يمكنك تغيير المصدر لقراءة أحاديث جديدة."
                queueSize < target ->
                    "لم يتبقَّ في ${cfg.sourceDisplayLabel} سوى ${formatArabicHadithCount(queueSize)} غير مكرر من أصل هدفك ($target)، ولن تُعاد أحاديث سبق عرضها."
                else -> null
            }
        } finally {
            isLoadingWird = false
        }
    }

    fun wirdGoToIndex(index: Int) {
        if (wirdHadiths.isEmpty()) return
        wirdStorage.saveCurrentIndex(index.coerceIn(0, wirdHadiths.lastIndex))
    }

    fun wirdNextHadith() {
        val cur = wirdSessionFlow.value.currentIndex
        if (cur < wirdHadiths.lastIndex) {
            wirdStorage.saveCurrentIndex(cur + 1)
        }
    }

    fun wirdPrevHadith() {
        val cur = wirdSessionFlow.value.currentIndex
        if (cur > 0) {
            wirdStorage.saveCurrentIndex(cur - 1)
        }
    }

    fun markCurrentWirdHadithRead() {
        if (wirdHadiths.isEmpty()) return
        val session = wirdSessionFlow.value
        val idx = session.currentIndex.coerceIn(0, wirdHadiths.lastIndex)
        val (hadith, colName) = wirdHadiths[idx]
        val todayKey = wirdStorage.todayDateKey()

        val result = wirdStorage.markHadithCompleted(
            hadithUid = hadith.uniqueId,
            collectionId = hadith.collectionId.orEmpty(),
            collectionName = colName,
            dateKey = todayKey
        )

        if (result.added) {
            extendedStorage.recordHadithRead(hadith.uniqueId, hadith.collectionId)
            repository.recordHistory(hadith, colName)
            wirdStatsSummary = wirdStorage.computeStats(todayKey)
        }

        if (result.justReachedGoal) {
            wirdCompletionDialogVisible = true
            showMessage("أتممت وردك اليومي بفضل الله (${result.completedCount}/${result.targetCount})")
        } else {
            val updated = wirdStorage.sessionFlow.value
            val nextUnreadAfter = ((idx + 1)..updated.hadithUids.lastIndex)
                .firstOrNull { updated.hadithUids[it] !in updated.completedUids }
                ?: updated.hadithUids.indexOfFirst { it !in updated.completedUids }
            if (nextUnreadAfter >= 0) {
                wirdStorage.saveCurrentIndex(nextUnreadAfter, todayKey)
            } else if (idx < updated.hadithUids.lastIndex) {
                wirdStorage.saveCurrentIndex(idx + 1, todayKey)
            }
            if (result.added) {
                if (updated.completedUids.size >= updated.hadithUids.size &&
                    updated.hadithUids.size < result.targetCount &&
                    wirdRemainingUnreadInSource == 0
                ) {
                    showMessage("أتممت جميع الأحاديث المتبقية دون تكرار (${result.completedCount} من أصل ${result.targetCount})")
                } else {
                    showMessage("تم احتساب الحديث (${result.completedCount}/${result.targetCount})")
                }
            }
        }
    }

    fun loadBooksForWirdCollection(collectionId: String?) {
        if (collectionId.isNullOrBlank()) {
            wirdAvailableBooks = emptyList()
            return
        }
        viewModelScope.launch {
            isLoadingWirdBooks = true
            try {
                wirdAvailableBooks = searchEngine.getBooksForCollection(collectionId)
            } finally {
                isLoadingWirdBooks = false
            }
        }
    }

    fun saveWirdConfig(newConfig: WirdConfig) {
        val prev = wirdConfigFlow.value
        val safeTarget = newConfig.dailyTarget.coerceIn(1, 200)
        val safeCfg = newConfig.copy(
            dailyTarget = safeTarget,
            reminderHour = newConfig.reminderHour.coerceIn(0, 23),
            reminderMinute = newConfig.reminderMinute.coerceIn(0, 59)
        )
        wirdStorage.updateConfig(safeCfg)
        extendedStorage.setDailyGoalTarget(safeTarget.coerceAtMost(50))

        if (safeCfg.reminderEnabled) {
            WirdReminderScheduler.schedule(
                getApplication(),
                safeCfg.reminderHour,
                safeCfg.reminderMinute
            )
        } else {
            WirdReminderScheduler.cancel(getApplication())
        }

        val sourceChanged = prev.sourceSignature != safeCfg.sourceSignature
        viewModelScope.launch {
            ensureTodayWirdLoaded(forceRefreshSource = sourceChanged)
        }
        showMessage("تم حفظ إعدادات الورد اليومي")
    }

    fun testWirdReminderNotification(): Boolean {
        val sent = NotificationHelper.showWirdReminderNotification(getApplication())
        showMessage(
            if (sent) "تم إرسال تجربة تذكير الورد"
            else "يرجى السماح بصلاحية الإشعارات أولاً"
        )
        return sent
    }
}
