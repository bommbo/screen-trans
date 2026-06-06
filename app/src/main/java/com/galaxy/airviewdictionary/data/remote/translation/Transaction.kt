package com.galaxy.airviewdictionary.data.remote.translation

import com.galaxy.airviewdictionary.data.remote.ai.CorrectionKitType

data class Transaction(
    val sourceLanguageCode: String? = null,
    val targetLanguageCode: String? = null,
    val sourceText: String? = null,
    val translationKitType: TranslationKitType? = null,
    val detectedLanguageCode: String? = null,
    val correctionKitType: CorrectionKitType? = null,
    val correctedText: String? = null,
    val resultText: String? = null,
    // ★ 无空格语言 WORD 模式：语义词的源文本和翻译结果
    val semanticSourceText: String? = null,
    val semanticResultText: String? = null,
) {
    override fun toString(): String {
        return "Translation(" +
                "sourceLanguageCode=$sourceLanguageCode, " +
                "targetLanguageCode=$targetLanguageCode, " +
                "sourceText=$sourceText, " +
                "translationKitType=$translationKitType, " +
                "detectedLanguageCode=$detectedLanguageCode, " +
                "correctionKitType=$correctionKitType, " +
                "correctedText=$correctedText, " +
                "resultText=$resultText, " +
                "semanticSourceText=$semanticSourceText, " +
                "semanticResultText=$semanticResultText, " +
                ")"
    }
}
