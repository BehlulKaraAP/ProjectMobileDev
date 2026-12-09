package com.example.grabeat.screens.merchant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.grabeat.data.FirebaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MerchantHomeUiState(
    val selectedTab: Int = 0,
    val isLoadingPackages: Boolean = true,
    val isLoadingReservations: Boolean = true,
    val packages: List<FirebaseRepository.MerchantPackage> = emptyList(),
    val reservations: List<FirebaseRepository.MerchantReservation> = emptyList(),
    val selectedReservation: FirebaseRepository.MerchantReservation? = null,
    val isUpdatingStatus: Boolean = false,
    val errorMessage: String = ""
)

class MerchantHomeViewModel(
    private val repository: FirebaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MerchantHomeUiState())
    val uiState: StateFlow<MerchantHomeUiState> = _uiState.asStateFlow()

    init {
        loadPackages()
        observeReservations()
    }

    fun selectTab(tabIndex: Int) {
        _uiState.update { it.copy(selectedTab = tabIndex) }
    }

    fun loadPackages() {
        val ownerId = repository.currentUser()?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPackages = true) }
            repository.getPackagesForOwner(ownerId)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(isLoadingPackages = false, packages = list, errorMessage = "")
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingPackages = false,
                            errorMessage = "Kon pakketten niet laden: ${error.localizedMessage}"
                        )
                    }
                }
        }
    }

    private fun observeReservations() {
        val ownerId = repository.currentUser()?.uid ?: return
        viewModelScope.launch {
            repository.observeReservationsForOwner(ownerId).collect { result ->
                result.onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isLoadingReservations = false,
                            reservations = list,
                            errorMessage = ""
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingReservations = false,
                            errorMessage = "Kon reservaties niet laden: ${error.localizedMessage}"
                        )
                    }
                }
            }
        }
    }

    fun onReservationClick(reservation: FirebaseRepository.MerchantReservation) {
        if (reservation.status.equals("Gereserveerd", ignoreCase = true) ||
            reservation.status.equals("reserved", ignoreCase = true)
        ) {
            _uiState.update { it.copy(selectedReservation = reservation, errorMessage = "") }
        }
    }

    fun dismissReservationDialog() {
        if (!_uiState.value.isUpdatingStatus) {
            _uiState.update { it.copy(selectedReservation = null) }
        }
    }

    fun changeReservationStatus(newStatus: String) {
        val reservation = _uiState.value.selectedReservation ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingStatus = true, errorMessage = "") }

            repository.updateReservationStatus(
                reservationId = reservation.id,
                bagId = reservation.bagId,
                quantity = reservation.quantity,
                newStatus = newStatus
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isUpdatingStatus = false,
                        selectedReservation = null
                    )
                }
                // Ververs pakketten als de voorraad door annulatie weer is opgehoogd
                if (newStatus == "Geannuleerd") {
                    loadPackages()
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isUpdatingStatus = false,
                        errorMessage = "Status wijzigen mislukt: ${error.localizedMessage}"
                    )
                }
            }
        }
    }

    class Factory(private val repository: FirebaseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MerchantHomeViewModel(repository) as T
        }
    }
}