package ru.gazelleservice.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import ru.gazelleservice.model.RepairRequest
import ru.gazelleservice.model.RepairStatus
import kotlinx.coroutines.tasks.await

object FirebaseServices {
    val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    // На Android Firestore по умолчанию использует локальный дисковый кэш.
    val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
}

class RepairRepository {
    private val requests = FirebaseServices.db.collection("repairRequests")

    suspend fun create(request: RepairRequest): String {
        val ref = requests.document()
        val now = System.currentTimeMillis()
        val prepared = request.copy(id = ref.id, status = RepairStatus.NEW, createdAt = now, updatedAt = now)
        ref.set(prepared).await()
        ref.collection("history").add(mapOf(
            "status" to RepairStatus.NEW.name,
            "comment" to "Заявка создана водителем",
            "changedBy" to prepared.driverId,
            "changedAt" to now
        )).await()
        return ref.id
    }

    fun observeAll() = requests.orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
}
