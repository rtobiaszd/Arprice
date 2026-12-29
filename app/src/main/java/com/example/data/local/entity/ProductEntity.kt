package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [Index(value = ["normalizedName", "standardUnit", "packageSize"])]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val normalizedName: String,
    val brand: String?,
    val category: String,
    val standardUnit: String,
    val packageSize: Double
)
