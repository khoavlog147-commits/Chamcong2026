package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.SalaryAdvance
import com.example.data.model.TimeEntry
import com.example.data.model.UserConfig

@Database(entities = [TimeEntry::class, UserConfig::class, SalaryAdvance::class], version = 12, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timeEntryDao(): TimeEntryDao
    abstract fun userConfigDao(): UserConfigDao
    abstract fun salaryAdvanceDao(): SalaryAdvanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE time_entries ADD COLUMN shiftId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN shiftType TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN rawCheckIn INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN rawCheckOut INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN normalizedCheckIn INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN normalizedCheckOut INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN workDay REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN otHours REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN lateMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN earlyLeaveMinutes INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE time_entries ADD COLUMN customBreakDeduction INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN customBreakHours REAL DEFAULT NULL")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_time_entries_userId_date ON time_entries(userId, date)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_time_entries_userId_isWorking ON time_entries(userId, isWorking)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_config ADD COLUMN heSoOtChuNhatDem REAL NOT NULL DEFAULT 2.7")
                db.execSQL("ALTER TABLE user_config ADD COLUMN isThuViec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE time_entries ADD COLUMN isForgotPunch INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_config ADD COLUMN heSoCongCaDem REAL NOT NULL DEFAULT 1.3")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "timesnap_pro_db"
                )
                .addMigrations(MIGRATION_5_6, MIGRATION_7_8, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                .fallbackToDestructiveMigration() // safe for production prototyping iteration
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
