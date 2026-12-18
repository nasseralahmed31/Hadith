package com.example.mishkat.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class SavedHadithRecord(
    val id: String,
    val collectionName: String,
    val hadithJson: String,
    val savedAt: Long
)

class LocalStorage(context: Context) {
    private val gson = Gson()
    private val savedFile = File(context.filesDir, "saved_hadiths.json")

    private val _savedFlow = MutableStateFlow<List<SavedHadithRecord>>(loadSaved())
    val savedFlow: StateFlow<List<SavedHadithRecord>> = _savedFlow.asStateFlow()

    private fun loadSaved(): List<SavedHadithRecord> {
        return try {
            if (savedFile.exists()) {
                val json = savedFile.readText()
                val type = object : TypeToken<List<SavedHadithRecord>>() {}.type
                gson.fromJson(json, type) ?: emptyList()
            } else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveHadith(id: String, collectionName: String, hadithJson: String) {
        val list = loadSaved().toMutableList()
        list.removeAll { it.id == id }
        list.add(0, SavedHadithRecord(id, collectionName, hadithJson, System.currentTimeMillis()))
        try {
            savedFile.writeText(gson.toJson(list))
            _savedFlow.value = list
        } catch (e: Exception) {}
    }

    fun removeSaved(id: String) {
        val list = loadSaved().toMutableList()
        list.removeAll { it.id == id }
        try {
            savedFile.writeText(gson.toJson(list))
            _savedFlow.value = list
        } catch (e: Exception) {}
    }

    fun isSaved(id: String): Boolean {
        return loadSaved().any { it.id == id }
    }
}
