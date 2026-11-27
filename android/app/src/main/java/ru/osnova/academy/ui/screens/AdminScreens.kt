package ru.osnova.academy.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.AcceptResult
import ru.osnova.academy.data.Application
import ru.osnova.academy.data.ApplicationStatus
import ru.osnova.academy.data.Branch
import ru.osnova.academy.data.Child
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.Payment
import ru.osnova.academy.data.PaymentStatus
import ru.osnova.academy.ui.components.ActionDialog
import ru.osnova.academy.ui.components.Badge
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.InfoRow
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.dialPhone
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand
import java.security.SecureRandom

@Composable
private fun ApplicationBadge(status: String) {
    when (status) {
        "Новый" -> Badge(status, Brand.InfoBg, Brand.InfoText)
        "В работе" -> Badge(status, Brand.WarnBg, Brand.WarnText)
        "Принят" -> Badge(status, Brand.OkBg, Brand.OkText)
        else -> Badge(status, Brand.BadBg, Brand.BadText)
    }
}

// ======================================================== Заявки

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplicationsScreen(vm: AppViewModel, user: ru.osnova.academy.data.User, padding: PaddingValues, openTab: (String) -> Unit) {
    data class Data(val apps: List<Application>, val branches: List<Branch>, val groups: List<Group>)
    val data = rememberLoadable { Data(vm.api.applications(), vm.api.branches(), vm.api.groups()) }
    var filter by rememberSaveable { mutableStateOf("Новый") }
    var opened by remember { mutableStateOf<Application?>(null) }

    PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload, modifier = Modifier.padding(padding)) {
        LoadableContent(data) { d ->
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { AdminHomeHeader(vm, user, openTab) }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf("Все") + ApplicationStatus.all).forEach { s ->
                            val count = if (s == "Все") d.apps.size else d.apps.count { it.status == s }
                            FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text("$s ($count)") })
                        }
                    }
                }
                val shown = d.apps.filter { filter == "Все" || it.status == filter }
                if (shown.isEmpty()) item { EmptyBox("Заявок нет.") }
                items(shown, key = { it.id }) { app ->
                    ru.osnova.academy.ui.components.Panel(Modifier.clickable { opened = app }) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("№${app.num} · ${app.childFio}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                ApplicationBadge(app.status)
                            }
                            Text("${app.parentFio} · ${app.phone}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                d.branches.find { it.id == app.branchId }?.name ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            opened?.let { app ->
                ApplicationDialog(vm, app, d.branches, d.groups, onClose = { changed ->
                    opened = null
                    if (changed) data.reload()
                })
            }
        }
    }
}

@Composable
private fun ApplicationDialog(vm: AppViewModel, app: Application, branches: List<Branch>, groups: List<Group>, onClose: (changed: Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var status by remember { mutableStateOf(app.status) }
    var comment by remember { mutableStateOf(app.comment) }
    var accepting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    if (accepting) {
        AcceptDialog(vm, app, groups, onDismiss = { accepting = false }, onDone = { onClose(true) })
        return
    }

    AlertDialog(
        onDismissRequest = { onClose(false) },
        title = { Text("Заявка №${app.num}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoRow("Ребёнок", app.childFio)
                InfoRow("Дата рождения", Dates.full(app.dob))
                InfoRow("Пол", app.gender)
                InfoRow("Родитель", app.parentFio)
                InfoRow("Телефон", app.phone)
                InfoRow("Email", app.email)
                InfoRow("Филиал", branches.find { it.id == app.branchId }?.name ?: "—")
                InfoRow("Получена", Dates.dateTime(app.createdAt))
                OutlinedButton(onClick = { dialPhone(context, app.phone) }, modifier = Modifier.fillMaxWidth()) { Text("Позвонить") }
                Text("Статус", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApplicationStatus.all.filter { it != "Принят" || app.status == "Принят" }.forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) })
                    }
                }
                OutlinedTextField(comment, { comment = it.take(2000) }, label = { Text("Комментарий") }, modifier = Modifier.fillMaxWidth())
                if (app.status != "Принят") {
                    OutlinedButton(onClick = { accepting = true }, modifier = Modifier.fillMaxWidth()) { Text("Зачислить в группу…") }
                }
                ru.osnova.academy.ui.components.ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        vm.api.updateApplication(app.id, status.takeIf { it != app.status }, comment.takeIf { it != app.comment })
                        snackbar.showSnackbar("Заявка сохранена")
                        onClose(true)
                    } catch (e: Exception) {
                        error = e.message
                    }
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = { onClose(false) }) { Text("Закрыть") } },
    )
}

internal fun suggestPassword(): String {
    // Без похожих символов (0/O, 1/l/I), гарантированно буквы и цифры.
    val letters = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ"
    val digits = "23456789"
    val all = letters + digits
    val random = SecureRandom()
    val chars = MutableList(12) { all[random.nextInt(all.length)] }
    chars[random.nextInt(6)] = letters[random.nextInt(letters.length)]
    chars[6 + random.nextInt(6)] = digits[random.nextInt(digits.length)]
    return chars.joinToString("")
}

internal fun suggestUsername(fio: String): String {
    val map = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z",
        'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch",
        'ы' to "y", 'э' to "e", 'ю' to "yu", 'я' to "ya",
    )
    val base = fio.trim().split(Regex("\\s+")).firstOrNull().orEmpty().lowercase()
        .map { map[it] ?: it.toString() }.joinToString("").filter { it in 'a'..'z' || it in '0'..'9' }
        .ifEmpty { "parent" }.take(40)
    return base + (100 + SecureRandom().nextInt(900))
}

@Composable
private fun AcceptDialog(vm: AppViewModel, app: Application, groups: List<Group>, onDismiss: () -> Unit, onDone: () -> Unit) {
    var groupId by remember { mutableStateOf<String?>(null) }
    var createAccount by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf(suggestUsername(app.parentFio)) }
    var password by remember { mutableStateOf(suggestPassword()) }
    var result by remember { mutableStateOf<AcceptResult?>(null) }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text("Ребёнок зачислен") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val acc = r.createdAccount
                    when {
                        acc != null -> {
                            Text("Передайте родителю данные для входа в приложение (показываются один раз):")
                            InfoRow("Логин", acc.username)
                            InfoRow("Пароль", acc.password)
                        }
                        r.linkedExistingParent -> Text("Ребёнок привязан к уже существующему аккаунту родителя (совпал телефон).")
                        else -> Text("Аккаунт родителя не создавался.")
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDone) { Text("Готово") } },
        )
        return
    }

    ActionDialog("Зачисление: ${app.childFio}", "Зачислить", onDismiss, {
        val g = groupId ?: error("Выберите группу")
        result = vm.api.acceptApplication(app.id, g, if (createAccount) username.trim() else null, if (createAccount) password else null)
    }) {
        Text("Группа", fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.forEach { g -> FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(createAccount, { createAccount = it })
            Text("Создать аккаунт родителя")
        }
        if (createAccount) {
            OutlinedTextField(username, { username = it.take(50) }, label = { Text("Логин") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it.take(128) }, label = { Text("Пароль") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(
                "Если у родителя уже есть аккаунт с тем же телефоном, ребёнок будет привязан к нему.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

// ======================================================== Оплата

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(vm: AppViewModel, padding: PaddingValues) {
    data class Data(val children: List<Child>, val groups: List<Group>, val payments: List<Payment>)
    val data = rememberLoadable { Data(vm.api.children(), vm.api.groups(), vm.api.payments()) }
    var period by rememberSaveable { mutableStateOf(Dates.currentPeriod()) }
    var editing by remember { mutableStateOf<Child?>(null) }
    var onlyDebtors by rememberSaveable { mutableStateOf(false) }
    var reminding by remember { mutableStateOf(false) }

    PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload, modifier = Modifier.padding(padding)) {
        LoadableContent(data) { d ->
            val byChild = d.payments.filter { it.period == period }.associateBy { it.childId }
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { period = shiftPeriod(period, -1) }) { Text("‹") }
                        Text(Dates.period(period), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { period = shiftPeriod(period, 1) }) { Text("›") }
                    }
                    val paid = d.children.count { byChild[it.id]?.status == PaymentStatus.PAID }
                    Text("Оплатили: $paid из ${d.children.size}", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(onlyDebtors, { onlyDebtors = it })
                        Text("Только не оплатившие", modifier = Modifier.weight(1f))
                        TextButton(onClick = { reminding = true }) { Text("Напомнить должникам") }
                    }
                }
                d.groups.sortedBy { it.name }.forEach { group ->
                    val kids = d.children.filter { it.groupId == group.id }
                        .filter { !onlyDebtors || byChild[it.id]?.status != PaymentStatus.PAID }
                    if (kids.isEmpty()) return@forEach
                    item(key = "g-${group.id}") {
                        Text(group.name, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    }
                    items(kids, key = { it.id }) { child ->
                        val p = byChild[child.id]
                        Row(
                            Modifier.fillMaxWidth().clickable { editing = child }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(child.fio)
                                if (p != null && p.amount > 0) Text("${p.amount} ₽", style = MaterialTheme.typography.bodySmall)
                            }
                            PaymentBadge(p?.status ?: PaymentStatus.UNPAID)
                        }
                        HorizontalDivider()
                    }
                }
            }
            if (reminding) {
                val snackbar = LocalSnackbar.current
                val debtors = d.children.count { it.groupId.isNotBlank() && byChild[it.id]?.status != PaymentStatus.PAID }
                ActionDialog("Напомнить об оплате?", "Отправить", { reminding = false }, {
                    val sent = vm.api.remindDebtors(period).sent
                    reminding = false
                    snackbar.showSnackbar("Напоминание получили родителей: $sent")
                }) {
                    Text("Не оплачено за ${Dates.period(period).lowercase()}: $debtors. Родители с аккаунтом получат уведомление в приложении. Повторно — не раньше чем через 12 часов.")
                }
            }
            editing?.let { child ->
                PaymentDialog(vm, child, period, byChild[child.id], onClose = { saved ->
                    editing = null
                    if (saved) data.reload()
                })
            }
        }
    }
}

private fun shiftPeriod(period: String, months: Long): String =
    java.time.YearMonth.parse(period).plusMonths(months).toString()

@Composable
private fun PaymentDialog(vm: AppViewModel, child: Child, period: String, existing: Payment?, onClose: (saved: Boolean) -> Unit) {
    val snackbar = LocalSnackbar.current
    var status by remember { mutableStateOf(existing?.status ?: PaymentStatus.PAID) }
    var amount by remember { mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    ActionDialog("${child.fio} · ${Dates.period(period)}", "Сохранить", { onClose(false) }, {
        val sum = amount.trim().ifEmpty { "0" }.toIntOrNull() ?: error("Сумма должна быть числом")
        vm.api.savePayment(child.id, period, sum, status, note.trim())
        onClose(true)
        snackbar.showSnackbar("Оплата сохранена")
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PaymentStatus.all.forEach { s -> FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) }) }
        }
        OutlinedTextField(
            amount, { v -> amount = v.filter { it.isDigit() }.take(7) }, label = { Text("Сумма, ₽") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(note, { note = it.take(500) }, label = { Text("Комментарий") }, modifier = Modifier.fillMaxWidth())
    }
}
