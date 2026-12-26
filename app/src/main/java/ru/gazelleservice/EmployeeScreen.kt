
package ru.gazelleservice

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val EMPLOYEE_API_URL =
    "https://gazelle-service-api.sashakravchenko709.workers.dev/create-user"

private data class EmployeeItem(
    val id: String,
    val fullName: String,
    val username: String,
    val role: String,
    val active: Boolean
)

@Composable
fun EmployeeScreen(
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val db = remember { FirebaseFirestore.getInstance() }

    var employees by remember {
        mutableStateOf<List<EmployeeItem>>(emptyList())
    }

    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("driver") }

    var expanded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loadingEmployees by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    var listError by remember { mutableStateOf("") }

    fun loadEmployees() {
        scope.launch {
            loadingEmployees = true
            listError = ""

            try {
                val snapshot = db.collection("users")
                    .whereIn("role", listOf("driver", "mechanic"))
                    .get()
                    .await()

                employees = snapshot.documents.map { doc ->
                    EmployeeItem(
                        id = doc.id,
                        fullName = doc.getString("fullName") ?: "",
                        username = doc.getString("username") ?: "",
                        role = doc.getString("role") ?: "",
                        active = doc.getBoolean("active") ?: false
                    )
                }.sortedBy { it.fullName.lowercase() }

            } catch (e: Exception) {
                listError = e.message
                    ?: "Не удалось загрузить сотрудников"
            } finally {
                loadingEmployees = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadEmployees()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Text(
                "Сотрудники",
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(Modifier.height(6.dp))

            Text("Создание учётной записи сотрудника")
        }

        item {
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("ФИО сотрудника") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !loading
            )
        }

        item {
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it.lowercase()
                },
                label = { Text("Логин") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !loading
            )
        }

        item {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !loading
            )
        }

        item {
            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                ) {
                    Text(
                        if (role == "driver") {
                            "Должность: Водитель"
                        } else {
                            "Должность: Механик"
                        }
                    )
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = {
                        expanded = false
                    }
                ) {
                    DropdownMenuItem(
                        text = { Text("Водитель") },
                        onClick = {
                            role = "driver"
                            expanded = false
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Механик") },
                        onClick = {
                            role = "mechanic"
                            expanded = false
                        }
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        message = ""

                        try {
                            val token = FirebaseAuth.getInstance()
                                .currentUser
                                ?.getIdToken(false)
                                ?.await()
                                ?.token
                                ?: throw Exception(
                                    "Не удалось получить токен руководителя"
                                )

                            val requestData = JSONObject().apply {
                                put("fullName", fullName.trim())
                                put("username", username.trim())
                                put("password", password)
                                put("role", role)
                                put("vehicleIds", org.json.JSONArray())
                            }

                            val result = withContext(Dispatchers.IO) {
                                val connection =
                                    URL(EMPLOYEE_API_URL).openConnection()
                                        as HttpURLConnection

                                try {
                                    connection.requestMethod = "POST"
                                    connection.connectTimeout = 15000
                                    connection.readTimeout = 20000
                                    connection.doOutput = true

                                    connection.setRequestProperty(
                                        "Content-Type",
                                        "application/json"
                                    )

                                    connection.setRequestProperty(
                                        "Authorization",
                                        "Bearer $token"
                                    )

                                    connection.outputStream.use {
                                        it.write(
                                            requestData.toString().toByteArray(
                                                Charsets.UTF_8
                                            )
                                        )
                                    }

                                    val responseCode = connection.responseCode

                                    val responseText = (
                                        if (responseCode in 200..299) {
                                            connection.inputStream
                                        } else {
                                            connection.errorStream
                                        }
                                    )?.bufferedReader()?.use {
                                        it.readText()
                                    } ?: ""

                                    responseCode to responseText
                                } finally {
                                    connection.disconnect()
                                }
                            }

                            val responseJson = JSONObject(result.second)

                            if (
                                result.first in 200..299 &&
                                responseJson.optBoolean("success")
                            ) {
                                success = true
                                message = "Сотрудник успешно создан!"

                                fullName = ""
                                username = ""
                                password = ""
                                role = "driver"

                                loadEmployees()
                            } else {
                                val error = responseJson.optString(
                                    "error",
                                    "Неизвестная ошибка"
                                )

                                message = when (error) {
                                    "USERNAME_EXISTS" ->
                                        "Такой логин уже занят"

                                    "Unauthorized",
                                    "Invalid session" ->
                                        "Войдите в аккаунт руководителя заново"

                                    "Manager access required" ->
                                        "Доступ разрешён только руководителю"

                                    "Invalid username" ->
                                        "Проверьте логин: 3–30 символов"

                                    "Invalid password" ->
                                        "Пароль должен содержать от 6 до 128 символов"

                                    "Invalid name" ->
                                        "Проверьте ФИО сотрудника"

                                    "PROFILE_CREATION_FAILED" ->
                                        "Не удалось сохранить профиль сотрудника"

                                    else ->
                                        "Ошибка создания: $error"
                                }

                                success = false
                            }

                        } catch (e: Exception) {
                            message = e.message
                                ?: "Не удалось связаться с сервером"
                            success = false
                        } finally {
                            loading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading &&
                    fullName.isNotBlank() &&
                    username.isNotBlank() &&
                    password.length >= 6
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Создать сотрудника")
                }
            }
        }

        if (message.isNotBlank()) {
            item {
                Text(
                    text = message,
                    color = if (success) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }

        item {
            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Список сотрудников",
                    style = MaterialTheme.typography.titleLarge
                )

                TextButton(
                    onClick = { loadEmployees() },
                    enabled = !loadingEmployees
                ) {
                    Text("Обновить")
                }
            }
        }

        if (loadingEmployees) {
            item {
                CircularProgressIndicator()
            }
        }

        if (listError.isNotBlank()) {
            item {
                Text(
                    listError,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (!loadingEmployees && listError.isBlank() && employees.isEmpty()) {
            item {
                Text("Сотрудников пока нет")
            }
        }

        items(employees, key = { it.id }) { employee ->
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        employee.fullName,
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text("Логин: ${employee.username}")

                    Text(
                        "Должность: ${
                            if (employee.role == "mechanic") {
                                "Механик"
                            } else {
                                "Водитель"
                            }
                        }"
                    )

                    Text(
                        "Статус: ${
                            if (employee.active) {
                                "Активен"
                            } else {
                                "Заблокирован"
                            }
                        }",
                        color = if (employee.active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }
    }
}
