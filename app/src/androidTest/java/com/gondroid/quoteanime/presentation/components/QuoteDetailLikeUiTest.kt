package com.gondroid.quoteanime.presentation.components

import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gondroid.quoteanime.domain.model.Quote
import com.gondroid.quoteanime.ui.theme.QuoteAnimeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuoteDetailLikeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var likes = 0

    private fun setContent(isFavorite: Boolean) = composeRule.setContent {
        QuoteAnimeTheme {
            QuoteDetailContent(
                quote = Quote(id = "1", quote = "Q", author = "A", anime = "N", isFavorite = isFavorite),
                onLike = { likes++ }
            )
        }
    }

    @Test
    fun doubleTapLikesTheQuote() {
        setContent(isFavorite = false)
        composeRule.onRoot().performTouchInput { doubleClick() }
        composeRule.runOnIdle { assertEquals(1, likes) }
    }

    @Test
    fun doubleTapOnAFavoriteNeverRemovesIt() {
        setContent(isFavorite = true)
        composeRule.onRoot().performTouchInput { doubleClick() }
        composeRule.runOnIdle { assertEquals(0, likes) }
    }

    @Test
    fun singleTapDoesNothing() {
        setContent(isFavorite = false)
        composeRule.onRoot().performClick()
        composeRule.runOnIdle { assertEquals(0, likes) }
    }
}
