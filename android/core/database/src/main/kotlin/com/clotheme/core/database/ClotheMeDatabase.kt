package com.clotheme.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        ClothingItemEntity::class,
        CapturedPersonEntity::class,
        OutfitEntity::class,
        OutfitItemEntity::class,
        TryOnResultEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ClotheMeDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun clothingItemDao(): ClothingItemDao
    abstract fun capturedPersonDao(): CapturedPersonDao
    abstract fun outfitDao(): OutfitDao
    abstract fun tryOnResultDao(): TryOnResultDao
}
