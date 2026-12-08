package com.printcost3d.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [PrinterEntity::class, FilamentEntity::class, ProjectEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun printerDao(): PrinterDao
    abstract fun filamentDao(): FilamentDao
    abstract fun projectDao(): ProjectDao
}
