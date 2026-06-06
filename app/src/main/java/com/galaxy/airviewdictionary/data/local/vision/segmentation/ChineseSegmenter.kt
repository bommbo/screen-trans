package com.galaxy.airviewdictionary.data.local.vision.segmentation

import com.huaban.analysis.jieba.JiebaSegmenter
import com.huaban.analysis.jieba.JiebaSegmenter.SegMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ChineseSegmenter : Segmenter {

    companion object {
        @Volatile
        private var jieba: JiebaSegmenter? = null

        // 在后台线程预热，VisionRepository 注入 segmenter 时调用
        suspend fun warmUp() = withContext(Dispatchers.IO) {
            if (jieba == null) {
                jieba = JiebaSegmenter()
            }
        }

        private fun getJieba(): JiebaSegmenter {
            return jieba ?: JiebaSegmenter().also { jieba = it }
        }
    }

    override fun segment(text: String): List<SegmentedToken> {
        val tokens = getJieba().process(text, SegMode.SEARCH)
        val result = mutableListOf<SegmentedToken>()
        var searchStart = 0
        for (token in tokens) {
            val word = token.word
            val idx = text.indexOf(word, searchStart)
            if (idx >= 0) {
                result.add(SegmentedToken(word, idx, idx + word.length))
                searchStart = idx + word.length
            }
        }
        return result
    }
}
