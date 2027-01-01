package com.gondroid.quoteanime.presentation.catalog

import com.gondroid.quoteanime.domain.model.AnimeSummary
import com.gondroid.quoteanime.domain.model.Quote

data class CatalogUiState(
    val selectedFilter: CatalogFilter? = null,   // null = Selector view
    val selectedQuote: Quote? = null,            // non-null = Detail view
    val quotes: List<Quote> = emptyList(),
    val animes: List<AnimeSummary>? = null,      // null = not loaded yet
    val isLoading: Boolean = false,
    val isPremium: Boolean = false
) {
    val isEmpty: Boolean get() = !isLoading && quotes.isEmpty()
}
