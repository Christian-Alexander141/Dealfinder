package com.dealfinder.ui.screens.auth

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dealfinder.R
import com.dealfinder.data.models.UserType
import com.dealfinder.ui.theme.DealfinderTheme
import com.dealfinder.viewmodel.AuthViewModel

/** Fehlerarten des E-Mail-Feldes im Registrierungsformular. */
private enum class EmailFieldError { INVALID, IN_USE }

/**
 * Registration screen for new users
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    userType: String,
    onRegistrationComplete: (Long, String, String, UserType) -> Unit,
    onBack: () -> Unit
) {
    val authViewModel: AuthViewModel = viewModel()
    val uiState by authViewModel.uiState.collectAsState()
    val isLoading = uiState is AuthViewModel.AuthUiState.Loading

    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<EmailFieldError?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val genericErrorText = stringResource(R.string.prof_registration_error_generic)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isCompany = userType == UserType.COMPANY.name
    val emailValid = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val nameValid = name.isNotBlank()

    LaunchedEffect(Unit) {
        authViewModel.events.collect { event ->
            when (event) {
                is AuthViewModel.AuthEvent.RegistrationSuccess -> onRegistrationComplete(
                    event.userId,
                    event.name,
                    event.email,
                    event.userType
                )
                is AuthViewModel.AuthEvent.RegistrationError -> when (event.error) {
                    AuthViewModel.AuthError.EMAIL_IN_USE ->
                        emailError = EmailFieldError.IN_USE
                    AuthViewModel.AuthError.INVALID_EMAIL ->
                        emailError = EmailFieldError.INVALID
                    AuthViewModel.AuthError.GENERIC ->
                        snackbarHostState.showSnackbar(genericErrorText)
                }
            }
        }
    }

    fun submit() {
        submitAttempted = true
        if (!nameValid) return
        if (!emailValid) {
            emailError = EmailFieldError.INVALID
            return
        }
        emailError = null
        keyboardController?.hide()
        authViewModel.registerUser(
            name.trim(),
            email.trim(),
            if (isCompany) UserType.COMPANY else UserType.PRIVATE
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(start = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.prof_action_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isCompany) {
                    stringResource(R.string.prof_registration_title_company)
                } else {
                    stringResource(R.string.prof_registration_title_private)
                },
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Start)
            )

            Text(
                text = stringResource(R.string.prof_registration_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(40.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = {
                    Text(
                        text = if (isCompany) {
                            stringResource(R.string.prof_registration_name_label_company)
                        } else {
                            stringResource(R.string.prof_registration_name_label)
                        }
                    )
                },
                placeholder = { Text(stringResource(R.string.prof_registration_name_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Next,
                    keyboardType = KeyboardType.Text
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                isError = submitAttempted && !nameValid,
                supportingText = if (submitAttempted && !nameValid) {
                    { Text(stringResource(R.string.prof_registration_error_name_required)) }
                } else {
                    null
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    emailError = null
                },
                label = { Text(stringResource(R.string.prof_registration_email_label)) },
                placeholder = { Text(stringResource(R.string.prof_registration_email_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done,
                    keyboardType = KeyboardType.Email
                ),
                keyboardActions = KeyboardActions(
                    onDone = { submit() }
                ),
                isError = emailError != null || (submitAttempted && !emailValid),
                supportingText = when {
                    emailError == EmailFieldError.IN_USE ->
                        {
                            { Text(stringResource(R.string.prof_registration_error_email_in_use)) }
                        }
                    emailError == EmailFieldError.INVALID || (submitAttempted && !emailValid) ->
                        {
                            { Text(stringResource(R.string.prof_registration_error_email_invalid)) }
                        }
                    else -> null
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = { submit() },
                enabled = !isLoading && nameValid && emailValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = stringResource(R.string.prof_registration_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.prof_registration_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun RegistrationScreenPreview() {
    DealfinderTheme {
        RegistrationScreen(
            userType = UserType.PRIVATE.name,
            onRegistrationComplete = { _, _, _, _ -> },
            onBack = {}
        )
    }
}
