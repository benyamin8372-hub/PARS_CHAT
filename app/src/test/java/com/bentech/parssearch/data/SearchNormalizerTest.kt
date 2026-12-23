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
}
