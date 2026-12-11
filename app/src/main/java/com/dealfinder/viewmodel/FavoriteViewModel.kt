package com.dealfinder.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.data.models.Category
import com.dealfinder.data.models.Favorite
import com.dealfinder.data.models.Provider
import com.dealfinder.data.search.ProviderSearchItem
import com.dealfinder.di.AppModule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Anzeigepaar aus persistiertem Favorit und Anbieter – sauberes DTO statt
 * künstlich konstruierten Favorite-Entitäten.
 */
data class FavoriteWithProvider(
    val favoriteId: Long,
    val provider: Provider
)

enum class FavoriteError {
    GENERIC
}

/**
 * ViewModel for favorites.
 *
 * Favoriten werden pro Nutzer in Room gespeichert und reaktiv beobachtet,
 * inkl. verifizierter Bewertung und Sonderangebot für die Anzeige.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteViewModel : ViewModel() {

    private val favoriteRepository = AppModule.provideFavoriteRepository()
    private val providerRepository = AppModule.provideProviderRepository()
    private val ratingRepository = AppModule.provideRatingRepository()
    private val offerRepository = AppModule.provideOfferRepository()
    private val categoryRepository = AppModule.provideCategoryRepository()
    private val appPreferences = AppModule.provideAppPreferences()

    /** Favoriten-IDs des Nutzers (reaktiv). */
    val favoriteIds: StateFlow<Set<Long>> = appPreferences.currentUserId
        .flatMapLatest { userId ->
            if (userId == null) {
                flowOf(emptySet())
            } else {
                favoriteRepository.getFavoritesByUser(userId)
                    .map { favorites -> favorites.map { it.providerId }.toSet() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Favoriten des Nutzers (reaktiv). */
    val allFavorites: StateFlow<List<Favorite>> = appPreferences.currentUserId
        .flatMapLatest { userId ->
            if (userId == null) flowOf(emptyList()) else favoriteRepository.getFavoritesByUser(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * Favoriten mit Anbieter, verifizierter Gesamtbewertung und Angebotsstatus –
     * die Anzeige-Grundlage der Favoritenliste.
     */
    val favoriteItems: StateFlow<List<ProviderSearchItem>> = combine(
        allFavorites,
        providerRepository.getAllActivePartners(),
        ratingRepository.getAllVerifiedRatings(),
        offerRepository.getAllActiveOffers()
    ) { favorites, providers, ratings, offers ->
        val providersById = providers.associateBy { it.id }
        val ratingsByProvider = ratings
            .groupBy { it.providerId }
            .mapNotNull { (id, list) -> id to list.map { it.overallScore }.average().toFloat() }
            .toMap()
        val providersWithOffer = offers.map { it.providerId }.toSet()

        favorites.mapNotNull { favorite ->
            val provider = providersById[favorite.providerId] ?: return@mapNotNull null
            ProviderSearchItem(
                provider = provider,
                averageRating = ratingsByProvider[provider.id],
                hasActiveOffer = provider.id in providersWithOffer
            )
        }
    }
        .onEach { _isLoading.value = false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Kategorien der Anbieter (für Beschriftungen der Favoritenliste). */
    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Favoriten-Paare (Favorit, Anbieter) – kompatibel zur bisherigen API. */
    val favoritesWithProviders: StateFlow<List<FavoriteWithProvider>> = combine(
        allFavorites,
        providerRepository.getAllActivePartners()
    ) { favorites, providers ->
        val providersById = providers.associateBy { it.id }
        favorites.mapNotNull { favorite ->
            providersById[favorite.providerId]?.let { FavoriteWithProvider(favorite.id, it) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = Channel<FavoriteEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    sealed class FavoriteEvent {
        data class Added(val providerId: Long) : FavoriteEvent()
        data class Removed(val providerId: Long) : FavoriteEvent()
        data class Error(val error: FavoriteError) : FavoriteEvent()
    }

    /**
     * Add to favorites (idempotent).
     */
    fun addFavorite(providerId: Long) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first() ?: return@launch
            try {
                if (!favoriteRepository.isFavorite(userId, providerId)) {
                    favoriteRepository.addFavorite(userId, providerId)
                }
                _events.send(FavoriteEvent.Added(providerId))
            } catch (e: Exception) {
                _events.send(FavoriteEvent.Error(FavoriteError.GENERIC))
            }
        }
    }

    /**
     * Remove from favorites (idempotent).
     */
    fun removeFavorite(providerId: Long) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first() ?: return@launch
            try {
                favoriteRepository.removeFavorite(userId, providerId)
                _events.send(FavoriteEvent.Removed(providerId))
            } catch (e: Exception) {
                _events.send(FavoriteEvent.Error(FavoriteError.GENERIC))
            }
        }
    }

    /**
     * Toggle favorite – Entscheidung auf Basis des aktuellen DB-Zustands,
     * dadurch idempotent.
     */
    fun toggleFavorite(providerId: Long) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first() ?: return@launch
            try {
                if (favoriteRepository.isFavorite(userId, providerId)) {
                    favoriteRepository.removeFavorite(userId, providerId)
                    _events.send(FavoriteEvent.Removed(providerId))
                } else {
                    favoriteRepository.addFavorite(userId, providerId)
                    _events.send(FavoriteEvent.Added(providerId))
                }
            } catch (e: Exception) {
                _events.send(FavoriteEvent.Error(FavoriteError.GENERIC))
            }
        }
    }

    /**
     * Check if provider is favorite
     */
    suspend fun isFavorite(providerId: Long): Boolean {
        return favoriteIds.value.contains(providerId)
    }
}
