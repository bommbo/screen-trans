package com.galaxy.airviewdictionary.data.local.vision.model

import android.graphics.Rect
import com.galaxy.airviewdictionary.data.local.vision.WritingDirection
import com.galaxy.airviewdictionary.data.local.vision.segmentation.DefaultSegmenter
import com.galaxy.airviewdictionary.data.local.vision.segmentation.Segmenter
import com.galaxy.airviewdictionary.extensions._unionWith
import java.text.BreakIterator
import java.util.Locale
import timber.log.Timber

/**
 * 语义词：由分词器产生，对应一组连续的 Char
 */
data class SemanticWord(
    val text: String,
    val chars: List<Char>,
    val boundingBox: Rect
)

/**
 * 어러 개의 [Line] 으로 이루어진 문단
 */
data class Paragraph(
    val lines: MutableList<Line>,
    override val writingDirection: WritingDirection
) : VisionText {

    private var boundingBoxCache: Rect? = null
    private var linesHashCodeCache: Int? = null

    override val boundingBox: Rect
        get() {
            val currentWordsHashCode = lines.hashCode()
            if (boundingBoxCache == null || linesHashCodeCache != currentWordsHashCode) {
                boundingBoxCache = if (lines.isEmpty()) {
                    Rect()
                } else {
                    lines.map { it.boundingBox }.reduce { acc, rect -> acc._unionWith(rect) }
                }
                linesHashCodeCache = currentWordsHashCode
            }
            return boundingBoxCache!!
        }

    override val representation: String
        get() = lines.joinToString(separator = " ") { it.representation }

    override val fontHeight: Double
        get() = lines.map { it.fontHeight }.average()

    /**
     * 복수의 Line 들이 하나의 행을 이루는 것이 있는지의 여부
     */
    var hasParallelLines = false

    /**
     * BreakIterator 분句용 Locale. VisionRepository 에서 주입한다.
     */
    var locale: Locale = Locale.getDefault()

    /**
     * 分词器，VisionRepository 注入
     * 无空格语言用 ChineseSegmenter，其余用 DefaultSegmenter
     */
    var segmenter: Segmenter = DefaultSegmenter()

    private var _sentences: List<Sentence>? = null
    val sentences: List<Sentence>
        get() {
            if (_sentences == null) {
                _sentences = toSentences()
            }
            return _sentences!!
        }

    /**
     * 语义词懒加载
     * 构建逻辑：
     *   1. 把所有 Word 的 Char 拼成文本，记录每个 Char 的字符偏移
     *   2. 用 segmenter 分词
     *   3. 每个 token 按偏移找回对应 Char 列表，合并 boundingBox
     */
    val semanticWords: List<SemanticWord> by lazy {
        val allWords = lines.flatMap { it.words }

        data class CharRef(val char: Char, val offset: Int)

        val sb = StringBuilder()
        val charRefs = mutableListOf<CharRef>()
        for (word in allWords) {
            for (char in word.chars) {
                charRefs.add(CharRef(char, sb.length))
                sb.append(char.representation)
            }
            sb.append(" ") // word 间空格，和 representation 保持一致
        }

        val tokens = segmenter.segment(sb.toString())

        tokens.mapNotNull { token ->
            val matchedChars = charRefs
                .filter { ref -> ref.offset >= token.startIndex && ref.offset < token.endIndex }
                .map { it.char }
            if (matchedChars.isEmpty()) null
            else SemanticWord(
                text = token.text,
                chars = matchedChars,
                boundingBox = matchedChars
                    .map { it.boundingBox }
                    .reduce { acc, rect -> acc._unionWith(rect) }
            )
        }
    }

    /**
     * lines의 모든 Line 높이의 평균을 반환
     */
    fun averageLineHeight(): Double {
        return if (lines.isEmpty()) 0.0
        else lines.map { it.fontHeight }.average()
    }

    /**
     * 모든 Line이 줄바꿈 방향에서 겹치는지 확인
     */
    fun areAllInLine(): Boolean {
        for (i in lines.indices) {
            for (j in i + 1 until lines.size) {
                if (!lines[i].isLineReturnDirectionOverlaps(lines[j])) return false
            }
        }
        return true
    }

    private fun toSentences(): List<Sentence> {
        data class WordRef(val word: Word, val line: Line, val start: Int, val end: Int)

        val sb = StringBuilder()
        val wordRefs = mutableListOf<WordRef>()
        for (line in lines) {
            for (word in line.words) {
                val start = sb.length
                sb.append(word.representation)
                wordRefs.add(WordRef(word, line, start, sb.length))
                sb.append(" ")
            }
        }

        val iterator = BreakIterator.getSentenceInstance(locale)
        iterator.setText(sb.toString())

        val rawBoundaries = mutableListOf<Pair<Int, Int>>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            rawBoundaries.add(start to end)
            start = end
            end = iterator.next()
        }

        val knownAbbreviations = setOf(
            "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs", "etc", "no", "vol",
            "jan", "feb", "mar", "apr", "aug", "sep", "oct", "nov", "dec"
        )

        fun isIncompleteFragment(fragment: String): Boolean {
            val words = fragment.trim().split(" ").filter { it.isNotEmpty() }
            if (words.size > 2) return false
            val lastWord = words.lastOrNull() ?: return false
            val isSingleLetterAbbr = lastWord.matches(Regex("[A-Z]\\."))
            val isKnownAbbr = lastWord.trimEnd('.').lowercase() in knownAbbreviations
            return isSingleLetterAbbr || isKnownAbbr
        }

        val mergedBoundaries = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < rawBoundaries.size) {
            val (s, e) = rawBoundaries[i]
            val fragment = sb.substring(s, e)
            if (isIncompleteFragment(fragment) && i + 1 < rawBoundaries.size) {
                var mergedEnd = rawBoundaries[i + 1].second
                var j = i + 1
                while (j < rawBoundaries.size - 1 &&
                    isIncompleteFragment(sb.substring(rawBoundaries[j].first, rawBoundaries[j].second))
                ) {
                    j++
                    mergedEnd = rawBoundaries[j].second
                }
                mergedBoundaries.add(s to mergedEnd)
                i = j + 1
            } else {
                mergedBoundaries.add(s to e)
                i++
            }
        }

        val sentences = mutableListOf<Sentence>()
        for ((rangeStart, rangeEnd) in mergedBoundaries) {
            val refs = wordRefs.filter { it.start >= rangeStart && it.end <= rangeEnd }
            if (refs.isNotEmpty()) {
                val sentenceLines = refs
                    .groupBy { it.line }
                    .entries
                    .sortedBy { lines.indexOf(it.key) }
                    .map { (originalLine, lineRefs) ->
                        Line(lineRefs.map { it.word }.toMutableList(), writingDirection).also {
                            it.fontColor = originalLine.fontColor
                            it.backgroundColor = originalLine.backgroundColor
                        }
                    }
                    .toMutableList()
                sentences.add(Sentence(sentenceLines, writingDirection, fontHeight))
            }
        }

        return sentences.ifEmpty { listOf(Sentence(lines, writingDirection, fontHeight)) }
    }

    override fun toString(): String {
        return "Paragraph(boundingBox=$boundingBox, representation='$representation', lines=${
            lines.joinToString(separator = "\n", prefix = "[", postfix = "]") { it.toString() }
        })"
    }
}
