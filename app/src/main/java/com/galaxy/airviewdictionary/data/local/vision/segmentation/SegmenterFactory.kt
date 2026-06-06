package com.galaxy.airviewdictionary.data.local.vision.segmentation

import com.galaxy.airviewdictionary.data.remote.translation.Language

object SegmenterFactory {
    fun create(languageCode: String): Segmenter {
        return if (Language.isNonSpacingLanguage(languageCode)) {
            ChineseSegmenter()
        } else {
            DefaultSegmenter()
        }
    }
}
