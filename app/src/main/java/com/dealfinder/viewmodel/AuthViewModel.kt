package com.dealfinder.viewmodel

import android.database.sqlite.SQLiteConstraintException
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.data.models.User
import com.dealfinder.data.models.UserType
import com.dealfinder.di.AppModule
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for authentication and registration
 */
class AuthViewModel : ViewModel() {

    private val userRepository = AppModule.provideUserRepository()
    private val appPreferences = AppModule.provideAppPreferences()

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _events = Channel<AuthEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    sealed class AuthUiState {
        object Idle : AuthUiState()
        object Loading : AuthUiState()
    }

    enum class AuthError {
        EMAIL_IN_USE,
        INVALID_EMAIL,
        GENERIC
    }

    sealed class AuthEvent {
        data class RegistrationSuccess(
            val userId: Long,
            val name: String,
            val email: String,
            val userType: UserType
        ) : AuthEvent()

        data class RegistrationError(val error: AuthError) : AuthEvent()
    }

    /**
     * Register a new user.
     *
     * Der Insert wird direkt versucht; ein Verstoß gegen den Unique-Constraint
     * auf users.email wird gezielt abgefangen (kein TOCTOU über userExists).
     */
    fun registerUser(name: String, email: String, userType: UserType) {
        val trimmedName = name.trim()
        val trimmedEmail = email.trim()

        if (!Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            viewModelScope.launch {
                _events.send(AuthEvent.RegistrationError(AuthError.INVALID_EMAIL))
            }
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            try {
                val user = userRepository.registerUser(trimmedName, trimmedEmail, userType)
                appPreferences.setCurrentUser(user.id, user.name, user.email, user.userType)
                _events.send(
                    AuthEvent.RegistrationSuccess(user.id, user.name, user.email, user.userType)
                )
            } catch (e: SQLiteConstraintException) {
                _events.send(AuthEvent.RegistrationError(AuthError.EMAIL_IN_USE))
            } catch (e: Exception) {
                _events.send(AuthEvent.RegistrationError(AuthError.GENERIC))
            } finally {
                _uiState.value = AuthUiState.Idle
            }
        }
    }

    /**
     * Check if user is already registered (for demo purposes)
     */
    suspend fun isUserRegistered(email: String): Boolean {
        return userRepository.userExists(email)
    }

    /**
     * Get current user
     */
    suspend fun getCurrentUser(): User? {
        return userRepository.getCurrentUser()
    }

    /**
     * Set current user (for navigation purposes)
     */
    fun setCurrentUser(userId: Long, name: String, email: String, userType: UserType) {
        viewModelScope.launch {
            appPreferences.setCurrentUser(userId, name, email, userType)
        }
    }
}
