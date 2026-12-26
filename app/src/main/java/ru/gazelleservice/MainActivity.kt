
package ru.gazelleservice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import ru.gazelleservice.data.RepairRepository
import ru.gazelleservice.model.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GazelleServiceApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GazelleServiceApp() {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF173B57)
        )
    ) {
        var currentUser by remember {
            mutableStateOf<AppUser?>(null)
        }

        var checkingSession by remember {
            mutableStateOf(true)
        }

        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }

        LaunchedEffect(Unit) {
            val firebaseUser = auth.currentUser

            if (firebaseUser != null) {
                try {
                    val doc = db.collection("users")
                        .document(firebaseUser.uid)
                        .get()
                        .await()

                    val role = when (doc.getString("role")) {
                        "manager" -> UserRole.MANAGER
                        "mechanic" -> UserRole.MECHANIC
                        "driver" -> UserRole.DRIVER
                        else -> null
                    }

                    if (
                        doc.exists() &&
                        doc.getBoolean("active") == true &&
                        role != null
                    ) {
                        currentUser = AppUser(
                            uid = firebaseUser.uid,
                            fullName = doc.getString("fullName") ?: "",
                            username = doc.getString("username") ?: "",
                            role = role,
                            active = true,
                            vehicleIds = doc.get("vehicleIds")
                                as? List<String> ?: emptyList()
                        )
                    } else {
                        auth.signOut()
                    }
                } catch (_: Exception) {
                    auth.signOut()
                }
            }

            checkingSession = false
        }

        when {
            checkingSession -> {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            currentUser == null -> {
                AuthScreen(
                    onLoginSuccess = { loggedInUser ->
                        currentUser = loggedInUser
                    }
                )
            }

            else -> {
                MainContent(
                    user = currentUser!!,
                    onLogout = {
                        auth.signOut()
                        currentUser = null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContent(
    user: AppUser,
    onLogout: () -> Unit
) {
    var selected by remember {
        mutableStateOf("Главная")
    }

    var showNewRequest by remember {
        mutableStateOf(false)
    }

    val navigationItems = listOf(
        "Главная" to Icons.Default.Dashboard,
        "Заявки" to Icons.Default.Build,
        "Автомобили" to Icons.Default.LocalShipping
    ) + if (user.role == UserRole.MANAGER) {
        listOf("Сотрудники" to Icons.Default.Group)
    } else {
        emptyList()
    } + listOf(
        "Профиль" to Icons.Default.Person
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "GAZELLE SERVICE",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Обслуживание автопарка",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {}) {
                        Icon(Icons.Default.Notifications, "Уведомления")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                navigationItems.forEach { (label, icon) ->
                    NavigationBarItem(
                        selected = selected == label,
                        onClick = { selected = label },
                        icon = { Icon(icon, null) },
                        label = { Text(label) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (
                selected == "Заявки" &&
                user.role == UserRole.DRIVER
            ) {
                FloatingActionButton(
                    onClick = { showNewRequest = true }
                ) {
                    Icon(Icons.Default.Add, "Создать заявку")
                }
            }
        }
    ) { padding ->
        when (selected) {
            "Главная" -> HomeScreen(
                Modifier.padding(padding)
            )

            "Заявки" -> RequestsScreen(
                user = user,
                modifier = Modifier.padding(padding)
            )

            "Автомобили" -> VehicleScreen(
                modifier = Modifier.padding(padding)
            )

            "Сотрудники" -> {
                if (user.role == UserRole.MANAGER) {
                    EmployeeScreen(
                        modifier = Modifier.padding(padding)
                    )
                } else {
                    HomeScreen(Modifier.padding(padding))
                }
            }

            "Профиль" -> ProfileScreen(
                user = user,
                onLogout = onLogout,
                modifier = Modifier.padding(padding)
            )
        }
    }

    if (showNewRequest) {
        NewRequestDialog(
            user = user,
            onDismiss = { showNewRequest = false }
        )
    }
}

@Composable
private fun RequestsScreen(
    user: AppUser,
    modifier: Modifier = Modifier
) {
    val repository = remember { RepairRepository() }
    val db = remember { FirebaseFirestore.getInstance() }

    var requests by remember {
        mutableStateOf<List<RepairRequest>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedRequest by remember {
        mutableStateOf<RepairRequest?>(null)
    }

    val query = remember(
        user.uid,
        user.role,
        user.vehicleIds
    ) {
        repository.observeForUser(user)
    }

    DisposableEffect(query) {
        if (query == null) {
            requests = emptyList()
            loading = false
        } else {
            loading = true

            val registration = query.addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.message
                        ?: "Не удалось загрузить заявки"
                    loading = false
                } else if (snapshot != null) {
                    requests = snapshot.documents.mapNotNull { document ->
                        document.toObject(RepairRequest::class.java)
                            ?.copy(id = document.id)
                    }
                    error = ""
                    loading = false
                }
            }

            onDispose {
                registration.remove()
            }
        }

        onDispose { }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Заявки на ремонт",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (user.role == UserRole.DRIVER) {
            Text("Заявки закреплённых за вами автомобилей")
        } else {
            Text("Заявки автопарка")
        }

        if (error.isNotBlank()) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (loading) {
            CircularProgressIndicator()
        } else if (requests.isEmpty()) {
            Text(
                if (
                    user.role == UserRole.DRIVER &&
                    user.vehicleIds.isEmpty()
                ) {
                    "За вами пока не закреплён автомобиль."
                } else {
                    "Заявок пока нет."
                }
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(requests, key = { it.id }) { request ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selectedRequest = request
                        }
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                request.vehiclePlate,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            Text(request.category.title)

                            Text(
                                request.faultTitle,
                                fontWeight = FontWeight.SemiBold
                            )

                            Text(
                                "Статус: ${statusTitle(request.status)}"
                            )

                            Text(
                                "Создал: ${request.driverName}"
                            )

                            if (request.mechanicComment.isNotBlank()) {
                                Text(
                                    "Комментарий: ${request.mechanicComment}"
                                )
                            }

                            Text(
                                "Нажмите, чтобы открыть заявку",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }

    selectedRequest?.let { request ->
        RequestDetailsDialog(
            request = request,
            canEdit = user.role == UserRole.MANAGER ||
                user.role == UserRole.MECHANIC,
            onDismiss = {
                selectedRequest = null
            },
            onSave = { newStatus, comment ->
                val uid = FirebaseAuth.getInstance()
                    .currentUser?.uid
                    ?: throw Exception("Необходимо войти в приложение")

                val ref = db.collection("repairRequests")
                    .document(request.id)

                val historyRef = ref.collection("history").document()
                val now = System.currentTimeMillis()

                val batch = db.batch()

                batch.update(
                    ref,
                    mapOf(
                        "status" to newStatus.name,
                        "mechanicComment" to comment,
                        "updatedAt" to now
                    )
                )

                batch.set(
                    historyRef,
                    mapOf(
                        "status" to newStatus.name,
                        "comment" to comment,
                        "changedBy" to uid,
                        "changedAt" to now
                    )
                )

                batch.commit().await()
            }
        )
    }
}

@Composable
private fun RequestDetailsDialog(
    request: RepairRequest,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: suspend (RepairStatus, String) -> Unit
) {
    var status by remember(request.id) {
        mutableStateOf(request.status)
    }

    var comment by remember(request.id) {
        mutableStateOf(request.mechanicComment)
    }

    var expanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = {
            if (!saving) onDismiss()
        },
        title = {
            Text("Заявка ${request.vehiclePlate}")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("Категория: ${request.category.title}")
                Text("Неисправность: ${request.faultTitle}")
                Text("Описание: ${request.description}")
                Text("Создал: ${request.driverName}")

                Text(
                    "Текущий статус: ${statusTitle(status)}",
                    fontWeight = FontWeight.Bold
                )

                if (canEdit) {
                    Text("Изменить статус")

                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(statusTitle(status))
                        }

                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            RepairStatus.values().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(statusTitle(option)) },
                                    onClick = {
                                        status = option
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Комментарий механика") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                } else if (comment.isNotBlank()) {
                    Text("Комментарий механика: $comment")
                }

                if (error.isNotBlank()) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (saving) {
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            if (canEdit) {
                Button(
                    onClick = {
                        scope.launch {
                            saving = true
                            error = ""

                            try {
                                onSave(status, comment.trim())
                                onDismiss()
                            } catch (e: Exception) {
                                error = e.message
                                    ?: "Не удалось сохранить изменения"
                            } finally {
                                saving = false
                            }
                        }
                    },
                    enabled = !saving
                ) {
                    Text("Сохранить")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Закрыть")
                }
            }
        },
        dismissButton = {
            if (canEdit) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !saving
                ) {
                    Text("Отмена")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewRequestDialog(
    user: AppUser,
    onDismiss: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repository = remember { RepairRepository() }
    val scope = rememberCoroutineScope()

    var vehicles by remember {
        mutableStateOf<List<Vehicle>>(emptyList())
    }

    var selectedVehicle by remember {
        mutableStateOf<Vehicle?>(null)
    }

    var loading by remember { mutableStateOf(true) }
    var category by remember {
        mutableStateOf(FaultCategory.ENGINE)
    }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(user.uid, user.vehicleIds) {
        loading = true

        try {
            val loaded = user.vehicleIds.distinct().mapNotNull { id ->
                val document = db.collection("vehicles")
                    .document(id)
                    .get()
                    .await()

                if (!document.exists()) {
                    null
                } else if (
                    document.getString("assignedDriverId") != user.uid
                ) {
                    null
                } else {
                    Vehicle(
                        id = document.id,
                        plateNumber = document.getString("plateNumber") ?: "",
                        model = document.getString("model") ?: "ГАЗель Бизнес",
                        vin = document.getString("vin") ?: "",
                        year = document.getLong("year")?.toInt(),
                        assignedDriverId = document.getString("assignedDriverId"),
                        active = document.getBoolean("active") ?: true,
                        status = runCatching {
                            VehicleStatus.valueOf(
                                document.getString("status") ?: "WORKING"
                            )
                        }.getOrDefault(VehicleStatus.WORKING)
                    )
                }
            }

            vehicles = loaded
            selectedVehicle = loaded.firstOrNull()
        } catch (e: Exception) {
            error = e.message ?: "Не удалось загрузить автомобили"
        } finally {
            loading = false
        }
    }

    AlertDialog(
        
        title = {
            Text("Новая заявка на ремонт")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator()
                    Text("Загрузка автомобилей...")
                } else if (vehicles.isEmpty()) {
                    Text("За вами не закреплён автомобиль.")
                } else {
                    Text("Автомобиль")

                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedVehicle?.plateNumber
                                    ?: "Выберите автомобиль"
                            )
                        }

                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            vehicles.forEach { vehicle ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${vehicle.plateNumber} — ${vehicle.model}")
                                    },
                                    onClick = {
                                        selectedVehicle = vehicle
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }

                    Text("Категория неисправности")

                    Box {
                        OutlinedButton(
                            onClick = { categoryExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(category.title)
                        }

                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = {
                                categoryExpanded = false
                            }
                        ) {
                            FaultCategory.values().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.title) },
                                    onClick = {
                                        category = option
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Что неисправно?") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Описание неисправности") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }

                if (error.isNotBlank()) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (saving) {
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        saving = true
                        error = ""

                        try {
                            val vehicle = selectedVehicle
                                ?: throw Exception("Выберите автомобиль")

                            if (title.isBlank()) {
                                throw Exception("Укажите неисправность")
                            }

                            repository.create(
                                RepairRequest(
                                    vehicleId = vehicle.id,
                                    vehiclePlate = vehicle.plateNumber,
                                    driverName = user.fullName,
                                    category = category,
                                    faultTitle = title.trim(),
                                    description = description.trim()
                                )
                            )

                            onDismiss()
                        } catch (e: Exception) {
                            error = e.message
                                ?: "Не удалось создать заявку"
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving && !loading &&
                    selectedVehicle != null && title.isNotBlank()
            ) {
                Text("Отправить заявку")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !saving
            ) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun ProfileScreen(
    user: AppUser,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Мой профиль",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ФИО: ${user.fullName}")
                Text("Логин: ${user.username}")
                Text(
                    "Роль: " + when (user.role) {
                        UserRole.MANAGER -> "Руководитель"
                        UserRole.MECHANIC -> "Механик"
                        UserRole.DRIVER -> "Водитель"
                    }
                )
            }
        }

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Выйти из аккаунта")
        }
    }
}

private fun statusTitle(status: RepairStatus): String {
    return when (status) {
        RepairStatus.NEW -> "Новая"
        RepairStatus.ACCEPTED -> "Принята в работу"
        RepairStatus.PARTS_ORDERED -> "Заказаны запчасти"
        RepairStatus.READY_FOR_REPAIR -> "Готова к ремонту"
        RepairStatus.IN_REPAIR -> "В ремонте"
        RepairStatus.COMPLETED -> "Завершена"
        RepairStatus.REJECTED -> "Отклонена"
    }
}

        },
        
        title = {
            Text("Новая заявка на ремонт")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator()
                    Text("Загрузка автомобилей...")
                } else if (vehicles.isEmpty()) {
                    Text("За вами не закреплён автомобиль.")
                } else {
                    Text("Автомобиль")

                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedVehicle?.plateNumber
                                    ?: "Выберите автомобиль"
                            )
                        }

                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            vehicles.forEach { vehicle ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${vehicle.plateNumber} — ${vehicle.model}"
                                        )
                                    },
                                    onClick = {
                                        selectedVehicle = vehicle
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }

                    Text("Категория неисправности")

                    Box {
                        OutlinedButton(
                            onClick = { categoryExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(category.title)
                        }

                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = {
                                categoryExpanded = false
                            }
                        ) {
                            FaultCategory.values().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.title) },
                                    onClick = {
                                        category = option
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Что неисправно?") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Описание неисправности") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }

                if (error.isNotBlank()) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (saving) {
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        saving = true
                        error = ""

                        try {
                            val vehicle = selectedVehicle
                                ?: throw Exception("Выберите автомобиль")

                            if (title.isBlank()) {
                                throw Exception("Укажите неисправность")
                            }

                            repository.create(
                                RepairRequest(
                                    vehicleId = vehicle.id,
                                    vehiclePlate = vehicle.plateNumber,
                                    driverName = user.fullName,
                                    category = category,
                                    faultTitle = title.trim(),
                                    description = description.trim()
                                )
                            )

                            onDismiss()
                        } catch (e: Exception) {
                            error = e.message
                                ?: "Не удалось создать заявку"
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving &&
                    !loading &&
                    selectedVehicle != null &&
                    title.isNotBlank()
            ) {
                Text("Отправить заявку")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !saving
            ) {
                Text("Отмена")
            }
        }
    )
}

private fun statusTitle(status: RepairStatus): String {
    return when (status) {
        RepairStatus.NEW -> "Новая"
        RepairStatus.ACCEPTED -> "Принята в работу"
        RepairStatus.PARTS_ORDERED -> "Заказаны запчасти"
        RepairStatus.READY_FOR_REPAIR -> "Готова к ремонту"
        RepairStatus.IN_REPAIR -> "В ремонте"
        RepairStatus.COMPLETED -> "Завершена"
        RepairStatus.REJECTED -> "Отклонена"
    }
}

@Composable
private fun ProfileScreen(
    user: AppUser,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Мой профиль",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ФИО: ${user.fullName}")
                Text("Логин: ${user.username}")

                Text(
                    "Роль: ${
                        when (user.role) {
                            UserRole.MANAGER -> "Руководитель"
                            UserRole.MECHANIC -> "Механик"
                            UserRole.DRIVER -> "Водитель"
                        }
                    }"
                )
            }
        }

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Выйти из аккаунта")
        }
    }
}
