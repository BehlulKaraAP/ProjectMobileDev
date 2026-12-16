package com.example.grabeat.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_addresses")
data class CachedAddress(
    @PrimaryKey val cacheKey: String,
    val roundedLat: Double,
    val roundedLon: Double,
    val zoom: Int,
    val streetAndNumber: String,
    val postcode: String,
    val city: String,
    val displayName: String,
    val cachedAt: Long = System.currentTimeMillis()
)