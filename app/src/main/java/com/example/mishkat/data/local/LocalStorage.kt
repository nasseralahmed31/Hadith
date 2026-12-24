package com.example.mishkat.data.local

import android.content.Context
import com.example.mishkat.data.local.userdb.UserDataRepository
import com.example.mishkat.data.local.userdb.removeFavoriteDb
import com.example.mishkat.data.local.userdb.saveFavoriteDb
import kotlinx.coroutines.flow.StateFlow

data class SavedHadithRecord(
    val id: String,
    val collectionName: String,
    val hadithJson: String,
    val savedAt: Long
)

/**
 * Compatibility facade over [UserDataRepository] (SQLite `favorites` table).
 * Preserves existing API while keeping a single source of truth in SQLite.
 */
class LocalStorage(
    private val userRepo: UserDataRepository
) {
    constructor(context: Context) : this(UserDataRepository(context))

    val savedFlow: StateFlow<List<SavedHadithRecord>> = userRepo.favoritesFlow

    fun saveHadith(id: String, collectionName: String, hadithJson: String) {
        if (id.isBlank()) return
        userRepo.saveFavoriteDb(SavedHadithRecord(id, collectionName, hadithJson, System.currentTimeMillis()))
    }

    fun removeSaved(id: String) {
        userRepo.removeFavoriteDb(id)
    }

    fun isSaved(id: String): Boolean {
        return userRepo.favoritesFlow.value.any { it.id == id }
    }
}
