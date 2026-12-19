
package com.example.cityfix.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReportEntity::class,
        UserEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class CityFixDatabase : RoomDatabase() {

    abstract fun reportDao(): ReportDao

    abstract fun userDao(): UserDao

    companion object {

        @Volatile
        private var INSTANCE: CityFixDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE reports ADD COLUMN photoPath TEXT"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE reports ADD COLUMN latitude REAL"
                )

                db.execSQL(
                    "ALTER TABLE reports ADD COLUMN longitude REAL"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {

                // Добавляем автора к существующим обращениям.
                db.execSQL(
                    "ALTER TABLE reports ADD COLUMN authorUsername TEXT"
                )

                // Создаём таблицу пользователей.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS users (
                        username TEXT NOT NULL,
                        passwordHash TEXT NOT NULL,
                        role TEXT NOT NULL,
                        PRIMARY KEY(username)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): CityFixDatabase {
            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CityFixDatabase::class.java,
                    "cityfix_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4
                    )
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
