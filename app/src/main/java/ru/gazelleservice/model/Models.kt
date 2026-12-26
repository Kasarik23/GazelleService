
package ru.gazelleservice.model

/** Роли пользователей приложения. */
enum class UserRole {
    MANAGER, MECHANIC, DRIVER
}

enum class RepairStatus {
    NEW,
    ACCEPTED,
    PARTS_ORDERED,
    READY_FOR_REPAIR,
    IN_REPAIR,
    COMPLETED,
    REJECTED
}

enum class VehicleStatus(val title: String) {
    WORKING("Работает"),
    REPAIR("На ремонте"),
    INACTIVE("Не используется")
}

enum class FaultCategory(val title: String) {
    ENGINE("Двигатель"),
    ELECTRICAL("Электрика и проводка"),
    BRAKES("Тормозная система"),
    SUSPENSION("Подвеска и ходовая"),
    TRANSMISSION("КПП и сцепление"),
    COOLING("Система охлаждения"),
    EXHAUST("Выхлопная система"),
    BODY("Кузов и оборудование"),
    OTHER("Другое")
}

data class AppUser(
    val uid: String = "",
    val fullName: String = "",
    val username: String = "",
    val role: UserRole = UserRole.DRIVER,
    val active: Boolean = true,
    val vehicleIds: List<String> = emptyList()
)

data class Vehicle(
    val id: String = "",
    val plateNumber: String = "",
    val model: String = "ГАЗель Бизнес",
    val vin: String = "",
    val year: Int? = null,
    val assignedDriverId: String? = null,
    val active: Boolean = true,
    val status: VehicleStatus = VehicleStatus.WORKING
)

data class RepairRequest(
    val id: String = "",
    val vehicleId: String = "",
    val vehiclePlate: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val category: FaultCategory = FaultCategory.OTHER,
    val faultTitle: String = "",
    val description: String = "",
    val status: RepairStatus = RepairStatus.NEW,
    val mechanicComment: String = "",
    val parts: List<String> = emptyList(),
    val photoUrls: List<String> = emptyList(),
    val partsCost: Long = 0,
    val laborCost: Long = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

data class StatusHistory(
    val status: RepairStatus = RepairStatus.NEW,
    val comment: String = "",
    val changedBy: String = "",
    val changedAt: Long = 0
)
