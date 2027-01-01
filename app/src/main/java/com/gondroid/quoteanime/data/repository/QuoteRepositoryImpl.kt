package com.gondroid.quoteanime.data.repository

import com.gondroid.quoteanime.data.local.db.dao.FavoriteQuoteDao
import com.gondroid.quoteanime.data.local.db.entity.toDomain
import com.gondroid.quoteanime.data.local.db.entity.toFavoriteEntity
import com.gondroid.quoteanime.data.remote.QuoteRemoteDataSource
import com.gondroid.quoteanime.data.remote.dto.toDomain
import com.gondroid.quoteanime.domain.model.Quote
import com.gondroid.quoteanime.domain.model.animeNamesOf
import com.gondroid.quoteanime.domain.model.hasEmotion
import com.gondroid.quoteanime.domain.model.pickRandomFromAnimes
import com.gondroid.quoteanime.domain.repository.QuoteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

class QuoteRepositoryImpl @Inject constructor(
    private val remoteDataSource: QuoteRemoteDataSource,
    private val favoriteQuoteDao: FavoriteQuoteDao
) : QuoteRepository {

    // Fetched once per app session; maps animeSlug → list of image URLs.
    @Volatile private var imagesCache: Map<String, List<String>>? = null

    // Stable random pick per slug within a session so images don't change
    // when favorites are toggled or the list is reloaded.
    private val resolvedImages = mutableMapOf<String, String?>()

    /**
     * Called once per emission, not per quote: offline each try waits for Firebase's timeout.
     * A failure leaves the quotes without image (the screens draw their colour) and is not
     * cached, so the next emission tries again.
     */
    private suspend fun getImagesMap(): Map<String, List<String>> =
        imagesCache ?: try {
            remoteDataSource.getAnimeImages().also { imagesCache = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }

    private fun Map<String, List<String>>.imageFor(slug: String?): String? {
        if (slug == null) return null
        return synchronized(resolvedImages) {
            resolvedImages.getOrPut(slug) { this[slug]?.randomOrNull() }
        }
    }

    override fun getAnimes(): Flow<List<String>> =
        remoteDataSource.getAllQuotes().map { dtos -> animeNamesOf(dtos.map { it.anime }) }

    override fun getAllQuotes(): Flow<List<Quote>> =
        combine(
            remoteDataSource.getAllQuotes(),
            favoriteQuoteDao.getFavoriteIds()
        ) { dtos, favoriteIds ->
            val images = getImagesMap()
            dtos.map { dto ->
                dto.toDomain(
                    isFavorite = dto.id in favoriteIds,
                    imageUrl = images.imageFor(dto.animeSlug)
                )
            }
        }

    override fun getQuotesByCategory(categoryId: String): Flow<List<Quote>> =
        getAllQuotes().map { quotes -> quotes.filter { it.hasEmotion(categoryId) } }

    /**
     * Favorites come from Room, which keeps only the Spanish text. The English one (`quoteEn`)
     * is taken from the live quotes by id: Room emits right away (the remote side starts
     * empty), so the list never waits for the network, and offline it shows the Spanish text
     * — the same fallback as an untranslated quote.
     */
    override fun getFavorites(): Flow<List<Quote>> =
        combine(
            favoriteQuoteDao.getFavorites(),
            remoteDataSource.getAllQuotes()
                .map { dtos -> dtos.associate { it.id to it.quoteEn } }
                .onStart { emit(emptyMap()) }
                .catch { emit(emptyMap()) }
        ) { entities, englishById ->
            val images = getImagesMap()
            entities.map { entity ->
                entity.toDomain(imageUrl = images.imageFor(entity.animeSlug))
                    .copy(quoteEn = englishById[entity.id])
            }
        }

    override fun isFavorite(quoteId: String): Flow<Boolean> =
        favoriteQuoteDao.isFavorite(quoteId)

    override suspend fun getRandomQuote(animes: Set<String>, excludeId: String?): Quote? {
        val quote = remoteDataSource.getAllQuotesOnce()
            .map { it.toDomain() }
            .pickRandomFromAnimes(animes, excludeId)
            ?: return null
        return quote.copy(imageUrl = getImagesMap().imageFor(quote.animeSlug))
    }

    override suspend fun addFavorite(quote: Quote) =
        favoriteQuoteDao.insert(quote.toFavoriteEntity())

    override suspend fun removeFavorite(quoteId: String) =
        favoriteQuoteDao.delete(quoteId)
}
