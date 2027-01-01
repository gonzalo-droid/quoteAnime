package com.gondroid.quoteanime.presentation.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gondroid.quoteanime.domain.model.AnimeSummary
import com.gondroid.quoteanime.domain.model.Quote
import com.gondroid.quoteanime.domain.model.animeSummaries
import com.gondroid.quoteanime.domain.usecase.GetAllQuotesUseCase
import com.gondroid.quoteanime.domain.usecase.GetFavoriteQuotesUseCase
import com.gondroid.quoteanime.domain.usecase.GetQuotesByCategoryUseCase
import com.gondroid.quoteanime.domain.usecase.ObservePremiumStatusUseCase
import com.gondroid.quoteanime.domain.usecase.ToggleFavoriteUseCase
import com.gondroid.quoteanime.presentation.ads.ShareInterstitialManager
import com.gondroid.quoteanime.presentation.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CatalogViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getAllQuotes: GetAllQuotesUseCase,
    private val getQuotesByCategory: GetQuotesByCategoryUseCase,
    private val getFavoriteQuotes: GetFavoriteQuotesUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
    private val observePremiumStatus: ObservePremiumStatusUseCase,
    val shareInterstitialManager: ShareInterstitialManager
) : ViewModel() {

    // If launched from Home with a categoryId, jump straight to list
    private val initialFilter: CatalogFilter? =
        savedStateHandle.get<String?>(Screen.Catalog.ARG)
            ?.let { CatalogFilter.ByEmotion(it, it) }

    private val _selectedFilter = MutableStateFlow<CatalogFilter?>(initialFilter)
    private val _selectedQuoteId = MutableStateFlow<String?>(null)

    /** Where an anime was opened from: the anime list, or null for the covers of the selector. */
    private var animeOrigin: CatalogFilter? = null

    private sealed class QuotesState {
        data object Loading : QuotesState()
        data class Ready(val quotes: List<Quote>) : QuotesState()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val quotesStateFlow: Flow<QuotesState> = _selectedFilter.flatMapLatest { filter ->
        when (filter) {
            // The anime list comes from animesFlow
            null, CatalogFilter.Animes -> flowOf(QuotesState.Ready(emptyList()))
            CatalogFilter.Favorites -> getFavoriteQuotes()
                .map<List<Quote>, QuotesState> { QuotesState.Ready(it) }
                .onStart { emit(QuotesState.Loading) }
            CatalogFilter.All -> getAllQuotes()
                .map<List<Quote>, QuotesState> { QuotesState.Ready(it) }
                .onStart { emit(QuotesState.Loading) }
            is CatalogFilter.ByAnime -> getAllQuotes()
                .map<List<Quote>, QuotesState> { quotes ->
                    QuotesState.Ready(quotes.filter { it.anime == filter.anime })
                }
                .onStart { emit(QuotesState.Loading) }
            is CatalogFilter.ByEmotion -> getQuotesByCategory(filter.categoryId)
                .map<List<Quote>, QuotesState> { QuotesState.Ready(it) }
                .onStart { emit(QuotesState.Loading) }
        }
    }

    private val animesFlow: Flow<List<AnimeSummary>?> = getAllQuotes()
        .map<List<Quote>, List<AnimeSummary>?> { it.animeSummaries() }
        .onStart { emit(null) }
        .distinctUntilChanged()

    val uiState: StateFlow<CatalogUiState> = combine(
        _selectedFilter,
        _selectedQuoteId,
        quotesStateFlow,
        animesFlow,
        observePremiumStatus()
    ) { filter, quoteId, state, animes, isPremium ->
        val quotes = (state as? QuotesState.Ready)?.quotes ?: emptyList()
        CatalogUiState(
            selectedFilter = filter,
            selectedQuote = quoteId?.let { id -> quotes.find { it.id == id } },
            quotes = quotes,
            animes = animes,
            isLoading = state is QuotesState.Loading,
            isPremium = isPremium
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatalogUiState(
            selectedFilter = initialFilter,
            isLoading = initialFilter != null
        )
    )

    fun onFilterSelected(filter: CatalogFilter) {
        if (filter is CatalogFilter.ByAnime) animeOrigin = _selectedFilter.value
        _selectedFilter.update { filter }
        _selectedQuoteId.update { null }
    }

    /** An anime's quotes go back to where it was opened; every other list, to the selector. */
    fun onBackFromList() {
        _selectedFilter.update { if (it is CatalogFilter.ByAnime) animeOrigin else null }
        _selectedQuoteId.update { null }
    }

    fun onQuoteSelected(quote: Quote) {
        _selectedQuoteId.update { quote.id }
    }

    fun onBackFromDetail() {
        _selectedQuoteId.update { null }
    }

    fun onToggleFavorite(quote: Quote) {
        viewModelScope.launch { toggleFavorite(quote) }
    }
}
