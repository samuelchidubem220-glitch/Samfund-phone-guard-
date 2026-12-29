package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.DeviceEntity
import com.example.data.model.LocationPointEntity
import com.example.data.model.SecurityAlertEntity
import com.example.data.model.StolenReportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PhoneGuardDao {
    // Devices
    @Query("SELECT * FROM devices ORDER BY isCurrentDevice DESC, lastSeenMillis DESC")
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT COUNT(*) FROM devices")
    suspend fun getDeviceCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevices(devices: List<DeviceEntity>)

    @Update
    suspend fun updateDevice(device: DeviceEntity)

    @Query("DELETE FROM devices WHERE id = :deviceId")
    suspend fun deleteDeviceById(deviceId: String)

    // Location History
    @Query("SELECT * FROM location_history ORDER BY timestampMillis DESC")
    fun observeAllLocationHistory(): Flow<List<LocationPointEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocationPoint(point: LocationPointEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocationPoints(points: List<LocationPointEntity>)

    @Query("DELETE FROM location_history")
    suspend fun clearAllLocationHistory()

    @Query("DELETE FROM location_history WHERE deviceId = :deviceId")
    suspend fun clearLocationHistoryForDevice(deviceId: String)

    // Security Alerts
    @Query("SELECT * FROM security_alerts ORDER BY timestampMillis DESC")
    fun observeAlerts(): Flow<List<SecurityAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: SecurityAlertEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlerts(alerts: List<SecurityAlertEntity>)

    @Query("UPDATE security_alerts SET isRead = 1 WHERE id = :alertId")
    suspend fun markAlertRead(alertId: Long)

    @Query("UPDATE security_alerts SET isRead = 1")
    suspend fun markAllAlertsRead()

    @Query("DELETE FROM security_alerts WHERE id = :alertId")
    suspend fun deleteAlert(alertId: Long)

    // Stolen Reports
    @Query("SELECT * FROM stolen_reports ORDER BY createdAtMillis DESC")
    fun observeStolenReports(): Flow<List<StolenReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStolenReport(report: StolenReportEntity)

    @Query("DELETE FROM devices")
    suspend fun deleteAllDevices()

    @Query("DELETE FROM security_alerts")
    suspend fun deleteAllAlerts()

    @Query("DELETE FROM stolen_reports")
    suspend fun deleteAllStolenReports()
}
