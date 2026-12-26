
package ru.gazelleservice.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.model.AppUser
import ru.gazelleservice.model.UserRole

class AuthRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    companion object {
        private const val MANAGER_USERNAME = "director"
        private const val MANAGER_EMAIL = "sashakravchenko709@gmail.com"
        private const val EMPLOYEE_DOMAIN =
            "@gazelle-service.firebaseapp.com"
    }

    suspend fun signIn(
        username: String,
        password: String
    ): AppUser {

        val normalizedUsername = username.trim().lowercase()

        require(normalizedUsername.isNotBlank()) {
            "Введите логин"
        }

        require(password.isNotBlank()) {
            "Введите пароль"
        }

        val email = if (normalizedUsername == MANAGER_USERNAME) {
            MANAGER_EMAIL
        } else {
            "$normalizedUsername$EMPLOYEE_DOMAIN"
        }

        val result = auth.signInWithEmailAndPassword(
            email,
            password
        ).await()

        val uid = result.user?.uid
            ?: throw Exception("Пользователь не найден")

        val document = db.collection("users")
            .document(uid)
            .get()
            .await()

        if (!document.exists()) {
            auth.signOut()
            throw Exception("Профиль пользователя не найден")
        }

        val activeValue = document.get("active")
if (activeValue == null) {
    auth.signOut()
    throw Exception(
        "Диагностика: UID=$uid; " +
        "путь=${document.reference.path}; " +
        "поля=${document.data?.keys}"
    )
}
        val active = when (activeValue) {
            is Boolean -> activeValue
            is String -> activeValue.equals("true", ignoreCase = true)
            else -> false
        }

        if (!active) {
            auth.signOut()
            throw Exception(
                "Учётная запись заблокирована. Значение active: $activeValue"
            )
        }

        val role = when (document.getString("role")) {
            "manager" -> UserRole.MANAGER
            "mechanic" -> UserRole.MECHANIC
            "driver" -> UserRole.DRIVER
            else -> {
                auth.signOut()
                throw Exception("Неизвестная роль пользователя")
            }
        }

        return AppUser(
            uid = uid,
            fullName = document.getString("fullName") ?: "",
            username = document.getString("username")
                ?: normalizedUsername,
            role = role,
            active = active,
            vehicleIds = document.get("vehicleIds")
                as? List<String> ?: emptyList()
        )
    }

    fun logout() {
        auth.signOut()
    }
}
