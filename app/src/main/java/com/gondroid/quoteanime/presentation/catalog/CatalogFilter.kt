package com.gondroid.quoteanime.presentation.catalog

/**
 * What the catalog list shows. Carries no display text: the screen resolves each label from
 * string resources, so it follows the device language.
 */
sealed class CatalogFilter {
    data object Favorites : CatalogFilter()
    data object All : CatalogFilter()

    /** The list of animes, not of quotes: tapping one opens [ByAnime]. */
    data object Animes : CatalogFilter()

    /** [anime] is a `Quote.anime` name. Browsing only: it never touches the Settings selection. */
    data class ByAnime(val anime: String) : CatalogFilter()

    /** [emotionLabel] is a fallback for an id the screen has no label for (it shows the id). */
    data class ByEmotion(val categoryId: String, val emotionLabel: String) : CatalogFilter()
}
