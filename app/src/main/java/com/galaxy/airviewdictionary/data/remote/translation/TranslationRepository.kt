package com.galaxy.airviewdictionary.data.remote.translation

import com.galaxy.airviewdictionary.data.AVDRepository
import com.galaxy.airviewdictionary.data.remote.translation.azure.AzureKit
import com.galaxy.airviewdictionary.data.remote.translation.deepl.DeepLKit
import com.galaxy.airviewdictionary.data.remote.translation.goolge.GoogleMlKit
import com.galaxy.airviewdictionary.data.remote.translation.goolge.GoogleWebKit
import com.galaxy.airviewdictionary.data.remote.translation.mlkit.MlKitKit
import com.galaxy.airviewdictionary.data.remote.translation.papago.PapagoKit
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranslationRepository @Inject constructor(
    private val googleWebKit: GoogleWebKit,
    private val azureKit: AzureKit,
    private val deepLKit: DeepLKit,
    private val papagoKit: PapagoKit,
    private val mlKitKit: MlKitKit,
) : AVDRepository() {

    private val latinLanguages = setOf("en", "es", "fr", "de", "pt", "it", "ro", "nl", "sv", "no", "da", "fi", "pl", "cs", "hu", "sk", "sl")

    val supportedLanguagesAsSource: List<Language> by lazy {
        val (autoLanguages, otherLanguages) = mergeLanguages(
            googleWebKit.supportedLanguagesAsSource,
            azureKit.supportedLanguagesAsSource,
            deepLKit.supportedLanguagesAsSource,
            papagoKit.supportedLanguagesAsSource,
        ).partition { it.code.equals("auto", ignoreCase = true) }

        val userLanguageCode = Locale.getDefault().language
        if (userLanguageCode in latinLanguages) {
            autoLanguages + otherLanguages.sorted()
        } else {
            val (noDisplayNames, regularLanguages) = otherLanguages.partition { language ->
                language.code.uppercase() in Language.noDisplayNameList
            }
            autoLanguages + regularLanguages.sorted() + noDisplayNames.sorted()
        }
    }

    val supportedLanguagesAsTarget: List<Language> by lazy {
        val mergedLanguages = mergeLanguages(
            googleWebKit.supportedLanguagesAsTarget,
            azureKit.supportedLanguagesAsTarget,
            deepLKit.supportedLanguagesAsTarget,
            azureKit.supportedLanguagesAsTarget,
            papagoKit.supportedLanguagesAsTarget,
        )

        val userLanguageCode = Locale.getDefault().language
        if (userLanguageCode in latinLanguages) {
            mergedLanguages.sorted()
        } else {
            val (noDisplayNames, regularLanguages) = mergedLanguages.partition { language ->
                language.code.uppercase() in Language.noDisplayNameList
            }
            regularLanguages.sorted() + noDisplayNames.sorted()
        }
    }

    fun getSupportedLanguages(kitType: TranslationKitType): List<Language> {
        val languages = when (kitType) {
            TranslationKitType.ML_KIT -> googleWebKit.supportedLanguagesAsSource + googleWebKit.supportedLanguagesAsTarget
            TranslationKitType.GOOGLE -> googleWebKit.supportedLanguagesAsSource + googleWebKit.supportedLanguagesAsTarget
            TranslationKitType.AZURE -> azureKit.supportedLanguagesAsSource + azureKit.supportedLanguagesAsTarget
            TranslationKitType.DEEPL -> deepLKit.supportedLanguagesAsSource + deepLKit.supportedLanguagesAsTarget
            TranslationKitType.PAPAGO -> papagoKit.supportedLanguagesAsSource + papagoKit.supportedLanguagesAsTarget
        }
        return languages
            .distinctBy { it.code.uppercase() }
            .sortedBy { it.displayName }
    }

    fun getSupportedSourceLanguage(code: String): Language {
        return supportedLanguagesAsSource.find { it.code.equals(code, ignoreCase = true) } ?: Language(code)
    }

    fun getSupportedTargetLanguage(code: String): Language {
        return supportedLanguagesAsTarget.find { it.code.equals(code, ignoreCase = true) } ?: Language(code)
    }

    private fun mergeLanguages(vararg lists: List<Language>): List<Language> {
        val combinedList = lists.flatMap { it }
        val languageMap = mutableMapOf<String, Language>()

        for (language in combinedList) {
            if (languageMap.containsKey(language.code.uppercase())) {
                val existingLanguage: Language? = languageMap[language.code.uppercase()]
                existingLanguage?.let {
                    val mergedSupportKitTypes = (existingLanguage.supportKitTypes + language.supportKitTypes).distinct().toMutableList()
                    languageMap[language.code.uppercase()] = Language(existingLanguage.code).apply { supportKitTypes.addAll(mergedSupportKitTypes) }
                }
            } else {
                languageMap[language.code.uppercase()] = language
            }
        }

        return languageMap.values.toList()
    }

    private fun getTranslationKit(kitType: TranslationKitType): TranslationKit {
        return when (kitType) {
            TranslationKitType.ML_KIT -> googleWebKit  // fallback용, 실제로는 request()에서 직접 처리
            TranslationKitType.GOOGLE -> googleWebKit
            TranslationKitType.DEEPL -> deepLKit
            TranslationKitType.AZURE -> azureKit
            TranslationKitType.PAPAGO -> papagoKit
        }
    }

    fun isSupportedAsSource(kitType: TranslationKitType, code: String, targetLanguageCode: String): Boolean {
        return when (kitType) {
            TranslationKitType.ML_KIT -> true
            TranslationKitType.GOOGLE -> googleWebKit.isSupportedAsSource(code, targetLanguageCode)
            TranslationKitType.AZURE -> azureKit.isSupportedAsSource(code, targetLanguageCode)
            TranslationKitType.DEEPL -> deepLKit.isSupportedAsSource(code, targetLanguageCode)
            TranslationKitType.PAPAGO -> papagoKit.isSupportedAsSource(code, targetLanguageCode)
        }
    }

    fun isSupportedAsTarget(kitType: TranslationKitType, code: String, sourceLanguageCode: String): Boolean {
        return when (kitType) {
            TranslationKitType.ML_KIT -> true
            TranslationKitType.GOOGLE -> googleWebKit.isSupportedAsTarget(code, sourceLanguageCode)
            TranslationKitType.AZURE -> azureKit.isSupportedAsTarget(code, sourceLanguageCode)
            TranslationKitType.DEEPL -> deepLKit.isSupportedAsTarget(code, sourceLanguageCode)
            TranslationKitType.PAPAGO -> papagoKit.isSupportedAsTarget(code, sourceLanguageCode)
        }
    }

    fun isLanguageSwappable(sourceLanguageCode: String, targetLanguageCode: String, kitType: TranslationKitType): Boolean {
        return when (kitType) {
            TranslationKitType.ML_KIT -> true
            TranslationKitType.GOOGLE -> googleWebKit.isLanguageSwappable(sourceLanguageCode, targetLanguageCode)
            TranslationKitType.DEEPL -> deepLKit.isLanguageSwappable(sourceLanguageCode, targetLanguageCode)
            TranslationKitType.AZURE -> azureKit.isLanguageSwappable(sourceLanguageCode, targetLanguageCode)
            TranslationKitType.PAPAGO -> papagoKit.isLanguageSwappable(sourceLanguageCode, targetLanguageCode)
        }
    }

    suspend fun request(
        translationKitType: TranslationKitType,
        sourceLanguageCode: String,
        targetLanguageCode: String,
        sourceText: String,
        correctedText: String? = null,
    ): TranslationResponse {

        // ML Kit 직접 처리
        if (translationKitType == TranslationKitType.ML_KIT) {
            val localResult = mlKitKit.translate(
                sourceLanguageCode = sourceLanguageCode,
                targetLanguageCode = targetLanguageCode,
                text = correctedText ?: sourceText
            )
            if (localResult != null) {
                return TranslationResponse.Success(
                    Transaction(
                        sourceLanguageCode = sourceLanguageCode,
                        targetLanguageCode = targetLanguageCode,
                        sourceText = correctedText ?: sourceText,
                        translationKitType = translationKitType,
                        detectedLanguageCode = sourceLanguageCode,
                        correctionKitType = null,
                        correctedText = null,
                        resultText = localResult,
                    )
                )
            }
            // 실패 시 Google 폴백
            return googleWebKit.request(
                sourceLanguageCode,
                targetLanguageCode,
                correctedText ?: sourceText
            )
        }

        // 기존 클라우드 번역 로직
        val translationKit: TranslationKit = getTranslationKit(translationKitType)
        if (translationKit is GoogleMlKit) {
            return googleWebKit.request(
                sourceLanguageCode,
                targetLanguageCode,
                correctedText ?: sourceText
            )
        }

        return translationKit.request(
            sourceLanguageCode,
            targetLanguageCode,
            correctedText ?: sourceText
        )
    }

    override fun onZeroReferences() {
    }
}
