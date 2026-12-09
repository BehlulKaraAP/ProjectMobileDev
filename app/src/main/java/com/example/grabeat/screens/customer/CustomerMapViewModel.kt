package com.example.grabeat.screens.customer

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.grabeat.data.FirebaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerMapUiState(
    val isLoading: Boolean = true,
    val userLat: Double = 51.2194,
    val userLon: Double = 4.4025,
    val hasUserLocation: Boolean = false,
    val stores: List<FirebaseRepository.StoreWithPackages> = emptyList(),
    val selectedStore: FirebaseRepository.StoreWithPackages? = null,
    val errorMessage: String = "",
    val favoriteStoreIds: Set<String> = emptySet()
)

class CustomerMapViewModel(
    private val repository: FirebaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerMapUiState())
    val uiState: StateFlow<CustomerMapUiState> = _uiState.asStateFlow()

    init {
        loadMapData()
        observeFavorites()
    }

    fun loadMapData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = "") }

            var lat = _uiState.value.userLat
            var lon = _uiState.value.userLon
            var hasLocation = false

            val uid = repository.currentUser()?.uid
            if (uid != null) {
                val saved = repository.getCustomerSavedLocation(uid).getOrNull()
                if (saved != null) {
                    lat = saved.latitude
                    lon = saved.longitude
                    hasLocation = true
                }
            }

            _uiState.update {
                it.copy(
                    userLat = lat,
                    userLon = lon,
                    hasUserLocation = hasLocation
                )
            }
            repository.observeStoresWithAvailablePackages().collect { result ->
                result.onSuccess { rawStores ->
                    val storesWithDistance = rawStores.map { store ->
                        val dist = calculateDistanceKm(lat, lon, store.latitude, store.longitude)
                        val updatedPackages = store.availablePackages.map { pkg ->
                            pkg.copy(distanceKm = dist)
                        }
                        store.copy(
                            distanceKm = dist,
                            availablePackages = updatedPackages
                        )
                    }.sortedBy { it.distanceKm }

                    _uiState.update { state ->
                        val updatedSelectedStore = state.selectedStore?.let { currentSelected ->
                            storesWithDistance.find { it.storeId == currentSelected.storeId }
                        }

                        state.copy(
                            isLoading = false,
                            stores = storesWithDistance,
                            selectedStore = updatedSelectedStore,
                            errorMessage = ""
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Kon winkels niet laden: ${error.localizedMessage}"
                        )
                    }
                }
            }
        }
    }

    fun selectStore(store: FirebaseRepository.StoreWithPackages) {
        _uiState.update { it.copy(selectedStore = store) }
    }

    fun dismissSelectedStore() {
        _uiState.update { it.copy(selectedStore = null) }
    }

    private fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] / 1000.0
    }

    class Factory(private val repository: FirebaseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CustomerMapViewModel(repository) as T
        }
    }

    private fun observeFavorites() {
        val uid = repository.currentUser()?.uid ?: return
        viewModelScope.launch {
            repository.observeFavoriteStoreIds(uid).collect { ids ->
                _uiState.update { it.copy(favoriteStoreIds = ids) }
            }
        }
    }

    fun toggleFavorite(storeId: String) {
        val uid = repository.currentUser()?.uid ?: return
        val isFav = _uiState.value.favoriteStoreIds.contains(storeId)
        viewModelScope.launch {
            repository.toggleFavoriteStore(uid, storeId, isFav)
        }
    }
}