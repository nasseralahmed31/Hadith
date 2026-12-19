package com.example.mishkat.data.local

data class WirdConfig(
    val dailyTarget: Int = 10,
    val sourceMode: String = "all", // "all", "collection", "book"
    val sourceCollectionId: String? = null,
    val sourceCollectionName: String? = null,
    val sourceBookKey: String? = null,
    val sourceBookName: String? = null,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0
) {
    val sourceSignature: String
        get() = when (sourceMode) {
            "collection" -> "collection:${sourceCollectionId.orEmpty()}"
            "book" -> "book:${sourceCollectionId.orEmpty()}:${sourceBookKey.orEmpty()}"
            else -> "all"
        }

    val sourceDisplayLabel: String
        get() = when (sourceMode) {
            "collection" -> sourceCollectionName?.takeIf { it.isNotBlank() } ?: "مصنف محدد"
            "book" -> buildString {
                if (!sourceCollectionName.isNullOrBlank()) {
                    append(sourceCollectionName)
                    append(" · ")
                }
                append(sourceBookName?.takeIf { it.isNotBlank() } ?: "كتاب محدد")
            }
            else -> "جميع المصنفات"
        }
}

data class WirdReadEntry(
    val hadithUid: String,
    val collectionId: String,
    val collectionName: String,
    val dateKey: String,
    val timestamp: Long
)

data class WirdDailySession(
    val dateKey: String = "",
    val targetCount: Int = 10,
    val hadithUids: List<String> = emptyList(),
    val completedUids: List<String> = emptyList(),
    val viewedUids: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val goalCompleted: Boolean = false,
    val sourceSignature: String = "all"
) {
    fun completedCountFor(todayKey: String): Int =
        if (dateKey == todayKey) completedUids.size else 0

    fun remainingCountFor(todayKey: String, target: Int): Int =
        (target - completedCountFor(todayKey)).coerceAtLeast(0)

    fun progressFractionFor(todayKey: String, target: Int): Float {
        if (target <= 0) return 0f
        return (completedCountFor(todayKey).toFloat() / target.toFloat()).coerceIn(0f, 1f)
    }

    fun isCompletedToday(uid: String, todayKey: String): Boolean =
        dateKey == todayKey && uid in completedUids
}

data class WirdPickResult(
    val pickedUids: List<String> = emptyList(),
    val totalUniqueInSource: Int = 0,
    val remainingUnreadBeforePick: Int = 0,
    val remainingUnreadAfterPick: Int = 0
)

data class WirdMarkResult(
    val added: Boolean,
    val justReachedGoal: Boolean,
    val completedCount: Int,
    val targetCount: Int
)

data class WirdDayPoint(
    val dateKey: String,
    val label: String,
    val count: Int,
    val metGoal: Boolean
)

data class WirdStatsSummary(
    val totalRead: Int = 0,
    val todayRead: Int = 0,
    val weekRead: Int = 0,
    val monthRead: Int = 0,
    val dailyAverage: Float = 0f,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val completedDateKeys: Set<String> = emptySet(),
    val dailyCounts: Map<String, Int> = emptyMap(),
    val last7Days: List<WirdDayPoint> = emptyList()
)
