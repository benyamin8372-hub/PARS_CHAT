package com.bentech.parssearch.data

import java.util.Locale

object SearchNormalizer {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670]")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val spaces = Regex("\\s+")

    fun normalize(value: String): String = spaces
        .replace(
            diacritics.replace(
                value.lowercase(Locale.ROOT)
                    .replace('ي', 'ی')
                    .replace('ى', 'ی')
                    .replace('ك', 'ک')
                    .replace('ـ', ' ')
                    .replace('\u200c', ' '),
                ""
            ),
            " "
        )
        .trim()

    fun tokens(value: String): List<String> =
        separators.split(normalize(value)).filter { it.length > 1 }.distinct()
}
