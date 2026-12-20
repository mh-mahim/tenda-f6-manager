package com.tendaf6.manager.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "known_devices")
data class KnownDeviceEntity(
    @PrimaryKey val mac: String,
    val hostname: String,
    val alias: String,
    val isTrusted: Boolean = false,
    val isVip: Boolean = false,
    val firstSeenAtMs: Long,
    val lastSeenAtMs: Long,
    val lastIp: String = "",
)

@Entity(tableName = "automation_logs")
data class AutomationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val category: String, // "UNKNOWN_DEVICE", "PROFILE", "SCHEDULE", "ADMIN", "SYSTEM"
    val title: String,
    val detail: String,
    val mac: String = "",
)

enum class ScheduleActionType {
    REBOOT,
    WIFI_OFF,
    WIFI_ON,
    FAIR_MODE,
    UNLIMITED_MODE,
}

@Entity(tableName = "custom_schedules")
data class CustomScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val actionType: String, // ScheduleActionType.name
    val hour: Int,
    val minute: Int,
    /** Bitmask Mon=1..Sun=64; 127 = every day. */
    val daysMask: Int = 127,
    val enabled: Boolean = true,
)

@Entity(tableName = "syslog_lines")
data class SyslogLineEntity(
    @PrimaryKey val hashKey: String,
    val lineNumber: Int,
    val routerTimestamp: String,
    val category: String, // "PPPoE", "DHCP", "SNTP", "SYSTEM"
    val rawLine: String,
    val capturedAtMs: Long,
)

@Entity(tableName = "isp_outages")
data class IspOutageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val detectedAtMs: Long,
    val eventType: String, // "ISP_DROP", "ROUTER_REBOOT", "IP_CHANGE"
    val detail: String,
    val oldIp: String = "",
    val newIp: String = "",
)

@Entity(tableName = "config_snapshots")
data class ConfigSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val reason: String,
    val filePath: String,
    val sizeBytes: Long,
)

@Dao
interface KnownDeviceDao {
    @Query("SELECT * FROM known_devices ORDER BY isVip DESC, isTrusted DESC, lastSeenAtMs DESC")
    fun observeAll(): Flow<List<KnownDeviceEntity>>

    @Query("SELECT * FROM known_devices")
    suspend fun getAll(): List<KnownDeviceEntity>

    @Query("SELECT * FROM known_devices WHERE mac = :mac LIMIT 1")
    suspend fun getByMac(mac: String): KnownDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: KnownDeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<KnownDeviceEntity>)

    @Query("UPDATE known_devices SET isTrusted = :trusted WHERE mac = :mac")
    suspend fun setTrusted(mac: String, trusted: Boolean)

    @Query("UPDATE known_devices SET isVip = :vip WHERE mac = :mac")
    suspend fun setVip(mac: String, vip: Boolean)

    @Query("DELETE FROM known_devices WHERE mac = :mac")
    suspend fun delete(mac: String)
}

@Dao
interface AutomationLogDao {
    @Query("SELECT * FROM automation_logs ORDER BY timestampMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<AutomationLogEntity>>

    @Insert
    suspend fun insert(log: AutomationLogEntity)

    @Query("DELETE FROM automation_logs")
    suspend fun clearAll()

    @Query("DELETE FROM automation_logs WHERE id NOT IN (SELECT id FROM automation_logs ORDER BY timestampMs DESC LIMIT 200)")
    suspend fun trimOld()
}

@Dao
interface CustomScheduleDao {
    @Query("SELECT * FROM custom_schedules ORDER BY hour ASC, minute ASC")
    fun observeAll(): Flow<List<CustomScheduleEntity>>

    @Query("SELECT * FROM custom_schedules WHERE enabled = 1")
    suspend fun getEnabled(): List<CustomScheduleEntity>

    @Query("SELECT * FROM custom_schedules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: CustomScheduleEntity): Long

    @Query("UPDATE custom_schedules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM custom_schedules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SyslogDao {
    @Query("SELECT * FROM syslog_lines ORDER BY capturedAtMs DESC, lineNumber DESC LIMIT 300")
    fun observeRecent(): Flow<List<SyslogLineEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(lines: List<SyslogLineEntity>): List<Long>

    @Query("DELETE FROM syslog_lines")
    suspend fun clearAll()
}

@Dao
interface IspOutageDao {
    @Query("SELECT * FROM isp_outages ORDER BY detectedAtMs DESC LIMIT 100")
    fun observeAll(): Flow<List<IspOutageEntity>>

    @Insert
    suspend fun insert(event: IspOutageEntity)

    @Query("DELETE FROM isp_outages")
    suspend fun clearAll()
}

@Dao
interface ConfigSnapshotDao {
    @Query("SELECT * FROM config_snapshots ORDER BY timestampMs DESC LIMIT 20")
    fun observeAll(): Flow<List<ConfigSnapshotEntity>>

    @Insert
    suspend fun insert(snapshot: ConfigSnapshotEntity)

    @Query("DELETE FROM config_snapshots WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        KnownDeviceEntity::class,
        AutomationLogEntity::class,
        CustomScheduleEntity::class,
        SyslogLineEntity::class,
        IspOutageEntity::class,
        ConfigSnapshotEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun knownDeviceDao(): KnownDeviceDao
    abstract fun automationLogDao(): AutomationLogDao
    abstract fun customScheduleDao(): CustomScheduleDao
    abstract fun syslogDao(): SyslogDao
    abstract fun ispOutageDao(): IspOutageDao
    abstract fun configSnapshotDao(): ConfigSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS syslog_lines (
                        hashKey TEXT NOT NULL PRIMARY KEY,
                        lineNumber INTEGER NOT NULL,
                        routerTimestamp TEXT NOT NULL,
                        category TEXT NOT NULL,
                        rawLine TEXT NOT NULL,
                        capturedAtMs INTEGER NOT NULL
                    )"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS speed_test_results (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        mode TEXT NOT NULL,
                        serverLabel TEXT NOT NULL,
                        downloadMbps REAL NOT NULL,
                        uploadMbps REAL NOT NULL,
                        internetPingMs REAL NOT NULL,
                        routerPingMs REAL NOT NULL,
                        jitterMs REAL NOT NULL
                    )"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS isp_outages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        detectedAtMs INTEGER NOT NULL,
                        eventType TEXT NOT NULL,
                        detail TEXT NOT NULL,
                        oldIp TEXT NOT NULL,
                        newIp TEXT NOT NULL
                    )"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS config_snapshots (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        filePath TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL
                    )"""
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS speed_test_results")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tenda_f6_manager.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build().also {
                        INSTANCE = it
                    }
            }
        }
    }
}
