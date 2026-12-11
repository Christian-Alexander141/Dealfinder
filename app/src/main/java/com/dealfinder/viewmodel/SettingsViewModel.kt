package com.dealfinder.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.di.AppModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel für die Einstellungen: führt den Demo-Reset außerhalb der
 * Composable aus (Main-Thread-State, IO-Arbeit via withContext) und
 * modelliert Loading/Done/Error für die UI-Dialoge.
 */
class SettingsViewModel : ViewModel() {

    sealed class ResetState {
        object Idle : ResetState()
        object Loading : ResetState()
        object Done : ResetState()
        object Error : ResetState()
    }

    private val _resetState = MutableStateFlow<ResetState>(ResetState.Idle)
    val resetState: StateFlow<ResetState> = _resetState.asStateFlow()

    fun resetDemoData() {
        if (_resetState.value is ResetState.Loading) return
        viewModelScope.launch {
            _resetState.value = ResetState.Loading
            try {
                withContext(Dispatchers.IO) {
                    AppModule.clearAllData()
                    AppModule.initializeDemoData()
                }
                _resetState.value = ResetState.Done
            } catch (e: Exception) {
                _resetState.value = ResetState.Error
            }
        }
    }

    /** Nach dem Schließen des Ergebnis-Dialogs zurück auf Idle. */
    fun consumeResetState() {
        _resetState.value = ResetState.Idle
    }
}
