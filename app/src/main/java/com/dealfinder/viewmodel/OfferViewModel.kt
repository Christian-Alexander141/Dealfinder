package com.dealfinder.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.R
import com.dealfinder.data.models.Offer
import com.dealfinder.data.models.Provider
import com.dealfinder.di.AppModule
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * ViewModel for offers and vouchers.
 *
 * Saved vouchers are persisted in Room (per user), so they survive a restart.
 * One-shot UI feedback is delivered via [events]; renderable state stays in
 * StateFlows.
 */
class OfferViewModel : ViewModel() {

    private val offerRepository = AppModule.provideOfferRepository()
    private val providerRepository = AppModule.provideProviderRepository()
    private val appPreferences = AppModule.provideAppPreferences()

    private val toggleMutex = Mutex()

    // --- One-shot events (exactly-once, not re-delivered after rotation) ---

    sealed class OfferEvent {
        data class Saved(val offerId: Long) : OfferEvent()
        data class Removed(val offerId: Long) : OfferEvent()
        data class Loaded(val offerId: Long) : OfferEvent()
        data class NotFound(val offerId: Long) : OfferEvent()
        data class Error(val messageRes: Int) : OfferEvent()
    }

    private val _events = Channel<OfferEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // --- Basiströme (ein Sammel-Abo, daraus abgeleitet) ---

    // All active offers (reactive)
    val allOffers: StateFlow<List<Offer>> = offerRepository.getAllActiveOffers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Offers sorted by expiry – abgeleitet aus allOffers statt eigenem DAO-Abo
    val offersByExpiry: StateFlow<List<Offer>> = allOffers
        .map { offers -> offers.sortedBy { it.validUntil } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Aktive Angebote (Gültigkeitsfilter zentral, nicht pro Recomposition)
    val activeOffers: StateFlow<List<Offer>> = allOffers
        .map { offers -> offers.filter { it.validUntil.isAfter(java.time.Instant.now()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Ein einziges Abo auf die gespeicherten Angebote des Nutzers
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val savedOffersShared: Flow<List<Offer>> = appPreferences.currentUserId
        .flatMapLatest { userId ->
            if (userId == null) flowOf(emptyList()) else offerRepository.getSavedOffers(userId)
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    // Offers saved ("vorgemerkt") by the current user – persisted in Room.
    val mySavedOffers: StateFlow<List<Offer>> = savedOffersShared
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Optimistische Vormerkungen, bis Room den neuen Stand liefert (Revert bei Fehler)
    private val optimisticSaved = MutableStateFlow<Map<Long, Boolean>>(emptyMap())

    // IDs of saved offers for cheap "is saved" checks in lists
    val savedOfferIds: StateFlow<Set<Long>> = combine(
        savedOffersShared,
        optimisticSaved
    ) { offers, overlay ->
        val ids = offers.map { it.id }.toMutableSet()
        overlay.forEach { (id, saved) ->
            if (saved) ids.add(id) else ids.remove(id)
        }
        ids.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    // false, bis die erste Emission der gespeicherten Angebote da ist
    val savedOffersReady: StateFlow<Boolean> = savedOffersShared
        .map { true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // --- Detailzustand ---

    private val _selectedOfferId = MutableStateFlow<Long?>(null)
    val selectedOfferId: StateFlow<Long?> = _selectedOfferId.asStateFlow()

    private val _selectedOffer = MutableStateFlow<Offer?>(null)
    val selectedOffer: StateFlow<Offer?> = _selectedOffer.asStateFlow()

    private val _selectedProvider = MutableStateFlow<Provider?>(null)
    val selectedProvider: StateFlow<Provider?> = _selectedProvider.asStateFlow()

    // Ladezustand des Detailbildschirms (renderbar, keine Message-Strings)
    sealed class OfferLoadState {
        object Idle : OfferLoadState()
        object Loading : OfferLoadState()
        object Loaded : OfferLoadState()
        object NotFound : OfferLoadState()
        object Error : OfferLoadState()
    }

    private val _loadState = MutableStateFlow<OfferLoadState>(OfferLoadState.Idle)
    val loadState: StateFlow<OfferLoadState> = _loadState.asStateFlow()

    /**
     * Load offer by ID for the detail screen.
     */
    fun selectOffer(offerId: Long) {
        _selectedOfferId.value = offerId
        viewModelScope.launch {
            _loadState.value = OfferLoadState.Loading
            try {
                val offer = offerRepository.getOfferById(offerId)
                _selectedOffer.value = offer
                if (offer == null) {
                    _loadState.value = OfferLoadState.NotFound
                    _events.send(OfferEvent.NotFound(offerId))
                } else {
                    _loadState.value = OfferLoadState.Loaded
                    _events.send(OfferEvent.Loaded(offerId))
                    loadProvider(offer.providerId)
                }
            } catch (e: Exception) {
                _loadState.value = OfferLoadState.Error
                _events.send(OfferEvent.Error(R.string.srch_error_load_offer))
            }
        }
    }

    private fun loadProvider(providerId: Long) {
        viewModelScope.launch {
            _selectedProvider.value = null
            try {
                _selectedProvider.value = providerRepository.getProviderById(providerId)
            } catch (e: Exception) {
                _events.send(OfferEvent.Error(R.string.srch_error_load_provider))
            }
        }
    }

    /**
     * Get offer by ID (one-shot, e.g. for previews/screens without selection state).
     */
    suspend fun getOfferById(id: Long): Offer? {
        return offerRepository.getOfferById(id)
    }

    /**
     * Get offers by provider
     */
    suspend fun getOffersByProvider(providerId: Long): List<Offer> {
        return offerRepository.getActiveOffersByProvider(providerId)
    }

    /**
     * Save ("vormerken") an offer for the current user. Persisted locally.
     */
    fun saveOffer(offer: Offer) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first()
            if (userId == null) {
                _events.send(OfferEvent.Error(R.string.srch_error_no_user))
                return@launch
            }

            try {
                offerRepository.saveOffer(userId, offer.id)
                _events.send(OfferEvent.Saved(offer.id))
            } catch (e: Exception) {
                _events.send(OfferEvent.Error(R.string.srch_error_save_offer))
            }
        }
    }

    /**
     * Remove a saved offer again.
     */
    fun removeSavedOffer(offer: Offer) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first()
            if (userId == null) return@launch

            try {
                offerRepository.removeSavedOffer(userId, offer.id)
                _events.send(OfferEvent.Removed(offer.id))
            } catch (e: Exception) {
                _events.send(OfferEvent.Error(R.string.srch_error_save_offer))
            }
        }
    }

    /**
     * Toggle the saved state of an offer, atomar über [toggleMutex].
     * Das UI wird optimistisch aktualisiert; bei einem Fehler wird die
     * Vormerkung revertiert und ein Fehler-Event gemeldet.
     */
    fun toggleSaved(offer: Offer) {
        viewModelScope.launch {
            val userId = appPreferences.currentUserId.first() ?: return@launch
            toggleMutex.withLock {
                val willSave = !savedOfferIds.value.contains(offer.id)
                optimisticSaved.value = optimisticSaved.value + (offer.id to willSave)
                try {
                    if (willSave) {
                        offerRepository.saveOffer(userId, offer.id)
                    } else {
                        offerRepository.removeSavedOffer(userId, offer.id)
                    }
                    _events.send(
                        if (willSave) OfferEvent.Saved(offer.id) else OfferEvent.Removed(offer.id)
                    )
                } catch (e: Exception) {
                    optimisticSaved.value = optimisticSaved.value - offer.id
                    _events.send(OfferEvent.Error(R.string.srch_error_save_offer))
                } finally {
                    optimisticSaved.value = optimisticSaved.value - offer.id
                }
            }
        }
    }

    /**
     * Check if an offer is currently saved by the current user.
     */
    suspend fun isOfferSaved(offerId: Long): Boolean {
        val userId = appPreferences.currentUserId.first() ?: return false
        return offerRepository.isOfferSaved(userId, offerId)
    }

    /**
     * Reset transient UI state.
     */
    fun resetState() {
        _selectedOfferId.value = null
        _selectedOffer.value = null
        _selectedProvider.value = null
        _loadState.value = OfferLoadState.Idle
    }
}
