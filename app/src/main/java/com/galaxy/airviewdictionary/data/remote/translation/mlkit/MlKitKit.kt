package com.galaxy.airviewdictionary.data.remote.translation.mlkit

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MlKitKit @Inject constructor() {

    suspend fun translate(
        sourceLanguageCode: String,
        targetLanguageCode: String,
        text: String
    ): String? {
        val sourceLang = mapToMlKitTag(sourceLanguageCode) ?: return null
        val targetLang = mapToMlKitTag(targetLanguageCode) ?: return null

        if (sourceLang == targetLang) return text

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()
        val translator = Translation.getClient(options)

        return try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()
            translator.translate(text).await()
        } catch (e: Exception) {
            null
        } finally {
            translator.close()
        }
    }

    suspend fun isModelDownloaded(languageCode: String): Boolean {
        val mlKitTag = mapToMlKitTag(languageCode) ?: return false
        return try {
            val model = TranslateRemoteModel.Builder(mlKitTag).build()
            RemoteModelManager.getInstance()
                .isModelDownloaded(model)
                .await()
        } catch (e: Exception) {
            false
        }
    }

    suspend fun downloadModel(languageCode: String) {
        val mlKitTag = mapToMlKitTag(languageCode) ?: return
        val model = TranslateRemoteModel.Builder(mlKitTag).build()
        val conditions = DownloadConditions.Builder().build()
        RemoteModelManager.getInstance()
            .download(model, conditions)
            .await()
    }

    private fun mapToMlKitTag(languageCode: String): String? {
        return when {
            languageCode.startsWith("zh") -> TranslateLanguage.CHINESE
            languageCode.startsWith("en") -> TranslateLanguage.ENGLISH
            languageCode.startsWith("ja") -> TranslateLanguage.JAPANESE
            languageCode.startsWith("ko") -> TranslateLanguage.KOREAN
            languageCode.startsWith("fr") -> TranslateLanguage.FRENCH
            languageCode.startsWith("de") -> TranslateLanguage.GERMAN
            languageCode.startsWith("es") -> TranslateLanguage.SPANISH
            languageCode.startsWith("ru") -> TranslateLanguage.RUSSIAN
            languageCode.startsWith("ar") -> TranslateLanguage.ARABIC
            languageCode.startsWith("pt") -> TranslateLanguage.PORTUGUESE
            languageCode.startsWith("it") -> TranslateLanguage.ITALIAN
            languageCode.startsWith("th") -> TranslateLanguage.THAI
            languageCode.startsWith("vi") -> TranslateLanguage.VIETNAMESE
            languageCode.startsWith("id") -> TranslateLanguage.INDONESIAN
            languageCode == "auto" -> null
            else -> null
        }
    }
}
