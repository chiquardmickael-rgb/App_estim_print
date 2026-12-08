package com.printcost3d.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Les objets métier sont stockés en JSON ; quelques colonnes servent au tri et à la recherche. */
@Entity(tableName = "printers")
data class PrinterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val json: String,
    val position: Int = 0
)

@Entity(tableName = "filaments")
data class FilamentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val json: String,
    val position: Int = 0
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val client: String,
    val json: String,
    val partCount: Int,
    val totalQuantity: Int,
    val totalCost: Double,
    val totalPrice: Double,
    val netProfit: Double,
    val createdAt: Long,
    val updatedAt: Long
)
