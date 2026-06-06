package com.galaxy.airviewdictionary.data.local.vision.segmentation

interface Segmenter {
    fun segment(text: String): List<SegmentedToken>
}

data class SegmentedToken(
    val text: String,
    val startIndex: Int,
    val endIndex: Int
)
