package com.example.cityfix

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cityfix.data.CityFixDatabase
import com.example.cityfix.data.ReportEntity
import kotlinx.coroutines.launch
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import android.location.Geocoder
import android.location.Location
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import com.example.cityfix.data.AuthManager
import com.example.cityfix.data.UserEntity

private val Blue = Color(0xFF2563EB)
private val Background = Color(0xFFF4F6FA)
private val Dark = Color(0xFF172033)
private val Green = Color(0xFF16A36A)
private val Orange = Color(0xFFEA8B21)
private val Red = Color(0xFFDC5555)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = CityFixDatabase.getDatabase(this)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Blue,
                    background = Background,
                    surface = Color.White
                )
            ) {
                CityFixApp(database)
            }
        }
    }
}

@Composable
fun CityFixApp(database: CityFixDatabase) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val dao = remember { database.reportDao() }
    val userDao = remember { database.userDao() }

    val reports = remember {
        mutableStateListOf<ReportEntity>()
    }

    val scope = rememberCoroutineScope()

    var currentUser by remember {
        mutableStateOf<UserEntity?>(null)
    }

    var authLoading by remember { mutableStateOf(true) }
    var loginLoading by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedReport by remember {
        mutableStateOf<ReportEntity?>(null)
    }
    var editingReport by remember {
        mutableStateOf<ReportEntity?>(null)
    }

    // Создаём тестовые учётные записи и восстанавливаем сессию.
    LaunchedEffect(database) {
        AuthManager.createDefaultUsers(userDao)

        // Демонстрационные обращения добавляем только при пустой базе.
        if (dao.getCount() == 0) {
            dao.insert(
                ReportEntity(
                    title = "Разбитая дорога",
                    category = "Дороги",
                    description = "На проезжей части появилась глубокая яма.",
                    address = "ул. Ленина, 15",
                    status = "В работе"
                )
            )

            dao.insert(
                ReportEntity(
                    title = "Не работает фонарь",
                    category = "Освещение",
                    description = "Уличный фонарь не горит в вечернее время.",
                    address = "ул. Кирова, 8"
                )
            )

            dao.insert(
                ReportEntity(
                    title = "Переполненная мусорка",
                    category = "Мусор",
                    description = "Контейнер переполнен.",
                    address = "ул. Мира, 22",
                    status = "Решено"
                )
            )
        }

        reports.clear()
        reports.addAll(dao.getAll())

        val savedUsername = AuthManager.getSavedUsername(context)

        currentUser = savedUsername?.let {
            userDao.getByUsername(it)
        }

        // Если сохранённая учётная запись больше не существует,
        // очищаем недействительную сессию.
        if (savedUsername != null && currentUser == null) {
            AuthManager.logout(context)
        }

        authLoading = false
    }

    // Пока проверяем сессию — показываем загрузку.
    if (authLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Blue)
        }
        return
    }

    // Если пользователь не авторизован — показываем экран входа.
    if (currentUser == null) {
        LoginScreen(
            isLoading = loginLoading,
            error = loginError,
            onLogin = { username, password ->
                scope.launch {
                    loginLoading = true
                    loginError = null

                    val user = AuthManager.login(
                        userDao,
                        username,
                        password
                    )

                    if (user != null) {
                        AuthManager.saveSession(context, user.username)
                        currentUser = user
                        selectedTab = 0
                    } else {
                        loginError = "Неверный логин или пароль."
                    }

                    loginLoading = false
                }
            }
        )
        return
    }

    val user = currentUser!!
    val isDispatcher = user.role == "DISPATCHER"
    val canCreate = user.role == "USER"

    Scaffold(
        containerColor = Background,

        // Верхняя панель с информацией об аккаунте.
        topBar = {
            Surface(
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            user.username,
                            fontWeight = FontWeight.Bold,
                            color = Dark
                        )

                        Text(
                            if (isDispatcher) "Диспетчер" else "Пользователь",
                            color = if (isDispatcher) Orange else Blue,
                            fontSize = 12.sp
                        )
                    }

                    TextButton(
                        onClick = {
                            AuthManager.logout(context)
                            currentUser = null
                            selectedReport = null
                            selectedTab = 0
                            loginError = null
                        }
                    ) {
                        Text("Выйти", color = Red)
                    }
                }
            }
        },

        bottomBar = {
            NavigationBar(containerColor = Color.White) {

                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("⌂", fontSize = 23.sp) },
                    label = { Text("Главная") }
                )

                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("⌖", fontSize = 23.sp) },
                    label = { Text("Карта") }
                )

                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Text("▤", fontSize = 23.sp) },
                    label = { Text("Обращения") }
                )

                // Вкладка создания доступна только обычному пользователю.
                if (canCreate) {
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Text("＋", fontSize = 23.sp) },
                        label = { Text("Создать") }
                    )
                }
            }
        }
    ) { padding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {


            if (editingReport != null) {

                CreateReportScreen(
                    initialReport = editingReport,
                    onCancel = {
                        editingReport = null
                    },
                    onCreate = {
                            title, category, description, address,
                            photoPath, latitude, longitude ->

                        scope.launch {
                            val target = editingReport

                            if (target != null) {
                                // Повторная проверка прав перед сохранением.
                                val canEdit =
                                    user.role == "USER" &&
                                            target.authorUsername == user.username &&
                                            target.status == "Новое"

                                if (canEdit) {
                                    val updatedReport = target.copy(
                                        title = title,
                                        category = category,
                                        description = description,
                                        address = address,
                                        photoPath = photoPath,
                                        latitude = latitude,
                                        longitude = longitude
                                    )

                                    dao.update(updatedReport)

                                    // Удаляем старую фотографию,
                                    // если пользователь заменил или убрал её.
                                    if (target.photoPath != photoPath) {
                                        target.photoPath?.let {
                                            File(it).delete()
                                        }
                                    }
                                }

                                editingReport = null

                            } else {
                                // Обычное создание нового обращения.
                                if (user.role == "USER") {
                                    dao.insert(
                                        ReportEntity(
                                            title = title,
                                            category = category,
                                            description = description,
                                            address = address,
                                            photoPath = photoPath,
                                            latitude = latitude,
                                            longitude = longitude,
                                            authorUsername = user.username
                                        )
                                    )
                                }
                            }

                            reports.clear()
                            reports.addAll(dao.getAll())

                            selectedTab = 2
                        }
                    }
                )

            } else {

                when (selectedTab) {

                    0 -> HomeScreen(
                        reports = reports,
                        canCreate = canCreate,
                        onCreate = { selectedTab = 3 },
                        onReportClick = { selectedReport = it }
                    )

                    1 -> MapScreen(
                        reports = reports,
                        onReportClick = { report ->
                            selectedReport = report
                        }
                    )

                    2 -> ReportsScreen(
                        reports = reports,
                        currentUsername = user.username,
                        onReportClick = { selectedReport = it }
                    )

                    3 -> {
                        if (canCreate) {
                            CreateReportScreen(
                                onCreate = {
                                        title, category, description, address,
                                        photoPath, latitude, longitude ->

                                    scope.launch {
                                        dao.insert(
                                            ReportEntity(
                                                title = title,
                                                category = category,
                                                description = description,
                                                address = address,
                                                photoPath = photoPath,
                                                latitude = latitude,
                                                longitude = longitude,
                                                authorUsername = user.username
                                            )
                                        )

                                        reports.clear()
                                        reports.addAll(dao.getAll())

                                        selectedTab = 2
                                    }
                                }
                            )
                        } else {
                            selectedTab = 0
                        }
                    }
                }
            }
        }
    }

    // Окно подробностей обращения.

    selectedReport?.let { report ->

        val canEdit =
            user.role == "USER" &&
                    report.authorUsername == user.username &&
                    report.status == "Новое"

        val canDelete = isDispatcher || canEdit

        ReportDetailsDialog(
            report = report,
            canManage = isDispatcher,
            canEdit = canEdit,
            canDelete = canDelete,

            onDismiss = {
                selectedReport = null
            },

            onEdit = {
                if (canEdit) {
                    editingReport = report
                    selectedReport = null
                }
            },

            onStatusChange = { newStatus ->
                scope.launch {
                    if (isDispatcher) {
                        dao.updateStatus(report.id, newStatus)

                        reports.clear()
                        reports.addAll(dao.getAll())
                    }

                    selectedReport = null
                }
            },

            onDelete = {
                scope.launch {
                    if (canDelete) {
                        dao.delete(report.id)

                        report.photoPath?.let {
                            File(it).delete()
                        }

                        reports.clear()
                        reports.addAll(dao.getAll())
                    }

                    selectedReport = null
                }
            }
        )
    }
}

@Composable
fun LoginScreen(
    isLoading: Boolean,
    error: String?,
    onLogin: (String, String) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            "🏙️",
            fontSize = 60.sp
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "CITYFIX",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Blue,
            letterSpacing = 3.sp
        )

        Text(
            "Город начинается с тебя",
            color = Color.Gray,
            fontSize = 14.sp
        )

        Spacer(Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            )
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                Text(
                    "Вход в систему",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Dark
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Логин") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (error != null) {
                    Text(
                        error,
                        color = Red,
                        fontSize = 13.sp
                    )
                }

                Button(
                    onClick = {
                        onLogin(username.trim(), password)
                    },
                    enabled = !isLoading &&
                            username.isNotBlank() &&
                            password.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            "Войти",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "Демонстрационные учётные записи",
            color = Color.Gray,
            fontSize = 12.sp
        )

        Text(
            "user1 / user123",
            color = Dark,
            fontSize = 13.sp
        )

        Text(
            "user2 / user123",
            color = Dark,
            fontSize = 13.sp
        )

        Text(
            "dispatcher / admin123",
            color = Dark,
            fontSize = 13.sp
        )
    }
}

@Composable
fun HomeScreen(
    reports: List<ReportEntity>,
    canCreate: Boolean,
    onCreate: () -> Unit,
    onReportClick: (ReportEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Background),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "CITYFIX",
                        color = Blue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        "Город начинается с тебя",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = Dark
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFFE2EAFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🏙️", fontSize = 25.sp)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Blue),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Увидел проблему?",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Сообщи о ней, чтобы сделать город лучше.",
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    if (canCreate) {
                        Button(
                            onClick = onCreate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Blue
                            )
                        ) {
                            Text("＋ Создать обращение")
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Статистика",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Dark
            )
        }

        item {
            val active = reports.count {
                it.status != "Решено" && it.status != "Отклонено"
            }
            val resolved = reports.count { it.status == "Решено" }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Всего", reports.size.toString(), Blue, Modifier.weight(1f))
                StatCard("В работе", active.toString(), Orange, Modifier.weight(1f))
                StatCard("Решено", resolved.toString(), Green, Modifier.weight(1f))
            }
        }

        item {
            Text(
                "Последние обращения",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Dark
            )
        }

        if (reports.isEmpty()) {
            item {
                Text("Пока обращений нет. Создай первое!")
            }
        } else {
            items(reports.take(3)) { report ->
                ReportCard(report, onClick = { onReportClick(report) })
            }
        }
    }
}

@Composable
fun StatCard(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(value, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = color)
            Text(title, fontSize = 11.sp, color = Color.Gray)
        }
    }
}


@Composable
fun ReportsScreen(
    reports: List<ReportEntity>,
    currentUsername: String,
    onReportClick: (ReportEntity) -> Unit
) {
    var selectedScope by remember(currentUsername) {
        mutableStateOf("Все")
    }

    var selectedCategory by remember(currentUsername) {
        mutableStateOf("Все категории")
    }

    var selectedSort by remember(currentUsername) {
        mutableStateOf("Сначала новые")
    }

    var categoryExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }

    val categories = listOf(
        "Все категории",
        "Дороги",
        "Освещение",
        "Мусор",
        "Благоустройство",
        "Транспорт",
        "ЖКХ",
        "Другое"
    )

    // Фильтрация и сортировка обращений.
    val filteredReports = reports
        .filter { report ->
            selectedScope == "Все" ||
                    report.authorUsername == currentUsername
        }
        .filter { report ->
            selectedCategory == "Все категории" ||
                    report.category == selectedCategory
        }
        .let { list ->
            if (selectedSort == "Сначала новые") {
                list.sortedByDescending { it.id }
            } else {
                list.sortedBy { it.id }
            }
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {

        Text(
            "Обращения",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Dark
        )

        Text(
            "Просмотр и поиск городских проблем",
            color = Color.Gray,
            modifier = Modifier.padding(top = 5.dp, bottom = 16.dp)
        )

        // Переключение между всеми и собственными обращениями.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedScope == "Все",
                onClick = { selectedScope = "Все" },
                label = { Text("Все обращения") }
            )

            FilterChip(
                selected = selectedScope == "Мои",
                onClick = { selectedScope = "Мои" },
                label = { Text("Только мои") }
            )
        }

        Spacer(Modifier.height(8.dp))

        // Фильтр по категории.
        Text(
            "Категория",
            fontWeight = FontWeight.SemiBold,
            color = Dark,
            fontSize = 14.sp
        )

        Box {
            OutlinedButton(
                onClick = { categoryExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(selectedCategory)
                Spacer(Modifier.weight(1f))
                Text("⌄")
            }

            DropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false }
            ) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category) },
                        onClick = {
                            selectedCategory = category
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Сортировка по времени добавления.
        Text(
            "Порядок добавления",
            fontWeight = FontWeight.SemiBold,
            color = Dark,
            fontSize = 14.sp
        )

        Box {
            OutlinedButton(
                onClick = { sortExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(selectedSort)
                Spacer(Modifier.weight(1f))
                Text("⌄")
            }

            DropdownMenu(
                expanded = sortExpanded,
                onDismissRequest = { sortExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Сначала новые") },
                    onClick = {
                        selectedSort = "Сначала новые"
                        sortExpanded = false
                    }
                )

                DropdownMenuItem(
                    text = { Text("Сначала старые") },
                    onClick = {
                        selectedSort = "Сначала старые"
                        sortExpanded = false
                    }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            "Найдено обращений: ${filteredReports.size}",
            color = Color.Gray,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(8.dp))

        // Результаты фильтрации.
        if (filteredReports.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (selectedScope == "Мои") {
                        "У тебя пока нет обращений с такими параметрами."
                    } else {
                        "Обращений с такими параметрами не найдено."
                    },
                    color = Color.Gray
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = filteredReports,
                    key = { it.id }
                ) { report ->
                    ReportCard(report) {
                        onReportClick(report)
                    }
                }
            }
        }
    }
}


@Composable
fun ReportCard(
    report: ReportEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    report.category,
                    color = Blue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                StatusBadge(report.status)
            }

            Text(
                report.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Dark
            )
            Text(
                report.description,
                color = Color.Gray,
                fontSize = 13.sp
            )
            Text(
                "⌖ ${report.address}",
                color = Color.Gray,
                fontSize = 12.sp
            )
            report.photoPath?.let { path ->
                PhotoPreview(path)
            }

            Text(
                "Нажми, чтобы посмотреть подробнее →",
                color = Blue,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    val color = when (status) {
        "Решено" -> Green
        "В работе" -> Orange
        "Отклонено" -> Red
        else -> Blue
    }

    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(20.dp)
    ) {
        Text(
            status,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}


@Composable
fun CreateReportScreen(
    initialReport: ReportEntity? = null,
    onCancel: () -> Unit = {},
    onCreate: (
        String, String, String, String, String?,
        Double?, Double?
    ) -> Unit
) {

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(initialReport?.id) {
        mutableStateOf(initialReport?.title ?: "")
    }

    var description by remember(initialReport?.id) {
        mutableStateOf(initialReport?.description ?: "")
    }

    var address by remember(initialReport?.id) {
        mutableStateOf(initialReport?.address ?: "")
    }

    var category by remember(initialReport?.id) {
        mutableStateOf(initialReport?.category ?: "Дороги")
    }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    var photoPath by remember(initialReport?.id) {
        mutableStateOf(initialReport?.photoPath)
    }
    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }

    var latitude by remember(initialReport?.id) {
        mutableStateOf(initialReport?.latitude)
    }

    var longitude by remember(initialReport?.id) {
        mutableStateOf(initialReport?.longitude)
    }

    var locationLoading by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var showMapPicker by remember { mutableStateOf(false) }
    var addressSearchLoading by remember { mutableStateOf(false) }

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }
    fun loadCurrentLocation() {
        locationLoading = true
        locationMessage = "Определяем местоположение..."

        try {
            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                com.google.android.gms.tasks.CancellationTokenSource().token
            ).addOnSuccessListener { location ->

                if (location != null) {
                    latitude = location.latitude
                    longitude = location.longitude

                    scope.launch {
                        val detectedAddress = getAddressFromCoordinates(
                            context,
                            location.latitude,
                            location.longitude
                        )

                        if (!detectedAddress.isNullOrBlank()) {
                            address = detectedAddress
                            locationMessage = "Местоположение определено"
                        } else {
                            locationMessage =
                                "Координаты получены, но адрес не найден. Введи его вручную."
                        }

                        locationLoading = false
                    }
                } else {
                    locationLoading = false
                    locationMessage =
                        "Не удалось получить координаты. Проверь геолокацию эмулятора."
                }

            }.addOnFailureListener {
                locationLoading = false
                locationMessage = "Ошибка определения местоположения."
            }

        } catch (e: SecurityException) {
            locationLoading = false
            locationMessage = "Нет разрешения на геолокацию."
        }
    }

    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                loadCurrentLocation()
            } else {
                locationMessage = "Разрешение на геолокацию не предоставлено."
            }
        }

    val categories = listOf(
        "Дороги",
        "Освещение",
        "Мусор",
        "Благоустройство",
        "Транспорт",
        "ЖКХ",
        "Другое"
    )

    // Выбор фотографии из галереи
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = copyPhotoToInternalStorage(context, uri)

                if (savedPath != null) {
                    photoPath = savedPath
                    photoError = null
                } else {
                    photoError = "Не удалось сохранить фотографию."
                }
            }
        }
    }

    // Съёмка фотографии камерой
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->

        val path = pendingCameraPath

        if (success && path != null) {
            photoPath = path
            photoError = null
        } else {
            path?.let { File(it).delete() }
            photoError = "Не удалось сделать фотографию."
        }

        pendingCameraPath = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Background),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {

        item {
            Text(
                if (initialReport == null) {
                    "Новое обращение"
                } else {
                    "Редактирование обращения"
                },
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Dark
            )

            Text(
                if (initialReport == null) {
                    "Опиши проблему, и мы добавим её в список."
                } else {
                    "Измени необходимые данные обращения."
                },
                color = Color.Gray,
                modifier = Modifier.padding(top = 5.dp)
            )
        }

        item {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    error = false
                },
                label = { Text("Название проблемы") },
                placeholder = { Text("Например, яма на дороге") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true
            )
        }

        item {
            Text(
                "Категория",
                fontWeight = FontWeight.SemiBold,
                color = Dark
            )

            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(category)
                    Spacer(Modifier.weight(1f))
                    Text("⌄")
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    categories.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item) },
                            onClick = {
                                category = item
                                expanded = false
                            }
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = description,
                onValueChange = {
                    description = it
                    error = false
                },
                label = { Text("Описание") },
                placeholder = {
                    Text("Подробно опиши, что произошло...")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                shape = RoundedCornerShape(14.dp)
            )
        }

        item {
            OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    error = false
                },
                label = { Text("Адрес") },
                placeholder = { Text("Улица, номер дома") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true
            )
        }

        item {
            OutlinedButton(
                onClick = {
                    if (address.isBlank()) {
                        locationMessage = "Сначала введи адрес."
                    } else {
                        scope.launch {
                            addressSearchLoading = true
                            locationMessage = "Ищем адрес на карте..."

                            val point = getCoordinatesFromAddress(context, address.trim())

                            if (point != null) {
                                latitude = point.first
                                longitude = point.second
                                locationMessage = "Адрес найден, координаты сохранены."
                            } else {
                                locationMessage =
                                    "Адрес не найден. Попробуй указать его точнее или выбери точку на карте."
                            }

                            addressSearchLoading = false
                        }
                    }
                },
                enabled = !addressSearchLoading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (addressSearchLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Ищем адрес...")
                } else {
                    Text("Найти введённый адрес на карте")
                }
            }
        }
        // Способы указать местоположение
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val fineGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED

                        val coarseGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED

                        if (fineGranted || coarseGranted) {
                            loadCurrentLocation()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !locationLoading,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (locationLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("⌖ Моё местоположение")
                    }
                }

                OutlinedButton(
                    onClick = { showMapPicker = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("📍 Указать на карте")
                }
            }

            locationMessage?.let { message ->
                Text(
                    text = message,
                    color = if (latitude != null && longitude != null) Green else Color.Gray,
                    fontSize = 12.sp
                )
            }

            if (latitude != null && longitude != null) {
                Text(
                    text = "Координаты: %.5f, %.5f".format(
                        Locale.US,
                        latitude,
                        longitude
                    ),
                    color = Green,
                    fontSize = 12.sp
                )
            }
        }

        // Фотографии
        item {
            Text(
                "Фотография проблемы",
                fontWeight = FontWeight.SemiBold,
                color = Dark
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Из галереи")
                }

                Button(
                    onClick = {
                        try {
                            val file = createCameraPhotoFile(context)

                            pendingCameraPath = file.absolutePath

                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )

                            cameraLauncher.launch(uri)

                        } catch (e: Exception) {
                            e.printStackTrace()
                            photoError = "Не удалось открыть камеру."
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Сделать фото")
                }
            }

            // Предпросмотр фотографии
            photoPath?.let { path ->
                Spacer(Modifier.height(10.dp))

                PhotoPreview(path)

                TextButton(
                    onClick = {
                        // При редактировании старый файл удалим
                        // только после успешного сохранения изменений.
                        if (initialReport == null) {
                            File(path).delete()
                        }

                        photoPath = null
                    }
                ) {
                    Text(
                        "Удалить фотографию",
                        color = Red
                    )
                }
            }

            photoError?.let {
                Text(
                    it,
                    color = Red,
                    fontSize = 13.sp
                )
            }
        }


        item {
            if (error) {
                Text(
                    "Заполни название, описание и адрес.",
                    color = Red,
                    fontSize = 13.sp
                )
            }

            if (initialReport != null) {
                OutlinedButton(
                    onClick = {
                        // Убираем новую фотографию, если отменили редактирование.
                        if (photoPath != initialReport.photoPath) {
                            photoPath?.let {
                                File(it).delete()
                            }
                        }

                        onCancel()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Text("Отмена")
                }
            }

            Button(
                onClick = {
                    if (
                        title.isNotBlank() &&
                        description.isNotBlank() &&
                        address.isNotBlank()
                    ) {
                        onCreate(
                            title.trim(),
                            category,
                            description.trim(),
                            address.trim(),
                            photoPath,
                            latitude,
                            longitude
                        )
                    } else {
                        error = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(15.dp)
            ) {
                Text(
                    if (initialReport == null) {
                        "Отправить обращение"
                    } else {
                        "Сохранить изменения"
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

    }

    if (showMapPicker) {
        LocationPickerDialog(
            initialLatitude = latitude,
            initialLongitude = longitude,
            onDismiss = { showMapPicker = false },
            onConfirm = { selectedLatitude, selectedLongitude ->
                latitude = selectedLatitude
                longitude = selectedLongitude
                showMapPicker = false

                scope.launch {
                    locationLoading = true
                    val detectedAddress = getAddressFromCoordinates(
                        context,
                        selectedLatitude,
                        selectedLongitude
                    )

                    if (!detectedAddress.isNullOrBlank()) {
                        address = detectedAddress
                        locationMessage = "Точка выбрана, адрес определён."
                    } else {
                        locationMessage =
                            "Координаты выбраны. Адрес не найден — можешь ввести его вручную."
                    }
                    locationLoading = false
                }
            }
        )
    }
}

@Composable
fun PhotoPreview(path: String) {
    val bitmap = remember(path) {
        BitmapFactory.decodeFile(path)?.asImageBitmap()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Фотография городской проблемы",
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
            contentScale = ContentScale.Crop
        )
    }
}


@Composable
fun ReportDetailsDialog(
    report: ReportEntity,
    canManage: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onStatusChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    val statuses = listOf(
        "Новое",
        "На проверке",
        "Передано исполнителю",
        "В работе",
        "Решено",
        "Отклонено"
    )

    var showDeleteConfirmation by remember(report.id) {
        mutableStateOf(false)
    }

    AlertDialog(
        onDismissRequest = onDismiss,

        title = {
            Text(
                report.title,
                fontWeight = FontWeight.Bold
            )
        },

        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusBadge(report.status)

                Text("Категория: ${report.category}")
                Text("Описание: ${report.description}")
                Text("Адрес: ${report.address}")

                Text(
                    "Автор: ${report.authorUsername ?: "Демо-обращение"}",
                    color = Blue,
                    fontWeight = FontWeight.SemiBold
                )

                report.photoPath?.let { path ->
                    PhotoPreview(path)
                }

                if (canEdit) {
                    Divider()

                    Text(
                        "Управление обращением",
                        fontWeight = FontWeight.Bold
                    )

                    Button(
                        onClick = onEdit,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("✎ Редактировать")
                    }
                }

                if (canManage) {
                    Divider()

                    Text(
                        "Управление статусом",
                        fontWeight = FontWeight.Bold
                    )

                    statuses.forEach { status ->
                        TextButton(
                            onClick = {
                                if (report.status != status) {
                                    onStatusChange(status)
                                }
                            }
                        ) {
                            Text(
                                if (report.status == status) {
                                    "✓ $status"
                                } else {
                                    status
                                }
                            )
                        }
                    }
                }
            }
        },

        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        },

        dismissButton = {
            if (canDelete) {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = true
                    }
                ) {
                    Text(
                        "Удалить",
                        color = Red
                    )
                }
            }
        }
    )

    // Дополнительное подтверждение удаления.
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirmation = false
            },

            title = {
                Text("Удалить обращение?")
            },

            text = {
                Text(
                    "Обращение «${report.title}» будет удалено без возможности восстановления."
                )
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        onDelete()
                    }
                ) {
                    Text(
                        "Да, удалить",
                        color = Red
                    )
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                    }
                ) {
                    Text("Отмена")
                }
            }
        )
    }
}

private suspend fun copyPhotoToInternalStorage(
    context: Context,
    uri: Uri
): String? {
    return withContext(Dispatchers.IO) {
        try {
            val directory = File(context.filesDir, "report_photos")
            if (!directory.exists()) {
                directory.mkdirs()
            }

            val file = File(
                directory,
                "photo_${System.currentTimeMillis()}.jpg"
            )

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            file.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

private fun createCameraPhotoFile(context: Context): File {
    val directory = File(context.filesDir, "report_photos")

    if (!directory.exists()) {
        directory.mkdirs()
    }

    return File(
        directory,
        "camera_${System.currentTimeMillis()}.jpg"
    )
}

private suspend fun getCoordinatesFromAddress(
    context: Context,
    address: String
): Pair<Double, Double>? {
    return withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null

        try {
            val encodedAddress = URLEncoder.encode(address, "UTF-8")
            val url = URL(
                "https://nominatim.openstreetmap.org/search" +
                        "?format=jsonv2&limit=1&countrycodes=ru&q=$encodedAddress"
            )

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty(
                    "User-Agent",
                    "CityFix/1.0 (ru.cityfix.mobile)"
                )
                setRequestProperty("Accept-Language", "ru")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }

            val response = connection.inputStream.bufferedReader().use {
                it.readText()
            }
            val results = JSONArray(response)

            if (results.length() == 0) {
                null
            } else {
                val firstResult = results.getJSONObject(0)
                Pair(
                    firstResult.getDouble("lat"),
                    firstResult.getDouble("lon")
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            connection?.disconnect()
        }
    }
}

private suspend fun getAddressFromCoordinates(
    context: Context,
    latitude: Double,
    longitude: Double
): String? {
    return withContext(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(
                context,
                Locale.getDefault()
            )

            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(
                latitude,
                longitude,
                1
            )

            addresses?.firstOrNull()?.getAddressLine(0)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
