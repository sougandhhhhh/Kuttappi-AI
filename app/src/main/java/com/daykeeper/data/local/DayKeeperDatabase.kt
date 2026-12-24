package com.daykeeper.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.daykeeper.data.local.converter.Converters
import com.daykeeper.data.local.dao.AlarmDao
import com.daykeeper.data.local.dao.CategoryDao
import com.daykeeper.data.local.dao.EventDao
import com.daykeeper.data.local.dao.ReminderDao
import com.daykeeper.data.local.entity.AlarmEntity
import com.daykeeper.data.local.entity.CategoryEntity
import com.daykeeper.data.local.entity.EventEntity
import com.daykeeper.data.local.entity.ReminderEntity

@Database(
    entities = [EventEntity::class, CategoryEntity::class, ReminderEntity::class, AlarmEntity::class],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class DayKeeperDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun categoryDao(): CategoryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun alarmDao(): AlarmDao

    companion object {
        @Volatile private var INSTANCE: DayKeeperDatabase? = null

        fun getInstance(context: Context): DayKeeperDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    DayKeeperDatabase::class.java,
                    "daykeeper.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `alarms` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `trigger_at_millis` INTEGER NOT NULL,
                        `repeat` TEXT NOT NULL,
                        `is_enabled` INTEGER NOT NULL,
                        `sound_enabled` INTEGER NOT NULL,
                        `vibrate_enabled` INTEGER NOT NULL,
                        `created_at_millis` INTEGER NOT NULL,
                        `updated_at_millis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_alarms_date` ON `alarms` (`date`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_alarms_is_enabled` ON `alarms` (`is_enabled`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_alarms_trigger_at_millis` ON `alarms` (`trigger_at_millis`)")
            }
        }
    }
}
