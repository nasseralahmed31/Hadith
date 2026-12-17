package com.example.mishkat.data.ai

data class WordMeaningExplanation(
    val hadithUid: String,
    val word: String,
    val normalizedWord: String,
    val vocalizedWord: String,
    val root: String,
    val partOfSpeech: String,
    val lexicalMeaning: String,
    val contextualMeaning: String,
    val scholarlyNote: String,
    val relatedTerms: List<String>,
    val generatedAt: Long = System.currentTimeMillis()
)

sealed interface WordMeaningUiState {
    data object Idle : WordMeaningUiState
    data class Loading(val word: String) : WordMeaningUiState
    data class Success(
        val explanation: WordMeaningExplanation,
        val fromCache: Boolean
    ) : WordMeaningUiState
    data class Error(
        val word: String,
        val message: String
    ) : WordMeaningUiState
}
