package com.bentech.parssearch.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchNormalizerTest {
    @Test
    fun arabicAndPersianLetterVariantsNormalizeEqually() {
        assertEquals(
            SearchNormalizer.normalize("كِتاب ي"),
            SearchNormalizer.normalize("کتاب ی")
        )
    }

    @Test
    fun zeroWidthNonJoinerSplitsSearchTokens() {
        assertEquals(listOf("موتور", "جستجو"), SearchNormalizer.tokens("موتور‌جستجو"))
    }

    @Test
    fun duplicateWordsAreRemovedFromTokens() {
        assertEquals(listOf("شبکه"), SearchNormalizer.tokens("شبکه شبکه"))
    }

    @Test
    fun diacriticsAndTatweelDoNotAffectSearch() {
        assertEquals(
            SearchNormalizer.normalize("الرَّحْمَٰن"),
            SearchNormalizer.normalize("الرحمن")
        )
    }

    @Test
    fun punctuationSeparatesWordsWithoutChangingTheirText() {
        assertEquals(
            listOf("شبکه", "داخلی"),
            SearchNormalizer.tokens("شبکه، داخلی!")
        )
    }

    @Test
    fun englishSearchTokensAreLowercased() {
        assertEquals(listOf("sqlite", "android"), SearchNormalizer.tokens("SQLite ANDROID"))
    }
}
