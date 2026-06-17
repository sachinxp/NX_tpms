package com.example.treel_tpms.di

import android.content.Context
import androidx.room.Room
import com.example.treel_tpms.data.db.AppDatabase
import com.example.treel_tpms.data.db.dao.SensorConfigDao
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import com.example.treel_tpms.data.db.dao.TripDao
import com.example.treel_tpms.data.db.dao.VehicleProfileDao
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
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "treel_tpms.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideSensorReadingDao(database: AppDatabase): SensorReadingDao {
        return database.sensorReadingDao()
    }

    @Provides
    fun provideSensorConfigDao(database: AppDatabase): SensorConfigDao {
        return database.sensorConfigDao()
    }

    @Provides
    fun provideTripDao(database: AppDatabase): TripDao {
        return database.tripDao()
    }

    @Provides
    fun provideVehicleProfileDao(database: AppDatabase): VehicleProfileDao {
        return database.vehicleProfileDao()
    }
}
