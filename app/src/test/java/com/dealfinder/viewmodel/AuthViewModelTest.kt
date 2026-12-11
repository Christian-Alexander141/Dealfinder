package com.dealfinder.viewmodel

import com.dealfinder.TestEnv
import com.dealfinder.awaitValue
import com.dealfinder.data.models.UserType
import com.dealfinder.di.AppModule
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests für die lokale Demo-Registrierung (keine Passwörter, keine Server).
 *
 * Erfolg/Fehler laufen über One-Shot-Events ([AuthViewModel.AuthEvent]),
 * deshalb wird der Event-Kollektor vor der auslösenden Aktion gestartet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthViewModelTest {

    private lateinit var viewModel: AuthViewModel

    @Before
    fun setup() {
        TestEnv.setUp()
        viewModel = AuthViewModel()
    }

    @After
    fun tearDown() {
        TestEnv.tearDown()
    }

    @Test
    fun `uiState startet im Leerzustand`() {
        assertTrue(viewModel.uiState.value is AuthViewModel.AuthUiState.Idle)
    }

    @Test
    fun `Registrierung legt Nutzer an und startet eine Sitzung`() = runBlocking {
        val success = async {
            viewModel.events.awaitValue { it is AuthViewModel.AuthEvent.RegistrationSuccess }
                as AuthViewModel.AuthEvent.RegistrationSuccess
        }
        viewModel.registerUser("Anna Beispiel", "anna@example.de", UserType.PRIVATE)

        val state = success.await()
        assertEquals("Anna Beispiel", state.name)
        assertEquals("anna@example.de", state.email)
        assertEquals(UserType.PRIVATE, state.userType)

        // Sitzung dauerhaft in DataStore gespeichert
        val storedUserId = AppModule.provideAppPreferences().currentUserId
            .awaitValue { it != null }
        assertEquals(state.userId, storedUserId)

        // Nutzer existiert in der Datenbank
        assertNotNull(
            AppModule.provideUserRepository().getUserByEmail("anna@example.de")
        )
    }

    @Test
    fun `doppelte Registrierung mit gleicher E-Mail wird abgelehnt`() = runBlocking {
        val firstSuccess = async {
            viewModel.events.awaitValue { it is AuthViewModel.AuthEvent.RegistrationSuccess }
        }
        viewModel.registerUser("Erster Nutzer", "doppelt@example.de", UserType.COMPANY)
        firstSuccess.await()

        val second = async {
            viewModel.events.awaitValue { it is AuthViewModel.AuthEvent.RegistrationError }
                as AuthViewModel.AuthEvent.RegistrationError
        }
        viewModel.registerUser("Zweiter Nutzer", "doppelt@example.de", UserType.PRIVATE)
        val error = second.await()
        assertEquals(AuthViewModel.AuthError.EMAIL_IN_USE, error.error)
    }

    @Test
    fun `Unternehmen wird als Nutzerart gespeichert`() = runBlocking {
        val success = async {
            viewModel.events.awaitValue { it is AuthViewModel.AuthEvent.RegistrationSuccess }
                as AuthViewModel.AuthEvent.RegistrationSuccess
        }
        viewModel.registerUser("Firma GmbH", "firma@example.de", UserType.COMPANY)
        success.await()

        val storedType = AppModule.provideAppPreferences().currentUserType
            .awaitValue { it != null }
        assertEquals(UserType.COMPANY, storedType)
    }
}
