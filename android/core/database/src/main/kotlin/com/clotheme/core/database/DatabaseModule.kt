package com.clotheme.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ClotheMeDatabase =
        Room.databaseBuilder(
            context,
            ClotheMeDatabase::class.java,
            "clotheme.db",
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideUserDao(db: ClotheMeDatabase): UserDao = db.userDao()

    @Provides
    fun provideClothingItemDao(db: ClotheMeDatabase): ClothingItemDao = db.clothingItemDao()

    @Provides
    fun provideCapturedPersonDao(db: ClotheMeDatabase): CapturedPersonDao = db.capturedPersonDao()

    @Provides
    fun provideOutfitDao(db: ClotheMeDatabase): OutfitDao = db.outfitDao()

    @Provides
    fun provideTryOnResultDao(db: ClotheMeDatabase): TryOnResultDao = db.tryOnResultDao()
}
