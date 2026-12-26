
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
import ru.gazelleservice.model.VehicleStatus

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
            Text(
                error,
                color = MaterialTheme.colorScheme.error
            )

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

                            OutlinedButton(onClick = {
                                editingVehicle = vehicle
                                showDialog = true
                            }) {
                                Text("Изменить")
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
                        loadVehicles()
                    } catch (e: Exception) {
                        error = e.message
                            ?: "Не удалось сохранить автомобиль"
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
