
package ru.gazelleservice.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.model.Vehicle

class VehicleRepository {

    private val vehicles =
        FirebaseFirestore.getInstance().collection("vehicles")

    suspend fun add(vehicle: Vehicle): String {
        require(vehicle.plateNumber.isNotBlank()) {
            "Укажите госномер автомобиля"
        }

        val ref = vehicles.document()

        val data = mapOf(
            "id" to ref.id,
            "plateNumber" to vehicle.plateNumber.trim().uppercase(),
            "model" to vehicle.model,
            "vin" to vehicle.vin.trim(),
            "year" to vehicle.year,
            "assignedDriverId" to vehicle.assignedDriverId,
            "active" to vehicle.active
        )

        ref.set(data).await()
        return ref.id
    }

    suspend fun getAll(): List<Vehicle> {
        return vehicles.get().await().documents.mapNotNull { doc ->
            Vehicle(
                id = doc.id,
                plateNumber = doc.getString("plateNumber") ?: "",
                model = doc.getString("model") ?: "ГАЗель Бизнес",
                vin = doc.getString("vin") ?: "",
                year = doc.getLong("year")?.toInt(),
                assignedDriverId = doc.getString("assignedDriverId"),
                active = doc.getBoolean("active") ?: true
            )
        }
    }

    suspend fun update(vehicle: Vehicle) {
        require(vehicle.id.isNotBlank()) {
            "Не указан ID автомобиля"
        }

        val data = mapOf(
            "plateNumber" to vehicle.plateNumber.trim().uppercase(),
            "model" to vehicle.model,
            "vin" to vehicle.vin.trim(),
            "year" to vehicle.year,
            "assignedDriverId" to vehicle.assignedDriverId,
            "active" to vehicle.active
        )

        vehicles.document(vehicle.id).update(data).await()
    }

    suspend fun setActive(id: String, active: Boolean) {
        vehicles.document(id)
            .update("active", active)
            .await()
    }
}
