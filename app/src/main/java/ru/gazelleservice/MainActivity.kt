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
import ru.gazelleservice.model.FaultCategory
import ru.gazelleservice.model.RepairStatus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GazelleServiceApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GazelleServiceApp() {
    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF173B57))) {
        var selected by remember { mutableStateOf("Главная") }
        var showNewRequest by remember { mutableStateOf(false) }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Column { Text("GAZELLE SERVICE", fontWeight = FontWeight.Bold); Text("Обслуживание автопарка", style = MaterialTheme.typography.labelSmall) } },
                    actions = { IconButton(onClick = {}) { Icon(Icons.Default.Notifications, "Уведомления") } }
                )
            },
            bottomBar = {
                NavigationBar {
                    listOf("Главная" to Icons.Default.Dashboard, "Заявки" to Icons.Default.Build, "Автомобили" to Icons.Default.LocalShipping, "Профиль" to Icons.Default.Person).forEach { (label, icon) ->
                        NavigationBarItem(selected == label, onClick = { selected = label }, icon = { Icon(icon, null) }, label = { Text(label) })
                    }
                }
            },
            floatingActionButton = {
                if (selected == "Заявки") FloatingActionButton(onClick = { showNewRequest = true }) { Icon(Icons.Default.Add, "Создать заявку") }
            }
        ) { padding ->
            when (selected) {
                "Главная" -> HomeScreen(Modifier.padding(padding))
                "Заявки" -> RequestsScreen(Modifier.padding(padding), onCreate = { showNewRequest = true })
                "Автомобили" -> PlaceholderScreen("Автомобили", "Здесь руководитель будет добавлять ГАЗель Бизнес и назначать водителей.", Modifier.padding(padding))
                else -> PlaceholderScreen("Профиль", "Вход и управление учётной записью подключим на следующем этапе.", Modifier.padding(padding))
            }
        }
        if (showNewRequest) NewRequestDialog(onDismiss = { showNewRequest = false })
    }
}

@Composable
private fun HomeScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Рабочая панель", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Состояние автопарка", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Новые", "0", Modifier.weight(1f))
            MetricCard("В работе", "0", Modifier.weight(1f))
            MetricCard("Готовы", "0", Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                Text("Добро пожаловать в Gazelle Service", fontWeight = FontWeight.SemiBold)
                Text("Здесь будут отображаться заявки на ремонт автомобилей ГАЗель Бизнес и их текущие статусы.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("Быстрые разделы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        QuickRow(Icons.Default.Build, "Заявки на ремонт", "Создание и контроль неисправностей")
        QuickRow(Icons.Default.DirectionsCar, "Автопарк", "Список автомобилей и водителей")
        QuickRow(Icons.Default.History, "История ремонтов", "Обслуживание каждого автомобиля")
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) { Column(Modifier.padding(12.dp)) { Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(title, style = MaterialTheme.typography.labelMedium) } }
}

@Composable
private fun QuickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Column { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
}

@Composable
private fun RequestsScreen(modifier: Modifier = Modifier, onCreate: () -> Unit) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Заявки на ремонт", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Здесь появятся заявки всего автопарка после подключения Firebase.")
        OutlinedButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Создать заявку") }
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Пока нет заявок", fontWeight = FontWeight.SemiBold); Text("Новые обращения водителей будут отображаться в этом разделе.", style = MaterialTheme.typography.bodySmall) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewRequestDialog(onDismiss: () -> Unit) {
    var plate by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FaultCategory.ENGINE) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая заявка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(plate, { plate = it }, label = { Text("Госномер автомобиля") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(category.title, {}, readOnly = true, label = { Text("Характер неисправности") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor())
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        FaultCategory.entries.forEach { item -> DropdownMenuItem(text = { Text(item.title) }, onClick = { category = item; expanded = false }) }
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Что неисправно?") })
                OutlinedTextField(description, { description = it }, label = { Text("Подробное описание") }, minLines = 3)
                Text("Сохранение заявки подключим после настройки авторизации и Firebase.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = onDismiss, enabled = plate.isNotBlank() && title.isNotBlank()) { Text("Понятно") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun PlaceholderScreen(title: String, description: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text(description) }
}
