
package ru.gazelleservice.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.model.Vehicle
import ru.gazelleservice.model.VehicleStatus

class VehicleRepository {

    private val db = FirebaseFirestore.getInstance()
    private val vehicles = db.collection("vehicles")
    private val users = db.collection("users")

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

    suspend fun assignDriver(
        vehicleId: String,
        driverId: String?
    ) {
        require(vehicleId.isNotBlank()) {
            "Не указан автомобиль"
        }

        db.runTransaction { transaction ->

            val vehicleRef = vehicles.document(vehicleId)
            val vehicleSnapshot = transaction.get(vehicleRef)

            check(vehicleSnapshot.exists()) {
                "Автомобиль не найден"
            }

            val oldDriverId =
                vehicleSnapshot.getString("assignedDriverId")

            if (oldDriverId == driverId) {
                return@runTransaction
            }

            val oldDriverRef = oldDriverId
                ?.let { users.document(it) }

            val newDriverRef = driverId
                ?.let { users.document(it) }

            val oldDriverSnapshot = oldDriverRef?.let {
                transaction.get(it)
            }

            val newDriverSnapshot = newDriverRef?.let {
                transaction.get(it)
            }

            if (driverId != null) {
                check(newDriverSnapshot?.exists() == true) {
                    "Водитель не найден"
                }

                check(newDriverSnapshot.getString("role") == "driver") {
                    "Выбранный сотрудник не является водителем"
                }

                check(newDriverSnapshot.getBoolean("active") == true) {
                    "Учётная запись водителя заблокирована"
                }
            }

            if (oldDriverRef != null &&
                oldDriverSnapshot?.exists() == true
            ) {
                val oldIds = (
                    oldDriverSnapshot.get("vehicleIds") as? List<*>
                )?.filterIsInstance<String>() ?: emptyList()

                transaction.update(
                    oldDriverRef,
                    "vehicleIds",
                    oldIds.filter { it != vehicleId }
                )
            }

            if (newDriverRef != null &&
                newDriverSnapshot != null
            ) {
                val newIds = (
                    newDriverSnapshot.get("vehicleIds") as? List<*>
                )?.filterIsInstance<String>() ?: emptyList()

                transaction.update(
                    newDriverRef,
                    "vehicleIds",
                    (newIds + vehicleId).distinct()
                )
            }

            transaction.update(
                vehicleRef,
                "assignedDriverId",
                driverId
            )
        }.await()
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
