package com.example.grabeat.screens.customer

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.grabeat.data.FirebaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class CustomerHomeUiState(
    val isLoading: Boolean = true,
    val shouldRequestPermission: Boolean = false,
    val showMapPicker: Boolean = false,
    val city: String = "",
    val userLat: Double = 51.2194,
    val userLon: Double = 4.4025,
    val selectedRadiusKm: Int = 10,
    val packages: List<FirebaseRepository.CustomerPackageItem> = emptyList(),
    val errorMessage: String = ""
)

class CustomerHomeViewModel(
    private val repository: FirebaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerHomeUiState())
    val uiState: StateFlow<CustomerHomeUiState> = _uiState.asStateFlow()

    private var latestRawPackages: List<FirebaseRepository.CustomerPackageItem> = emptyList()
    private var hasReceivedFirstSnapshot = false

    init {
        observeRealtimePackages()
        checkInitialLocation()
    }

    private fun observeRealtimePackages() {
        viewModelScope.launch {
            repository.observeAvailablePackagesWithStores().collect { result ->
                result.onSuccess { rawPackages ->
                    latestRawPackages = rawPackages
                    hasReceivedFirstSnapshot = true
                    recalculateAndFilter()
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Kon pakketten niet laden: ${error.localizedMessage}"
                        )
                    }
                }
            }
        }
    }
    private fun checkInitialLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = "") }
            val uid = repository.currentUser()?.uid

            if (uid != null) {
                val savedLocation = repository.getCustomerSavedLocation(uid).getOrNull()
                if (savedLocation != null) {
                    _uiState.update {
                        it.copy(
                            userLat = savedLocation.latitude,
                            userLon = savedLocation.longitude,
                            city = savedLocation.city,
                            shouldRequestPermission = false,
                            showMapPicker = false
                        )
                    }
                    recalculateAndFilter()
                    return@launch
                }
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    shouldRequestPermission = true
                )
            }
        }
    }

    private fun recalculateAndFilter() {
        val current = _uiState.value
        if (current.shouldRequestPermission || current.showMapPicker || !hasReceivedFirstSnapshot) {
            return
        }

        val filteredAndSorted = latestRawPackages
            .map { pkg ->
                val dist = calculateDistanceKm(
                    current.userLat,
                    current.userLon,
                    pkg.storeLat,
                    pkg.storeLon
                )
                pkg.copy(distanceKm = dist)
            }
            .filter { it.distanceKm <= current.selectedRadiusKm.toDouble() }
            .sortedBy { it.distanceKm }

        _uiState.update {
            it.copy(
                isLoading = false,
                packages = filteredAndSorted,
                errorMessage = ""
            )
        }
    }
    fun onPermissionResult(granted: Boolean, context: Context) {
        _uiState.update { it.copy(shouldRequestPermission = false) }
        if (granted) {
            fetchGpsLocationAndLoad(context)
        } else {
            _uiState.update { it.copy(isLoading = false, showMapPicker = true) }
        }
    }

    fun openMapPicker() {
        _uiState.update { it.copy(showMapPicker = true) }
    }

    @SuppressLint("MissingPermission")
    fun fetchGpsLocationAndLoad(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = "") }

            val location = getLastKnownDeviceLocation(context)
            if (location != null) {
                setLocationAndLoadPackages(context, location.latitude, location.longitude)
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        showMapPicker = true,
                        errorMessage = "Kon huidige GPS-locatie niet bepalen. Kies je locatie op de kaart."
                    )
                }
            }
        }
    }

    fun onPinSelectedOnMap(context: Context, latitude: Double, longitude: Double) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, showMapPicker = false, errorMessage = "") }
            setLocationAndLoadPackages(context, latitude, longitude)
        }
    }

    private suspend fun setLocationAndLoadPackages(
        context: Context,
        latitude: Double,
        longitude: Double
    ) {
        val municipality = reverseGeocodeMunicipality(context, latitude, longitude)
        val uid = repository.currentUser()?.uid
        if (uid != null) {
            repository.saveCustomerLocation(uid, latitude, longitude, municipality)
        }

        _uiState.update {
            it.copy(
                userLat = latitude,
                userLon = longitude,
                city = municipality
            )
        }
        recalculateAndFilter()
    }

 //   private var allPackagesWithDistance: List<FirebaseRepository.CustomerPackageItem> = emptyList()

    fun setRadiusKm(radiusKm: Int) {
//        applyRadiusFilter(radiusKm)
        _uiState.update { it.copy(selectedRadiusKm = radiusKm) }
        recalculateAndFilter()
    }

//    private fun applyRadiusFilter(radiusKm: Int) {
//        val filtered = allPackagesWithDistance.filter { it.distanceKm <= radiusKm.toDouble() }
//        _uiState.update {
//            it.copy(
//                isLoading = false,
//                selectedRadiusKm = radiusKm,
//                packages = filtered,
//                errorMessage = ""
//            )
//        }
//    }

//    private suspend fun loadAndSortPackages(userLat: Double, userLon: Double) {
//        repository.getAvailablePackagesWithStores()
//            .onSuccess { rawPackages ->
//                allPackagesWithDistance = rawPackages.map { pkg ->
//                    val dist = calculateDistanceKm(userLat, userLon, pkg.storeLat, pkg.storeLon)
//                    pkg.copy(distanceKm = dist)
//                }.sortedBy { it.distanceKm }
//
//                applyRadiusFilter(_uiState.value.selectedRadiusKm)
//            }
//            .onFailure { error ->
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        errorMessage = "Kon pakketten niet laden: ${error.localizedMessage}"
//                    )
//                }
//            }
//    }
    private fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (lat2 == 0.0 && lon2 == 0.0) return 999.0
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] / 1000.0
    }

    @SuppressLint("MissingPermission")
    private fun getLastKnownDeviceLocation(context: Context): Location? {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = locationManager.getProviders(true)
        var bestLocation: Location? = null

        for (provider in providers) {
            val l = locationManager.getLastKnownLocation(provider) ?: continue
            if (bestLocation == null || l.accuracy < bestLocation.accuracy) {
                bestLocation = l
            }
        }
        return bestLocation
    }

    private suspend fun reverseGeocodeMunicipality(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String = withContext(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(context, Locale("nl", "BE"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                        val addr = addresses.firstOrNull()
                        val city = addr?.locality
                            ?: addr?.subAdminArea
                            ?: addr?.adminArea
                            ?: "jouw buurt"
                        cont.resume(city)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                val addr = addresses?.firstOrNull()
                addr?.locality
                    ?: addr?.subAdminArea
                    ?: addr?.adminArea
                    ?: "jouw buurt"
            }
        } catch (e: Exception) {
            "jouw buurt"
        }
    }

    class Factory(private val repository: FirebaseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CustomerHomeViewModel(repository) as T
        }
    }
}