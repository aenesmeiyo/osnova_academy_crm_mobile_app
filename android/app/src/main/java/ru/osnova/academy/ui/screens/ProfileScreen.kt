package ru.osnova.academy.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import ru.osnova.academy.notify.Reminders
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.BuildConfig
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.ActionDialog
import ru.osnova.academy.ui.components.InfoRow
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.Panel
import ru.osnova.academy.ui.components.PasswordField

@Composable
fun ProfileScreen(vm: AppViewModel, user: User, padding: PaddingValues) {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    var changing by remember { mutableStateOf(false) }
    var confirmEverywhere by remember { mutableStateOf(false) }
    val roleName = when (user.role) {
        Roles.ADMIN -> "Администратор"
        Roles.TRAINER -> "Тренер"
        else -> "Родитель"
    }

    Column(
        Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel {
            Column {
                Text(user.displayName, style = MaterialTheme.typography.titleLarge)
                InfoRow("Роль", roleName)
                InfoRow("Логин", user.username)
            }
        }
        if (user.role == Roles.ADMIN) {
            Text(
                "Группы, состав и регулярное расписание — во вкладке «Группы». Филиалы, сотрудники и цены — в кабинете администратора на сайте.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ru.osnova.academy.data.ServerConfig.current + "admin.html")))
            }, modifier = Modifier.fillMaxWidth()) { Text("Открыть сайт") }
        }
        if (user.role != Roles.ADMIN) {
            var reminders by remember { mutableStateOf(Reminders.isEnabled(context)) }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Напоминать о тренировках")
                        Text(
                            "Вечером накануне и за пару часов до начала",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = reminders, onCheckedChange = { reminders = it; Reminders.setEnabled(context, it) })
                }
            }
        }
        OutlinedButton(onClick = { changing = true }, modifier = Modifier.fillMaxWidth()) { Text("Сменить пароль") }
        Button(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Выйти") }
        TextButton(onClick = { confirmEverywhere = true }, modifier = Modifier.fillMaxWidth()) { Text("Выйти на всех устройствах") }
        Text("Версия ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (changing) {
        var current by remember { mutableStateOf("") }
        var new by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        ActionDialog("Смена пароля", "Сохранить", { changing = false }, {
            if (new != repeat) error("Новые пароли не совпадают")
            if (new.length < 8) error("Новый пароль — минимум 8 символов")
            vm.api.changePassword(current, new)
            changing = false
            snackbar.showSnackbar("Пароль изменён. На других устройствах нужно войти заново.")
        }) {
            PasswordField(current, { current = it }, "Текущий пароль")
            PasswordField(new, { new = it }, "Новый пароль")
            PasswordField(repeat, { repeat = it }, "Повторите новый пароль")
        }
    }
    if (confirmEverywhere) {
        ActionDialog("Выйти на всех устройствах?", "Выйти везде", { confirmEverywhere = false }, {
            vm.logout(everywhere = true)
        }) {
            Text("Сессии на всех телефонах и компьютерах будут закрыты. Пригодится, если телефон потерян.")
        }
    }
}
