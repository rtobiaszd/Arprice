package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stores",
    indices = [
        Index(value = ["geohash"], unique = false),
        Index(value = ["googlePlaceId"], unique = true)
    ]
)
data class StoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val geohash: String,
    val lastVisitedAt: Long = System.currentTimeMillis(),
    val googlePlaceId: String? = null,
    val address: String? = null,
    val category: String? = null,
    val isAutoMatched: Boolean = false
)
