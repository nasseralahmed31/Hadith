package com.example.mishkat.data.ai

data class HadithVocabItem(
    val word: String,
    val root: String = "",
    val meaning: String
)

data class HadithAiExplanation(
    val hadithUid: String,
    val title: String,
    val generalExplanation: String,
    val contextAndOccasion: String,
    val vocabulary: List<HadithVocabItem> = emptyList(),
    val benefits: List<String> = emptyList(),
    val practicalGuidance: List<String> = emptyList(),
    val scholarlySummary: String = "",
    val generatedAt: Long = System.currentTimeMillis()
)

sealed interface HadithAiUiState {
    data object Idle : HadithAiUiState
    data class Loading(val hadithTitle: String) : HadithAiUiState
    data class Success(
        val explanation: HadithAiExplanation,
        val fromCache: Boolean
    ) : HadithAiUiState
    data class Error(val message: String) : HadithAiUiState
}
