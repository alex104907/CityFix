
package com.example.cityfix.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    val title: String,
    val category: String,
    val description: String,
    val address: String,

    val status: String = "Новое",
    val photoPath: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,

    // Логин пользователя, создавшего обращение.
    // null — для обращений, созданных до внедрения авторизации.
    val authorUsername: String? = null
)

@Entity(tableName = "users")
data class UserEntity(
    // Логин одновременно является первичным ключом.
    @PrimaryKey
    val username: String,

    // Здесь будет храниться хеш пароля, а не сам пароль.
    val passwordHash: String,

    // USER или DISPATCHER.
    val role: String
)
