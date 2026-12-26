
package ru.gazelleservice.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.model.AppUser
import ru.gazelleservice.model.UserRole
import ru.gazelleservice.model.RepairRequest
import ru.gazelleservice.model.RepairStatus

object FirebaseServices {
    val auth: FirebaseAuth by lazy {
        FirebaseAuth.getInstance()
    }

    val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance()
    }
}

class RepairRepository {

    private val requests =
        FirebaseServices.db.collection("repairRequests")

    suspend fun create(request: RepairRequest): String {
        val uid = FirebaseServices.auth.currentUser?.uid
            ?: throw Exception("Необходимо войти в приложение")

        require(request.vehicleId.isNotBlank()) {
            "Не выбран автомобиль"
        }

        require(request.faultTitle.isNotBlank()) {
            "Укажите неисправность"
        }

        val ref = requests.document()
        val now = System.currentTimeMillis()

        val prepared = request.copy(
            id = ref.id,
            driverId = uid,
            status = RepairStatus.NEW,
            createdAt = now,
            updatedAt = now
        )

        ref.set(prepared).await()

        ref.collection("history").add(
            mapOf(
                "status" to RepairStatus.NEW.name,
                "comment" to "Заявка создана водителем",
                "changedBy" to uid,
                "changedAt" to now
            )
        ).await()

        return ref.id
    }

    fun observeForUser(user: AppUser): Query? {
        return when (user.role) {

            UserRole.MANAGER,
            UserRole.MECHANIC -> {
                requests.orderBy(
                    "createdAt",
                    Query.Direction.DESCENDING
                )
            }

            UserRole.DRIVER -> {
                val vehicleIds = user.vehicleIds.distinct().take(30)

                if (vehicleIds.isEmpty()) {
                    null
                } else {
                    requests.whereIn("vehicleId", vehicleIds)
                }
            }
        }
    }

    fun observeAll(): Query {
        return requests.orderBy(
            "createdAt",
            Query.Direction.DESCENDING
        )
    }
}
