package ru.gazelleservice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.data.VehicleRepository
import ru.gazelleservice.model.Vehicle
import ru.gazelleservice.model.VehicleStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DriverItem(
    val id: String,
    val fullName: String,
    val username: String
)

private data class VehicleHistoryEvent(
    val status: String,
    val comment: String,
    val changedAt: Long
)

private data class VehicleHistoryItem(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val status: String,
    val mechanicComment: String,
    val createdAt: Long,
    val events: List<VehicleHistoryEvent>
)

@Composable
fun VehicleScreen(
    modifier: Modifier = Modifier
) {
    val repository = remember { VehicleRepository() }
    val db = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()

    var vehicles by remember { mutableStateOf<List<Vehicle>>(emptyList()) }
    var drivers by remember { mutableStateOf<List<DriverItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var showDialog by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var assigningVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var savingAssignment by remember { mutableStateOf(false) }

    var historyVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var historyItems by remember {
        mutableStateOf<List<VehicleHistoryItem>>(emptyList())
    }
    var historyLoading by remember { mutableStateOf(false) }
    var historyError by remember { mutableStateOf("") }

    fun loadData() {
        scope.launch {
            loading = true
            error = ""

            try {
                vehicles = repository.getAll()

                val snapshot = db.collection("users")
                    .whereEqualTo("role", "driver")
                    .get()
                    .await()

                drivers = snapshot.documents.mapNotNull { doc ->
                    if (doc.getBoolean("active") != true) {
                        null
                    } else {
                        DriverItem(
                            id = doc.id,
                            fullName = doc.getString("fullName") ?: "",
                            username = doc.getString("username") ?: ""
                        )
                    }
                }.sortedBy { it.fullName.lowercase() }

            } catch (e: Exception) {
                error = e.message ?: "Не удалось загрузить данные"
            } finally {
                loading = false
            }
        }
    }

    fun loadVehicleHistory(vehicle: Vehicle) {
        scope.launch {
            historyLoading = true
            historyError = ""
            historyItems = emptyList()

            try {
                val snapshot = db.collection("repairRequests")
                    .whereEqualTo("vehicleId", vehicle.id)
                    .get()
                    .await()

                val result = snapshot.documents.map { doc ->
                    val historySnapshot = doc.reference
                        .collection("history")
                        .orderBy("changedAt")
                        .get()
                        .await()

                    val events = historySnapshot.documents.map { history ->
                        VehicleHistoryEvent(
                            status = history.getString("status") ?: "",
                            comment = history.getString("comment") ?: "",
                            changedAt = history.getLong("changedAt") ?: 0L
                        )
                    }

                    VehicleHistoryItem(
                        id = doc.id,
                        title = doc.getString("faultTitle") ?: "Неисправность",
                        category = doc.getString("category") ?: "",
                        description = doc.getString("description") ?: "",
                        status = doc.getString("status") ?: "",
                        mechanicComment = doc.getString("mechanicComment") ?: "",
                        createdAt = doc.getLong("createdAt") ?: 0L,
                        events = events
                    )
                }.sortedByDescending { it.createdAt }

                historyItems = result

            } catch (e: Exception) {
                historyError = e.message
                    ?: "Не удалось загрузить историю автомобиля"
            } finally {
                historyLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadData()
    }

    val driverNames = drivers.associate {
        it.id to it.fullName
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Автопарк",
                style = MaterialTheme.typography.headlineSmall
            )

            Button(onClick = {
                editingVehicle = null
                showDialog = true
            }) {
                Text("Добавить")
            }
        }

        OutlinedButton(
            onClick = { loadData() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading
        ) {
            Text("Обновить данные")
        }

        if (error.isNotBlank()) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (loading) {
            CircularProgressIndicator()
        } else if (vehicles.isEmpty()) {
            Text("Автомобилей пока нет. Добавьте первую ГАЗель.")
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(vehicles, key = { it.id }) { vehicle ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                historyVehicle = vehicle
                                loadVehicleHistory(vehicle)
                            }
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                vehicle.plateNumber,
                                style = MaterialTheme.typography.titleLarge
                            )

                            Text(vehicle.model)

                            Text(
                                "VIN: ${vehicle.vin.ifBlank { "Не указан" }}"
                            )

                            Text(
                                "Год: ${vehicle.year ?: "Не указан"}"
                            )

                            Text(
                                "Статус: ${vehicle.status.title}",
                                style = MaterialTheme.typography.titleMedium
                            )

                            val assignedName = vehicle.assignedDriverId
                                ?.let { driverNames[it] }

                            Text(
                                "Водитель: ${
                                    assignedName ?: if (
                                        vehicle.assignedDriverId != null
                                    ) {
                                        "Не найден в списке"
                                    } else {
                                        "Не назначен"
                                    }
                                }"
                            )

                            OutlinedButton(
                                onClick = {
                                    assigningVehicle = vehicle
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Назначить водителя")
                            }

                            OutlinedButton(
                                onClick = {
                                    editingVehicle = vehicle
                                    showDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Изменить автомобиль")
                            }

                            Text(
                                "Нажмите на карточку, чтобы открыть историю заявок",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        VehicleDialog(
            vehicle = editingVehicle,
            onDismiss = { showDialog = false },
            onSave = { plate, model, vin, year, status ->
                scope.launch {
                    try {
                        val old = editingVehicle

                        if (old == null) {
                            repository.add(
                                Vehicle(
                                    plateNumber = plate,
                                    model = model,
                                    vin = vin,
                                    year = year,
                                    status = status
                                )
                            )
                        } else {
                            repository.update(
                                old.copy(
                                    plateNumber = plate,
                                    model = model,
                                    vin = vin,
                                    year = year,
                                    status = status,
                                    active = status != VehicleStatus.INACTIVE
                                )
                            )
                        }

                        showDialog = false
                        loadData()
                    } catch (e: Exception) {
                        error = e.message
                            ?: "Не удалось сохранить автомобиль"
                    }
                }
            }
        )
    }

    assigningVehicle?.let { vehicle ->
        var selectedDriverId by remember(vehicle) {
            mutableStateOf(vehicle.assignedDriverId ?: "")
        }

        var menuExpanded by remember {
            mutableStateOf(false)
        }

        AlertDialog(
            onDismissRequest = {
                if (!savingAssignment) {
                    assigningVehicle = null
                }
            },
            title = {
                Text("Назначение водителя")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Автомобиль: ${vehicle.plateNumber}")

                    Box {
                        OutlinedButton(
                            onClick = {
                                menuExpanded = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !savingAssignment
                        ) {
                            Text(
                                drivers.firstOrNull {
                                    it.id == selectedDriverId
                                }?.fullName ?: "Выберите водителя"
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = {
                                menuExpanded = false
                            }
                        ) {
                            drivers.forEach { driver ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${driver.fullName} (${driver.username})"
                                        )
                                    },
                                    onClick = {
                                        selectedDriverId = driver.id
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (drivers.isEmpty()) {
                        Text("Активных водителей пока нет.")
                    }

                    if (savingAssignment) {
                        CircularProgressIndicator()
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            savingAssignment = true

                            try {
                                repository.assignDriver(
                                    vehicle.id,
                                    selectedDriverId.ifBlank { null }
                                )

                                assigningVehicle = null
                                loadData()
                            } catch (e: Exception) {
                                error = e.message
                                    ?: "Не удалось назначить водителя"
                            } finally {
                                savingAssignment = false
                            }
                        }
                    },
                    enabled = !savingAssignment &&
                        (selectedDriverId.isNotBlank() ||
                            vehicle.assignedDriverId != null)
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                Row {
                    if (vehicle.assignedDriverId != null) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    savingAssignment = true

                                    try {
                                        repository.assignDriver(
                                            vehicle.id,
                                            null
                                        )
                                        assigningVehicle = null
                                        loadData()
                                    } catch (e: Exception) {
                                        error = e.message
                                            ?: "Не удалось снять водителя"
                                    } finally {
                                        savingAssignment = false
                                    }
                                }
                            },
                            enabled = !savingAssignment
                        ) {
                            Text("Снять водителя")
                        }
                    }

                    TextButton(
                        onClick = {
                            assigningVehicle = null
                        },
                        enabled = !savingAssignment
                    ) {
                        Text("Отмена")
                    }
                }
            }
        )
    }
        historyVehicle?.let { vehicle ->
        AlertDialog(
            onDismissRequest = {
                historyVehicle = null
            },
            title = {
                Text("История ${vehicle.plateNumber}")
            },
            text = {
                Column {
                    when {
                        historyLoading -> {
                            CircularProgressIndicator()
                        }

                        historyError.isNotBlank() -> {
                            Text(
                                historyError,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        historyItems.isEmpty() -> {
                            Text("Заявок по этому автомобилю пока нет.")
                        }

                        else -> {
                            val totalRequests = historyItems.size

                            val completedRequests = historyItems.count {
                                it.status == "COMPLETED"
                            }

                            val activeRequests = historyItems.count {
                                it.status in listOf(
                                    "ACCEPTED",
                                    "PARTS_ORDERED",
                                    "READY_FOR_REPAIR",
                                    "IN_REPAIR"
                                )
                            }

                            val lastRepair = historyItems
                                .flatMap { item ->
                                    item.events.filter {
                                        it.status == "COMPLETED"
                                    }
                                }
                                .maxByOrNull { it.changedAt }

                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "Сводка автомобиля",
                                        style = MaterialTheme.typography.titleMedium
                                    )

                                    Text("Всего заявок: $totalRequests")
                                    Text("Завершённых ремонтов: $completedRequests")
                                    Text("Заявок в работе: $activeRequests")

                                    Text(
                                        "Последний ремонт: ${
                                            lastRepair?.let {
                                                formatHistoryDate(it.changedAt)
                                            } ?: "Ещё не было"
                                        }"
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            LazyColumn(
                                modifier = Modifier.heightIn(max = 400.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    historyItems,
                                    key = { it.id }
                                ) { item ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                item.title,
                                                style = MaterialTheme.typography.titleMedium
                                            )

                                            Text("Категория: ${item.category}")

                                            Text(
                                                "Создана: ${
                                                    formatHistoryDate(item.createdAt)
                                                }"
                                            )

                                            Text(
                                                "Статус: ${historyStatusTitle(item.status)}"
                                            )

                                            if (item.description.isNotBlank()) {
                                                Text("Описание: ${item.description}")
                                            }

                                            if (item.mechanicComment.isNotBlank()) {
                                                Text(
                                                    "Комментарий механика: ${item.mechanicComment}"
                                                )
                                            }

                                            if (item.events.isNotEmpty()) {
                                                HorizontalDivider()

                                                Text(
                                                    "История изменений",
                                                    style = MaterialTheme.typography.titleSmall
                                                )

                                                item.events.forEach { event ->
                                                    Text(
                                                        "${historyStatusTitle(event.status)} — ${
                                                            formatHistoryDate(event.changedAt)
                                                        }"
                                                    )

                                                    if (event.comment.isNotBlank()) {
                                                        Text("Комментарий: ${event.comment}")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        historyVehicle = null
                    }
                ) {
                    Text("Закрыть")
                }
            }
        )
    }
}

private fun formatHistoryDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Не указана"

    return SimpleDateFormat(
        "dd.MM.yyyy HH:mm",
        Locale.getDefault()
    ).format(Date(timestamp))
}

private fun historyStatusTitle(status: String): String {
    return when (status) {
        "NEW" -> "Новая"
        "ACCEPTED" -> "Принята в работу"
        "PARTS_ORDERED" -> "Заказаны запчасти"
        "READY_FOR_REPAIR" -> "Готова к ремонту"
        "IN_REPAIR" -> "В ремонте"
        "COMPLETED" -> "Завершена"
        "REJECTED" -> "Отклонена"
        else -> status
    }
}

@Composable
private fun VehicleDialog(
    vehicle: Vehicle?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int?, VehicleStatus) -> Unit
) {
    var plate by remember(vehicle) {
        mutableStateOf(vehicle?.plateNumber ?: "")
    }

    var model by remember(vehicle) {
        mutableStateOf(vehicle?.model ?: "ГАЗель Бизнес")
    }

    var vin by remember(vehicle) {
        mutableStateOf(vehicle?.vin ?: "")
    }

    var year by remember(vehicle) {
        mutableStateOf(vehicle?.year?.toString() ?: "")
    }

    var status by remember(vehicle) {
        mutableStateOf(vehicle?.status ?: VehicleStatus.WORKING)
    }

    var statusMenuExpanded by remember {
        mutableStateOf(false)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (vehicle == null) {
                    "Новая ГАЗель"
                } else {
                    "Изменить автомобиль"
                }
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it },
                    label = { Text("Госномер") },
                    singleLine = true
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Модель") },
                    singleLine = true
                )

                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it },
                    label = { Text("VIN") },
                    singleLine = true
                )

                OutlinedTextField(
                    value = year,
                    onValueChange = {
                        year = it.filter(Char::isDigit).take(4)
                    },
                    label = { Text("Год выпуска") },
                    singleLine = true
                )

                Text(
                    "Статус автомобиля",
                    style = MaterialTheme.typography.labelLarge
                )

                Box {
                    OutlinedButton(
                        onClick = {
                            statusMenuExpanded = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(status.title)
                    }

                    DropdownMenu(
                        expanded = statusMenuExpanded,
                        onDismissRequest = {
                            statusMenuExpanded = false
                        }
                    ) {
                        VehicleStatus.values().forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(option.title)
                                },
                                onClick = {
                                    status = option
                                    statusMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        plate.trim().uppercase(),
                        model.trim(),
                        vin.trim(),
                        year.toIntOrNull(),
                        status
                    )
                },
                enabled = plate.isNotBlank() && model.isNotBlank()
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
