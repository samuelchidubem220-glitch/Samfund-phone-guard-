package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.AlertSeverity
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.LocationPointEntity
import com.example.data.model.SecurityAlertEntity
import com.example.data.model.StolenReportEntity

class PhoneGuardConverters {
    @TypeConverter
    fun fromDeviceStatus(value: DeviceStatus): String = value.name

    @TypeConverter
    fun toDeviceStatus(value: String): DeviceStatus =
        runCatching { DeviceStatus.valueOf(value) }.getOrDefault(DeviceStatus.OFFLINE)

    @TypeConverter
    fun fromAlertSeverity(value: AlertSeverity): String = value.name

    @TypeConverter
    fun toAlertSeverity(value: String): AlertSeverity =
        runCatching { AlertSeverity.valueOf(value) }.getOrDefault(AlertSeverity.INFO)
}

@Database(
    entities = [
        DeviceEntity::class,
        LocationPointEntity::class,
        SecurityAlertEntity::class,
        StolenReportEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(PhoneGuardConverters::class)
abstract class PhoneGuardDatabase : RoomDatabase() {
    abstract fun dao(): PhoneGuardDao

    companion object {
        @Volatile
        private var INSTANCE: PhoneGuardDatabase? = null

        fun getInstance(context: Context): PhoneGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhoneGuardDatabase::class.java,
                    "phone_guard_db",
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
