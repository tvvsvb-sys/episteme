package com.aryan.reader.shared.pdf

import kotlin.math.roundToInt

/** How much thicker the start of a word gets, as a share of the height of its line. */
enum class SharedBoldStrength(val id: String, val weight: Float) {
    LIGHT("light", 0.025f),
    MEDIUM("medium", 0.045f),
    STRONG("strong", 0.062f),
    EXTRA_STRONG("extra_strong", 0.08f);

    companion object {
        fun fromId(id: String?): SharedBoldStrength = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/** Bold word starts, which some people find easier to read. [amount] is the part of each word that turns bold. */
data class SharedBoldWordStarts(
    val isOn: Boolean = false,
    val strength: SharedBoldStrength = SharedBoldStrength.MEDIUM,
    val amount: Float = DEFAULT_AMOUNT,
) {
    companion object {
        const val DEFAULT_AMOUNT = 0.45f
        val AmountRange = 0.2f..0.8f
    }
}

/** At least one letter is bold and at least one stays plain. */
internal fun boldLetterCount(wordLength: Int, amount: Float): Int =
    (wordLength * amount).roundToInt().coerceIn(1, wordLength - 1)

private const val SOFT_HYPHEN = '\u00AD'
private const val CURLY_APOSTROPHE = '\u2019'

private fun Char.isCombiningMark(): Boolean =
    category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK || category == CharCategory.ENCLOSING_MARK

/** Scripts written without spaces, where the start of a word cannot be told. */
private fun Char.isWrittenWithoutSpaces(): Boolean = code in 0x0E00..0x0EFF || code in 0x1000..0x109F ||
    code in 0x1780..0x17FF || code in 0x3040..0x30FF || code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF

/** The parts of [text] to thicken, as index ranges. */
fun boldWordStartRanges(text: String, amount: Float): List<IntRange> = buildList {
    var index = 0
    while (index < text.length) {
        if (!text[index].isLetter()) {
            index++
            continue
        }
        val start = index
        while (index < text.length) {
            val char = text[index]
            if (!char.isLetter() && !char.isCombiningMark() && char != '\'' && char != CURLY_APOSTROPHE && char != SOFT_HYPHEN) break
            index++
        }
        val length = index - start
        if (length < 2 || (start until index).any { text[it].isWrittenWithoutSpaces() }) continue
        add(start until start + boldLetterCount(length, amount))
    }
}
