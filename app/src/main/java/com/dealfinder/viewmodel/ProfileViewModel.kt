package com.dealfinder.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.data.models.UserType
import com.dealfinder.di.AppModule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * Anzeigestatus des Profilbereichs: Nutzerdaten aus den Preferences sowie
 * nutzergefilterte Badge-Zähler (Buchungen, Vormerkungen) aus Room.
 *
 * [isLoading] bleibt true bis zur ersten Emission aller Quellen, damit
 * Badges während des Ladens keinen irreführenden 0-Stand zeigen.
 */
data class ProfileUiState(
    val isLoading: Boolean = true,
    val currentUserId: Long? = null,
    val userName: String? = null,
    val userEmail: String? = null,
    val userType: UserType? = null,
    val bookingCount: Int = 0,
    val savedOfferCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel : ViewModel() {

    private val appPreferences = AppModule.provideAppPreferences()
    private val bookingRepository = AppModule.provideBookingRepository()
    private val offerRepository = AppModule.provideOfferRepository()

    val uiState: StateFlow<ProfileUiState> = appPreferences.currentUserId
        .flatMapLatest { userId ->
            if (userId == null) {
                combine(
                    appPreferences.currentUserName,
                    appPreferences.currentUserEmail,
                    appPreferences.currentUserType
                ) { name, email, type ->
                    ProfileUiState(
                        isLoading = false,
                        currentUserId = null,
                        userName = name,
                        userEmail = email,
                        userType = type
                    )
                }
            } else {
                combine(
                    appPreferences.currentUserName,
                    appPreferences.currentUserEmail,
                    appPreferences.currentUserType,
                    bookingRepository.getBookingsByUser(userId),
                    offerRepository.getSavedOffers(userId)
                ) { name, email, type, bookings, savedOffers ->
                    ProfileUiState(
                        isLoading = false,
                        currentUserId = userId,
                        userName = name,
                        userEmail = email,
                        userType = type,
                        bookingCount = bookings.size,
                        savedOfferCount = savedOffers.size
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())
}
