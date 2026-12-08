package com.printcost3d.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printers ORDER BY position, id")
    fun observeAll(): Flow<List<PrinterEntity>>

    @Query("SELECT * FROM printers ORDER BY position, id")
    suspend fun getAll(): List<PrinterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PrinterEntity): Long

    @Update
    suspend fun update(entity: PrinterEntity)

    @Query("DELETE FROM printers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM printers")
    suspend fun clear()
}

@Dao
interface FilamentDao {
    @Query("SELECT * FROM filaments ORDER BY position, id")
    fun observeAll(): Flow<List<FilamentEntity>>

    @Query("SELECT * FROM filaments ORDER BY position, id")
    suspend fun getAll(): List<FilamentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FilamentEntity): Long

    @Update
    suspend fun update(entity: FilamentEntity)

    @Query("DELETE FROM filaments WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM filaments")
    suspend fun clear()
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE name LIKE '%' || :query || '%' OR client LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun search(query: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    suspend fun getAll(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM projects")
    suspend fun clear()
}
