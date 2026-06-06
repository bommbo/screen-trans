package com.galaxy.airviewdictionary.data.local.vision.model

import android.graphics.Rect
import com.galaxy.airviewdictionary.data.local.vision.WritingDirection
import com.galaxy.airviewdictionary.extensions._unionWith
import java.text.BreakIterator
import java.util.Locale
import timber.log.Timber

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

    private var _sentences: List<Sentence>? = null
    val sentences: List<Sentence>
    get() {
        if (_sentences == null) {
            _sentences = toSentences()
        }
        return _sentences!!
    }

    /**
     * lines의 모든 Line 높이의 평균을 반환
     */
    fun averageLineHeight(): Double {
        return if (lines.isEmpty()) {
            0.0
        } else {
            lines.map { it.fontHeight }.average()
        }
    }

    /**
     * 모든 Line이 줄바꿈 방향에서 겹치는지 확인 (모든 Line 이 하나의 행을 이루는지 확인)
     */
    fun areAllInLine(): Boolean {
        for (i in lines.indices) {
            for (j in i + 1 until lines.size) {
                if (!lines[i].isLineReturnDirectionOverlaps(lines[j])) {
                    return false
                }
            }
        }
        return true
    }

    /**
     * BreakIterator 를 이용하여 문장을 분리한다.
     * Mr./Dr./e.g. 등 약어의 마침표를 문장 끝으로 오인하지 않는다.
     */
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

		// Step 2: BreakIterator 分句
		val iterator = BreakIterator.getSentenceInstance(locale)
		iterator.setText(sb.toString())

		// Step 3: 收集原始边界
		val rawBoundaries = mutableListOf<Pair<Int, Int>>()
		var start = iterator.first()
		var end = iterator.next()
		while (end != BreakIterator.DONE) {
			rawBoundaries.add(start to end)
			start = end
			end = iterator.next()
		}

		// Step 4: 合并不完整片段
		// 判断条件：词数 <= 2，且最后一个词是单字母缩写（W. H.）或已知缩写（Mr. Ms. Dr. 等）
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
				// 连续合并：W. H. Auden 这类多级缩写
				var mergedEnd = rawBoundaries[i + 1].second
				var j = i + 1
				while (j < rawBoundaries.size - 1 && isIncompleteFragment(sb.substring(rawBoundaries[j].first, rawBoundaries[j].second))) {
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

		// Step 5: 映射回 Word/Line 结构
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
        return "Paragraph(boundingBox=$boundingBox, representation='$representation', lines=${lines.joinToString(separator = "\n", prefix = "[", postfix = "]") { it.toString() }})"
    }
}
