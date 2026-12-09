package com.example.grabeat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReservationDao {

    @Query("SELECT * FROM customer_reservations WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeReservationsForCustomer(customerId: String): Flow<List<ReservationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reservations: List<ReservationEntity>)

    @Query("DELETE FROM customer_reservations WHERE customerId = :customerId AND id NOT IN (:activeIds)")
    suspend fun deleteRemovedReservations(customerId: String, activeIds: List<String>)

    @Query("DELETE FROM customer_reservations WHERE customerId = :customerId")
    suspend fun deleteAllForCustomer(customerId: String)

    @Transaction
    suspend fun syncReservations(customerId: String, reservations: List<ReservationEntity>) {
        if (reservations.isEmpty()) {
            deleteAllForCustomer(customerId)
        } else {
            upsertAll(reservations)
            deleteRemovedReservations(customerId, reservations.map { it.id })
        }
    }
}