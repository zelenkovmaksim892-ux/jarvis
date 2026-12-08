package com.jarvis.assistant.voice

import android.content.Context
import java.util.Locale

/** Wake phrases are converted to the English phoneme spelling expected by the bundled keyword model. */
object WakePhrase {
    const val DEFAULT = "Jarvis"
    const val RUSSIAN_DEFAULT = "ДЖАРВИС"

    private val valid = Regex("[A-Za-zА-Яа-яЁё]+(?: [A-Za-zА-Яа-яЁё]+)*")
    private val cyrillic = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ы' to "y", 'э' to "e", 'ю' to "yu",
        'я' to "ya",
    )

    fun normalize(text: String) = text.trim().replace(Regex("\\s+"), " ")
    fun isValid(text: String) = text.length in 1..40 && valid.matches(normalize(text))

    /** Transliterate Russian wake phrases into a spelling understood by the English keyword model. */
    fun toModelPhrase(phrase: String): String {
        val source = normalize(phrase).lowercase(Locale.ROOT)
        val result = StringBuilder()
        var index = 0
        while (index < source.length) {
            if (source.startsWith("дж", index)) {
                result.append('j')
                index += 2
                continue
            }
            if (source.startsWith("дз", index)) {
                result.append('z')
                index += 2
                continue
            }
            val char = source[index]
            when (char) {
                ' ' -> result.append(' ')
                'ь', 'ъ' -> Unit
                else -> result.append(cyrillic[char] ?: char)
            }
            index++
        }
        return result.toString().uppercase(Locale.ROOT)
    }

    /** Highest-scoring segmentation, as used by the model's SentencePiece unigram tokenizer. */
    fun keyword(context: Context, phrase: String): String {
        require(isValid(phrase))
        val scores = context.assets.open("wake-pieces.txt").bufferedReader().useLines { lines ->
            lines.associate { it.substringBefore(' ') to it.substringAfter(' ').toFloat() }
        }
        val pieces = toModelPhrase(phrase).split(' ').flatMap { word ->
            val input = "▁$word"
            val best = FloatArray(input.length + 1) { Float.NEGATIVE_INFINITY }
            val previous = IntArray(input.length + 1)
            best[0] = 0f
            for (end in 1..input.length) {
                for (start in 0 until end) {
                    val score = scores[input.substring(start, end)] ?: continue
                    if (best[start] + score > best[end]) {
                        best[end] = best[start] + score
                        previous[end] = start
                    }
                }
            }
            check(best.last().isFinite()) { "Wake phrase is not supported by the installed keyword model" }
            val tokens = mutableListOf<String>()
            var end = input.length
            while (end > 0) {
                val start = previous[end]
                tokens += input.substring(start, end)
                end = start
            }
            tokens.asReversed()
        }
        return pieces.joinToString(" ") + " :2.0 #0.1 @CUSTOM"
    }
}
