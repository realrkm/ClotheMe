package com.clotheme.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users LIMIT 1")
    fun observePrimaryUser(): Flow<UserEntity?>

    @Query("SELECT * FROM users LIMIT 1")
    suspend fun getPrimaryUser(): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity)

    @Query("DELETE FROM users")
    suspend fun deleteAll()
}

@Dao
interface ClothingItemDao {
    @Query("SELECT * FROM clothing_items ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ClothingItemEntity>>

    @Query("SELECT * FROM clothing_items WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavorites(): Flow<List<ClothingItemEntity>>

    @Query("SELECT * FROM clothing_items WHERE clothingId = :id")
    suspend fun getById(id: String): ClothingItemEntity?

    @Query("SELECT * FROM clothing_items WHERE clothingId IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ClothingItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ClothingItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ClothingItemEntity>)

    @Update
    suspend fun update(item: ClothingItemEntity)

    @Query("UPDATE clothing_items SET isFavorite = :favorite WHERE clothingId = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM clothing_items WHERE clothingId = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM clothing_items")
    suspend fun deleteAll()
}

@Dao
interface CapturedPersonDao {
    @Query("SELECT * FROM captured_persons ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CapturedPersonEntity>>

    @Query("SELECT * FROM captured_persons WHERE captureId = :id")
    suspend fun getById(id: String): CapturedPersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(capture: CapturedPersonEntity)

    @Query("DELETE FROM captured_persons WHERE captureId = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM captured_persons")
    suspend fun deleteAll()
}

@Dao
interface OutfitDao {
    @Query("SELECT * FROM outfits ORDER BY createdAt DESC")
    fun observeAllOutfits(): Flow<List<OutfitEntity>>

    @Query("SELECT * FROM outfit_items WHERE outfitId = :outfitId")
    suspend fun getOutfitItems(outfitId: String): List<OutfitItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOutfit(outfit: OutfitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOutfitItems(items: List<OutfitItemEntity>)

    @Query("UPDATE outfits SET isFavorite = :favorite WHERE outfitId = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM outfits WHERE outfitId = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM outfits")
    suspend fun deleteAll()
}

@Dao
interface TryOnResultDao {
    @Query("SELECT * FROM try_on_results ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TryOnResultEntity>>

    @Query("SELECT * FROM try_on_results WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavorites(): Flow<List<TryOnResultEntity>>

    @Query("SELECT * FROM try_on_results WHERE resultId = :id")
    suspend fun getById(id: String): TryOnResultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(result: TryOnResultEntity)

    @Query("UPDATE try_on_results SET isFavorite = :favorite WHERE resultId = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM try_on_results WHERE resultId = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM try_on_results")
    suspend fun deleteAll()
}
