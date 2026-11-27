package ru.osnova.academy.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.BuildConfig
import ru.osnova.academy.R
import ru.osnova.academy.data.Branch
import ru.osnova.academy.data.Dates
import ru.osnova.academy.ui.components.DateField
import ru.osnova.academy.ui.components.ErrorText
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.PasswordField
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand
import java.time.LocalDate

/** Экраны до входа: вход и запись ребёнка на тренировку (для гостей). */
@Composable
fun AuthFlow(vm: AppViewModel) {
    var applying by rememberSaveable { mutableStateOf(false) }
    if (applying) {
        BackHandler { applying = false }
        ApplyScreen(vm, onBack = { applying = false })
    } else {
        LoginScreen(vm, onApply = { applying = true })
    }
}

@Composable
private fun LoginScreen(vm: AppViewModel, onApply: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var server by rememberSaveable { mutableStateOf(ru.osnova.academy.data.ServerConfig.display()) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (username.isBlank() || password.isEmpty()) {
            error = "Введите логин и пароль"
            return
        }
        if (ru.osnova.academy.data.ServerConfig.configurable) {
            ru.osnova.academy.data.ServerConfig.set(context, server)?.let { error = it; return }
        }
        busy = true
        error = null
        scope.launch {
            try {
                vm.login(username, password)
            } catch (e: Exception) {
                error = e.message
            }
            busy = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brand.Ink)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Image(painterResource(R.drawable.logo), contentDescription = "ОСНОВА", modifier = Modifier.size(110.dp))
        Text("ОСНОВА", style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
        Text("Футбольная академия", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f))

        androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Вход", style = MaterialTheme.typography.titleLarge)
                vm.loginNotice?.let { Text(it, color = Brand.InfoText) }
                if (ru.osnova.academy.data.ServerConfig.configurable) {
                    // Только в демо-сборке: адрес ноутбука с сервером, например 192.168.1.10:3000
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it.take(100) },
                        label = { Text("Адрес сервера") },
                        supportingText = { Text("Демо-версия: IP компьютера с сервером и порт, например 192.168.1.10:3000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(50) },
                    label = { Text("Логин") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                PasswordField(password, { password = it.take(128) }, "Пароль", onDone = ::submit)
                ErrorText(error)
                Button(onClick = ::submit, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "Входим…" else "Войти")
                }
                Text(
                    "Логин и пароль выдаёт администратор академии после зачисления ребёнка.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(onClick = {
            // В демо-сборке форма заявки тоже идёт на введённый адрес сервера.
            val bad = if (ru.osnova.academy.data.ServerConfig.configurable) ru.osnova.academy.data.ServerConfig.set(context, server) else null
            if (bad != null) error = bad else onApply()
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Записать ребёнка на тренировку", color = androidx.compose.ui.graphics.Color.White)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApplyScreen(vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val branches = rememberLoadable { vm.api.branches() }

    var parentFio by rememberSaveable { mutableStateOf("") }
    var childFio by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf("") }
    var dob by remember { mutableStateOf<LocalDate?>(null) }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var branch by remember { mutableStateOf<Branch?>(null) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var doneNum by rememberSaveable { mutableStateOf<Int?>(null) }

    ScreenScaffold(title = "Запись на тренировку", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val num = doneNum
            if (num != null) {
                Text("Заявка №$num отправлена!", style = MaterialTheme.typography.titleLarge)
                Text("Администратор академии свяжется с вами по телефону, чтобы подобрать группу и время пробной тренировки.")
                Button(onClick = onBack) { Text("Готово") }
                return@Column
            }

            OutlinedTextField(parentFio, { parentFio = it.take(120) }, label = { Text("ФИО родителя *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(childFio, { childFio = it.take(120) }, label = { Text("ФИО ребёнка *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Пол ребёнка *")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Мужской", "Женский").forEach {
                    FilterChip(selected = gender == it, onClick = { gender = it }, label = { Text(it) })
                }
            }
            DateField("Дата рождения *", dob, { dob = it }, maxDate = Dates.today(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                phone, { phone = it.take(25) }, label = { Text("Телефон *") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                email, { email = it.take(120) }, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
            )

            LoadableContent(branches) { list ->
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = branch?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Филиал *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        list.forEach { b ->
                            DropdownMenuItem(text = { Text(b.name) }, onClick = { branch = b; expanded = false })
                        }
                    }
                }
                branch?.schedule?.takeIf { it.isNotBlank() }?.let {
                    Text("Расписание филиала:\n$it", style = MaterialTheme.typography.bodySmall)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it })
                Text("Согласен(на) на обработку персональных данных", modifier = Modifier.weight(1f))
            }
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ru.osnova.academy.data.ServerConfig.current + "privacy.html")))
            }) { Text("Политика конфиденциальности") }

            ErrorText(error)
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val d = dob
                    val b = branch
                    error = when {
                        parentFio.isBlank() || childFio.isBlank() || phone.isBlank() -> "Заполните поля со звёздочкой"
                        gender.isEmpty() -> "Укажите пол ребёнка"
                        d == null -> "Укажите дату рождения"
                        b == null -> "Выберите филиал"
                        !consent -> "Нужно согласие на обработку персональных данных"
                        else -> null
                    }
                    if (error != null || d == null || b == null) return@Button
                    busy = true
                    scope.launch {
                        try {
                            doneNum = vm.api.apply(parentFio.trim(), childFio.trim(), gender, d.toString(), phone.trim(), email.trim(), b.id).num
                        } catch (e: Exception) {
                            error = e.message
                        }
                        busy = false
                    }
                },
            ) { Text(if (busy) "Отправляем…" else "Отправить заявку") }
            Text(
                "Поля со звёздочкой обязательны.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
