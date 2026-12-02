package com.example.grabeat.screens.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.grabeat.data.FirebaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PackageDetailUiState(
    val selectedQuantity: Int = 1,
    val isReserving: Boolean = false,
    val pickupCode: String? = null,
    val errorMessage: String = ""
)

class PackageDetailViewModel(
    private val repository: FirebaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PackageDetailUiState())
    val uiState: StateFlow<PackageDetailUiState> = _uiState.asStateFlow()

    fun increaseQuantity(maxAvailable: Int) {
        _uiState.update { state ->
            if (state.selectedQuantity < maxAvailable) {
                state.copy(selectedQuantity = state.selectedQuantity + 1, errorMessage = "")
            } else {
                state
            }
        }
    }

    fun decreaseQuantity() {
        _uiState.update { state ->
            if (state.selectedQuantity > 1) {
                state.copy(selectedQuantity = state.selectedQuantity - 1, errorMessage = "")
            } else {
                state
            }
        }
    }

    fun reservePackage(pkg: FirebaseRepository.CustomerPackageItem) {
        val uid = repository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(errorMessage = "Je moet ingelogd zijn om te reserveren.") }
            return
        }

        val quantityToBook = _uiState.value.selectedQuantity

        viewModelScope.launch {
            _uiState.update { it.copy(isReserving = true, errorMessage = "") }

            repository.reservePackage(
                bagId = pkg.bagId,
                storeId = pkg.storeId,
                customerId = uid,
                quantity = quantityToBook
            ).onSuccess { code ->
                _uiState.update {
                    it.copy(
                        isReserving = false,
                        pickupCode = code,
                        errorMessage = ""
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isReserving = false,
                        errorMessage = "Reserveren mislukt: ${error.localizedMessage}"
                    )
                }
            }
        }
    }

    class Factory(private val repository: FirebaseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PackageDetailViewModel(repository) as T
        }
    }
}