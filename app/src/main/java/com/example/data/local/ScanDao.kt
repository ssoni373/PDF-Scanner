package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ScanDocumentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {
    @Query("SELECT * FROM scan_items ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ScanDocumentEntity>>

    @Query("SELECT * FROM scan_items WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ScanDocumentEntity?>

    @Query("SELECT * FROM scan_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScanDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScanDocumentEntity): Long

    @Update
    suspend fun update(entity: ScanDocumentEntity)

    @Query("DELETE FROM scan_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scan_items")
    suspend fun deleteAll()
}
