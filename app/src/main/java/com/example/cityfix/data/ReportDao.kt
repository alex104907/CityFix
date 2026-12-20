
package com.example.cityfix.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update


@Dao
interface ReportDao {

    @Query("SELECT * FROM reports ORDER BY id DESC")
    suspend fun getAll(): List<ReportEntity>

    @Insert
    suspend fun insert(report: ReportEntity)

    @Update
    suspend fun update(report: ReportEntity)

    @Query("UPDATE reports SET status = :newStatus WHERE id = :reportId")
    suspend fun updateStatus(
        reportId: Int,
        newStatus: String
    )

    @Query("DELETE FROM reports WHERE id = :reportId")
    suspend fun delete(reportId: Int)

    @Query("SELECT COUNT(*) FROM reports")
    suspend fun getCount(): Int
}


@Dao
interface UserDao {

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getByUsername(username: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity)

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getCount(): Int
}
