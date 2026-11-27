package ru.osnova.academy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import ru.osnova.academy.notify.NotificationSync
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChecklistRtl
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.theme.Brand

/** title — заголовок экрана, label — короткая подпись на нижней панели. */
private enum class Tab(val title: String, val icon: ImageVector, val label: String = title) {
    Applications("Главная", Icons.Filled.Home),
    Today("Сегодня", Icons.Filled.Today),
    Schedule("Расписание", Icons.Filled.CalendarMonth),
    Attendance("Посещаемость", Icons.Filled.ChecklistRtl, "Отметки"),
    Children("Дети", Icons.Filled.Face),
    Groups("Группы", Icons.Filled.Groups),
    Payments("Оплата", Icons.Filled.Payments),
    Profile("Профиль", Icons.Filled.Person),
}

/** Открыть посещаемость конкретной группы за конкретную дату (из расписания). */
data class AttendanceTarget(val groupId: String, val date: String)

@Composable
fun MainScreen(vm: AppViewModel, user: User) {
    val tabs = when (user.role) {
        // У администратора пять рабочих вкладок, профиль открывается значком в шапке.
        Roles.ADMIN -> listOf(Tab.Applications, Tab.Schedule, Tab.Groups, Tab.Attendance, Tab.Payments)
        Roles.TRAINER -> listOf(Tab.Today, Tab.Schedule, Tab.Attendance, Tab.Profile)
        else -> listOf(Tab.Schedule, Tab.Children, Tab.Profile)
    }
    var current by rememberSaveable(user.id) { mutableStateOf(tabs.first()) }
    var attendanceTarget by remember { mutableStateOf<AttendanceTarget?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // Android 13+: разрешение на уведомления спрашиваем один раз после входа.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(user.id) {
        if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    // Пока приложение на экране — проверяем новые уведомления каждые 30 секунд.
    // В свёрнутом виде цикл останавливается (бережём батарею), дальше работает WorkManager.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(user.id) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { NotificationSync.sync(context, vm.api, user.id) }
                runCatching { ru.osnova.academy.notify.Reminders.check(context, vm.api, user) }
                runCatching { ru.osnova.academy.data.PendingAttendance.flush(context, vm.api) }
                delay(30_000)
            }
        }
    }

    if (showProfile) {
        BackHandler { showProfile = false }
        ScreenScaffold(title = "Профиль", onBack = { showProfile = false }) { padding -> ProfileScreen(vm, user, padding) }
        return
    }
    if (showNotifications) {
        BackHandler { showNotifications = false }
        NotificationsScreen(vm, onBack = { showNotifications = false })
        return
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        ScreenScaffold(
            title = current.title,
            snackbar = snackbar,
            actions = {
                IconButton(onClick = { showNotifications = true }) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Уведомления")
                }
                if (Tab.Profile !in tabs) {
                    IconButton(onClick = { showProfile = true }) {
                        Icon(Icons.Filled.Person, contentDescription = "Профиль")
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Brand.Ink) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == current,
                            onClick = { current = tab },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = Brand.Red,
                                unselectedIconColor = Color.White.copy(alpha = 0.6f),
                                unselectedTextColor = Color.White.copy(alpha = 0.6f),
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            when (current) {
                Tab.Applications -> ApplicationsScreen(vm, user, padding, openTab = { name -> tabs.find { it.name == name }?.let { current = it } })
                Tab.Schedule -> ScheduleScreen(vm, user, padding, onMarkAttendance = {
                    attendanceTarget = it
                    current = Tab.Attendance
                })
                Tab.Attendance -> AttendanceScreen(vm, user, padding, attendanceTarget)
                Tab.Children -> ChildrenScreen(vm, padding)
                Tab.Today -> TodayScreen(vm, user, padding, onMarkAttendance = {
                    attendanceTarget = it
                    current = Tab.Attendance
                })
                Tab.Groups -> GroupsScreen(vm, user, padding)
                Tab.Payments -> PaymentsScreen(vm, padding)
                Tab.Profile -> ProfileScreen(vm, user, padding)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title.uppercase(), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Brand.Ink,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        content = content,
    )
}
