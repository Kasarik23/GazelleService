
package ru.gazelleservice.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.model.Vehicle
import ru.gazelleservice.model.VehicleStatus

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
            "active" to (vehicle.status != VehicleStatus.INACTIVE),
            "status" to vehicle.status.name
        )

        ref.set(data).await()
        return ref.id
    }

    suspend fun getAll(): List<Vehicle> {
        return vehicles.get().await().documents.mapNotNull { doc ->

            val active = doc.getBoolean("active") ?: true

            val status = doc.getString("status")
                ?.let {
                    runCatching {
                        VehicleStatus.valueOf(it)
                    }.getOrNull()
                }
                ?: if (active) {
                    VehicleStatus.WORKING
                } else {
                    VehicleStatus.INACTIVE
                }

            Vehicle(
                id = doc.id,
                plateNumber = doc.getString("plateNumber") ?: "",
                model = doc.getString("model") ?: "ГАЗель Бизнес",
                vin = doc.getString("vin") ?: "",
                year = doc.getLong("year")?.toInt(),
                assignedDriverId = doc.getString("assignedDriverId"),
                active = status != VehicleStatus.INACTIVE,
                status = status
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
            "active" to (vehicle.status != VehicleStatus.INACTIVE),
            "status" to vehicle.status.name
        )

        vehicles.document(vehicle.id).update(data).await()
    }

    suspend fun setStatus(id: String, status: VehicleStatus) {
        vehicles.document(id).update(
            mapOf(
                "status" to status.name,
                "active" to (status != VehicleStatus.INACTIVE)
            )
        ).await()
    }

    suspend fun setActive(id: String, active: Boolean) {
        setStatus(
            id,
            if (active) VehicleStatus.WORKING
            else VehicleStatus.INACTIVE
        )
    }
}
