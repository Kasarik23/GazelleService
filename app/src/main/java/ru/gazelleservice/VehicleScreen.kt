
package ru.gazelleservice

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.gazelleservice.data.VehicleRepository
import ru.gazelleservice.model.Vehicle

@Composable
fun VehicleScreen(
    modifier: Modifier = Modifier
) {
    val repository = remember { VehicleRepository() }
    val scope = rememberCoroutineScope()

    var vehicles by remember { mutableStateOf<List<Vehicle>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var showDialog by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }

    fun loadVehicles() {
        scope.launch {
            loading = true
            error = ""
            try {
                vehicles = repository.getAll()
            } catch (e: Exception) {
                error = e.message ?: "Не удалось загрузить автомобили"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadVehicles()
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

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { loadVehicles() }) {
                Text("Повторить")
            }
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
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                vehicle.plateNumber,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(vehicle.model)
                            Text("VIN: ${vehicle.vin.ifBlank { "Не указан" }}")
                            Text("Год: ${vehicle.year ?: "Не указан"}")
                            Text(
                                if (vehicle.active) "Статус: Работает"
                                else "Статус: Не используется"
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = {
                                    editingVehicle = vehicle
                                    showDialog = true
                                }) {
                                    Text("Изменить")
                                }

                                OutlinedButton(onClick = {
                                    scope.launch {
                                        try {
                                            repository.setActive(
                                                vehicle.id,
                                                !vehicle.active
                                            )
                                            loadVehicles()
                                        } catch (e: Exception) {
                                            error = e.message
                                                ?: "Не удалось изменить статус"
                                        }
                                    }
                                }) {
                                    Text(
                                        if (vehicle.active) "Отключить"
                                        else "Включить"
                                    )
                                }
                            }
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
            onSave = { plate, model, vin, year ->
                scope.launch {
                    try {
                        val old = editingVehicle

                        if (old == null) {
                            repository.add(
                                Vehicle(
                                    plateNumber = plate,
                                    model = model,
                                    vin = vin,
                                    year = year
                                )
                            )
                        } else {
                            repository.update(
                                old.copy(
                                    plateNumber = plate,
                                    model = model,
                                    vin = vin,
                                    year = year
                                )
                            )
                        }

                        showDialog = false
                        loadVehicles()
                    } catch (e: Exception) {
                        error = e.message ?: "Не удалось сохранить автомобиль"
                    }
                }
            }
        )
    }
}

@Composable
private fun VehicleDialog(
    vehicle: Vehicle?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int?) -> Unit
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (vehicle == null) "Новая ГАЗель" else "Изменить автомобиль")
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
                    onValueChange = { year = it.filter(Char::isDigit).take(4) },
                    label = { Text("Год выпуска") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        plate.trim().uppercase(),
                        model.trim(),
                        vin.trim(),
                        year.toIntOrNull()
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
