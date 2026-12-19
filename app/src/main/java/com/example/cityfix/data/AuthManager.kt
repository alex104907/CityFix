
package com.example.cityfix.data

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AuthManager {

    private const val PREFS_NAME = "cityfix_session"
    private const val SESSION_USERNAME = "username"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH = 256
    private const val SALT_LENGTH = 16

    // Создание хеша пароля с уникальной солью.
    private fun hashPassword(password: String): String {
        val salt = ByteArray(SALT_LENGTH)
        SecureRandom().nextBytes(salt)

        val spec = PBEKeySpec(
            password.toCharArray(),
            salt,
            ITERATIONS,
            KEY_LENGTH
        )

        val hash = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(spec)
            .encoded

        spec.clearPassword()

        return Base64.encodeToString(salt, Base64.NO_WRAP) +
                ":" +
                Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    // Проверка пароля.
    private fun verifyPassword(
        password: String,
        storedHash: String
    ): Boolean {
        return try {
            val parts = storedHash.split(":")
            if (parts.size != 2) return false

            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val expectedHash = Base64.decode(parts[1], Base64.NO_WRAP)

            val spec = PBEKeySpec(
                password.toCharArray(),
                salt,
                ITERATIONS,
                KEY_LENGTH
            )

            val actualHash = SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec)
                .encoded

            spec.clearPassword()

            actualHash.contentEquals(expectedHash)
        } catch (e: Exception) {
            false
        }
    }

    // Создание тестовых пользователей при первом запуске.
    suspend fun createDefaultUsers(userDao: UserDao) {

        val defaultUsers = listOf(
            Triple("user1", "user123", "USER"),
            Triple("user2", "user123", "USER"),
            Triple("dispatcher", "admin123", "DISPATCHER")
        )

        defaultUsers.forEach { (username, password, role) ->

            if (userDao.getByUsername(username) == null) {
                userDao.insert(
                    UserEntity(
                        username = username,
                        passwordHash = hashPassword(password),
                        role = role
                    )
                )
            }
        }
    }

    // Авторизация.
    suspend fun login(
        userDao: UserDao,
        username: String,
        password: String
    ): UserEntity? {

        val user = userDao.getByUsername(username.trim())
            ?: return null

        return if (verifyPassword(password, user.passwordHash)) {
            user
        } else {
            null
        }
    }

    // Сохранение текущей сессии.
    fun saveSession(context: Context, username: String) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putString(SESSION_USERNAME, username)
            .apply()
    }

    // Получение сохранённого логина.
    fun getSavedUsername(context: Context): String? {
        return context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(SESSION_USERNAME, null)
    }

    // Выход из аккаунта.
    fun logout(context: Context) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .remove(SESSION_USERNAME)
            .apply()
    }
}
