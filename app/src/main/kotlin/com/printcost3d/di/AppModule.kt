package com.printcost3d.di

import android.content.Context
import androidx.room.Room
import com.printcost3d.data.db.AppDatabase
import com.printcost3d.data.db.FilamentDao
import com.printcost3d.data.db.PrinterDao
import com.printcost3d.data.db.ProjectDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.json.Json

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        prettyPrint = false
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "printcost.db")
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun providePrinterDao(db: AppDatabase): PrinterDao = db.printerDao()

    @Provides
    fun provideFilamentDao(db: AppDatabase): FilamentDao = db.filamentDao()

    @Provides
    fun provideProjectDao(db: AppDatabase): ProjectDao = db.projectDao()
}
