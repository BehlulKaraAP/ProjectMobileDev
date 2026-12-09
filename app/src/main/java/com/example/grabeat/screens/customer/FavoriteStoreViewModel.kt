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

data class FavoriteStoresUiState(
    val isLoading: Boolean = true,
    val favoriteStores: List<FirebaseRepository.StoreWithPackages> = emptyList(),
    val errorMessage: String = ""
)

class FavoriteStoresViewModel(
    private val repository: FirebaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoriteStoresUiState())
    val uiState: StateFlow<FavoriteStoresUiState> = _uiState.asStateFlow()

    init {
        observeFavorites()
    }

    private fun observeFavorites() {
        val uid = repository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Niet ingelogd.") }
            return
        }

        viewModelScope.launch {
            repository.observeFavoriteStores(uid).collect { result ->
                result.onSuccess { stores ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            favoriteStores = stores,
                            errorMessage = ""
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Kon favorieten niet laden: ${error.localizedMessage}"
                        )
                    }
                }
            }
        }
    }

    fun removeFavorite(storeId: String) {
        val uid = repository.currentUser()?.uid ?: return
        viewModelScope.launch {
            repository.toggleFavoriteStore(uid, storeId, isCurrentlyFavorite = true)
        }
    }

    class Factory(private val repository: FirebaseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FavoriteStoresViewModel(repository) as T
        }
    }
}