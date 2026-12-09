package com.example.grabeat.screens.customer

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.grabeat.data.FirebaseRepository
import com.example.grabeat.data.local.GrabEatDatabase
import com.example.grabeat.data.local.ReservationDao
import com.example.grabeat.data.local.ReservationEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerReservationsUiState(
    val isLoading: Boolean = true,
    val activeReservations: List<ReservationEntity> = emptyList(),
    val pastReservations: List<ReservationEntity> = emptyList(),
    val errorMessage: String = ""
)

class CustomerReservationsViewModel(
    private val repository: FirebaseRepository,
    private val reservationDao: ReservationDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerReservationsUiState())
    val uiState: StateFlow<CustomerReservationsUiState> = _uiState.asStateFlow()

    init {
        observeReservations()
    }

    private fun observeReservations() {
        val uid = repository.currentUser()?.uid
        if (uid == null) {
            _uiState.update {
                it.copy(isLoading = false, errorMessage = "Geen ingelogde gebruiker gevonden.")
            }
            return
        }

        viewModelScope.launch {
            repository.observeCustomerReservationsOfflineFirst(uid, reservationDao)
                .collect { allReservations ->
                    val active = allReservations.filter { it.status == "Gereserveerd" }
                    val past = allReservations.filter { it.status != "Gereserveerd" }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activeReservations = active,
                            pastReservations = past,
                            errorMessage = ""
                        )
                    }
                }
        }
    }

    class Factory(
        private val repository: FirebaseRepository,
        private val context: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val dao = GrabEatDatabase.getDatabase(context).reservationDao()
            return CustomerReservationsViewModel(repository, dao) as T
        }
    }
}