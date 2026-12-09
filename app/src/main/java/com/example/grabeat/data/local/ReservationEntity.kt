package com.example.grabeat.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customer_reservations")
data class ReservationEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val bagTitle: String,
    val storeName: String,
    val storeAddress: String,
    val pickupCode: String,
    val quantity: Int,
    val totalPrice: Double,
    val pickupWindow: String,
    val status: String,
    val createdAt: Long
)