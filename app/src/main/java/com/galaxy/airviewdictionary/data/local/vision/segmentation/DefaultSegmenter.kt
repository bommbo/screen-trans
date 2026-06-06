package com.galaxy.airviewdictionary.data.local.vision.segmentation

class DefaultSegmenter : Segmenter {
    override fun segment(text: String): List<SegmentedToken> {
        val result = mutableListOf<SegmentedToken>()
        var i = 0
        for (word in text.split(" ")) {
            if (word.isNotEmpty()) {
                result.add(SegmentedToken(word, i, i + word.length))
            }
            i += word.length + 1
        }
        return result
    }
}
