package com.rayoai.presentation.ui.screens.whatsnew

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rayoai.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WhatsNewViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    init {
        // Se marca como visto en cuanto se abre: si el usuario lo omite o cierra la app a la
        // mitad, no se le vuelve a imponer. Siempre puede repetirlo desde Ajustes.
        viewModelScope.launch {
            userPreferencesRepository.saveLastSeenWhatsNewVersion(WHATS_NEW_TOUR_VERSION)
        }
    }
}
