
package ru.gazelleservice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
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
import kotlinx.coroutines.tasks.await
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

        val auth = remember {
            FirebaseAuth.getInstance()
        }

        val db = remember {
            FirebaseFirestore.getInstance()
        }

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
                    onLoginSuccess = { loggedInUser: AppUser ->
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
                        Icon(
                            Icons.Default.Notifications,
                            "Уведомления"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                navigationItems.forEach { (label, icon) ->
                    NavigationBarItem(
                        selected = selected == label,
                        onClick = {
                            selected = label
                        },
                        icon = {
                            Icon(icon, null)
                        },
                        label = {
                            Text(label)
                        }
                    )
                }
            }
        },
        floatingActionButton = {
            if (selected == "Заявки") {
                FloatingActionButton(
                    onClick = {
                        showNewRequest = true
                    }
                ) {
                    Icon(
                        Icons.Default.Add,
                        "Создать заявку"
                    )
                }
            }
        }
    ) { padding ->
        when (selected) {
            "Главная" -> HomeScreen(
                Modifier.padding(padding)
            )

            "Заявки" -> RequestsScreen(
                modifier = Modifier.padding(padding),
                onCreate = {
                    showNewRequest = true
                }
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
                    HomeScreen(
                        Modifier.padding(padding)
                    )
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
            onDismiss = {
                showNewRequest = false
            }
        )
    }
}

@Composable
private fun ProfileScreen(
    user: AppUser,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val roleName = when (user.role) {
        UserRole.MANAGER -> "Руководитель"
        UserRole.MECHANIC -> "Механик"
        UserRole.DRIVER -> "Водитель"
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Профиль",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    user.fullName,
                    fontWeight = FontWeight.Bold
                )
                Text("Логин: ${user.username}")
                Text("Роль: $roleName")
                Text("Статус: Активен")
            }
        }

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Logout, null)
            Spacer(Modifier.width(8.dp))
            Text("Выйти из аккаунта")
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Рабочая панель",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text("Состояние автопарка")

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard("Новые", "0", Modifier.weight(1f))
            MetricCard("В работе", "0", Modifier.weight(1f))
            MetricCard("Готовы", "0", Modifier.weight(1f))
        }

        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.DirectionsCar, null)
                Text(
                    "Добро пожаловать в Gazelle Service",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Управление заявками и автопарком ГАЗель Бизнес."
                )
            }
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                title,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun RequestsScreen(
    modifier: Modifier = Modifier,
    onCreate: () -> Unit
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Заявки на ремонт",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text("Здесь будут отображаться заявки автопарка.")

        OutlinedButton(
            onClick = onCreate,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Создать заявку")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewRequestDialog(
    onDismiss: () -> Unit
) {
    var plate by remember { mutableStateOf("") }
    var category by remember {
        mutableStateOf(FaultCategory.ENGINE)
    }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Новая заявка")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it },
                    label = {
                        Text("Госномер автомобиля")
                    },
                    singleLine = true
                )

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = {
                        expanded = it
                    }
                ) {
                    OutlinedTextField(
                        value = category.title,
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text("Характер неисправности")
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(
                                expanded
                            )
                        },
                        modifier = Modifier.menuAnchor()
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = {
                            expanded = false
                        }
                    ) {
                        FaultCategory.entries.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text(item.title)
                                },
                                onClick = {
                                    category = item
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text("Что неисправно?")
                    }
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = {
                        Text("Подробное описание")
                    },
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                enabled = plate.isNotBlank() && title.isNotBlank()
            ) {
                Text("Понятно")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun PlaceholderScreen(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(description)
    }
}
