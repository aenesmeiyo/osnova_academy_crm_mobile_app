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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.DateField
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.ErrorText
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.SectionTitle
import ru.osnova.academy.ui.components.dialPhone
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.components.NotesDialog
import ru.osnova.academy.ui.components.OfflineBanner
import ru.osnova.academy.ui.theme.Brand
import ru.osnova.academy.data.ApiException
import ru.osnova.academy.data.PendingAttendance

@Composable
fun AttendanceScreen(vm: AppViewModel, user: User, padding: PaddingValues, target: AttendanceTarget?) {
    data class Base(val groups: List<ru.osnova.academy.data.Group>, val children: List<ru.osnova.academy.data.Child>)
    val base = rememberLoadable(user.id) { Base(vm.api.groups(), vm.api.children()) }

    Column(Modifier.padding(padding)) {
        LoadableContent(base) { (groups, children) ->
            if (groups.isEmpty()) {
                EmptyBox("Вам пока не назначена ни одна группа. Обратитесь к администратору.")
                return@LoadableContent
            }
            var groupId by rememberSaveable(target) { mutableStateOf(target?.groupId ?: groups.first().id) }
            var date by rememberSaveable(target) { mutableStateOf(target?.date ?: Dates.iso(Dates.today())) }
            val roster = children.filter { it.groupId == groupId }

            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { g -> FilterChip(selected = g.id == groupId, onClick = { groupId = g.id }, label = { Text(g.name) }) }
            }
            DateField(
                "Дата занятия",
                Dates.parse(date),
                { date = Dates.iso(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                minDate = if (user.role == Roles.ADMIN) null else Dates.today().minusDays(TRAINER_ATTENDANCE_DAYS),
                maxDate = Dates.today(),
            )
            AttendanceEditor(vm, user, groupId, date, roster)
        }
    }
}

@Composable
private fun AttendanceEditor(vm: AppViewModel, user: User, groupId: String, date: String, roster: List<ru.osnova.academy.data.Child>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val saved = rememberLoadable(groupId, date) { vm.api.attendance(groupId, date) }
    val history = rememberLoadable(groupId) { vm.api.attendanceHistory(groupId) }
    // Кто заранее предупредил, что не придёт (если связи нет — просто не покажем).
    val absences = rememberLoadable(groupId, date) { runCatching { vm.api.absences(date, date, groupId) }.getOrDefault(emptyList()) }
    var notesFor by remember { mutableStateOf<ru.osnova.academy.data.Child?>(null) }
    val draft = remember(groupId, date) { mutableStateMapOf<String, Boolean>() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(saved.value) {
        saved.value?.let { draft.clear(); draft.putAll(it) }
    }

    if (roster.isEmpty()) {
        EmptyBox("В этой группе пока нет детей.")
        return
    }
    notesFor?.let { c -> NotesDialog(vm, user, c.id, c.fio, onDismiss = { notesFor = null }) }
    LoadableContent(saved) {
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item { OfflineBanner(vm.api.lastFromCache) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Пришли: ${roster.count { draft[it.id] == true }} из ${roster.size}", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { roster.forEach { draft[it.id] = true } }) { Text("Отметить всех") }
                }
            }
            items(roster, key = { it.id }) { child ->
                Row(
                    Modifier.fillMaxWidth().clickable { draft[child.id] = !(draft[child.id] ?: false) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = draft[child.id] == true, onCheckedChange = { draft[child.id] = it })
                    // Нажатие на имя — заметки о ребёнке.
                    Column(Modifier.weight(1f).clickable { notesFor = child }) {
                        Text(child.fio)
                        absences.value?.find { it.childId == child.id }?.let { a ->
                            Text(
                                "Предупредили: не придёт" + if (a.reason.isNotBlank()) " (" + a.reason + ")" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = Brand.WarnText,
                            )
                        }
                        if (child.parentFio.isNotBlank()) {
                            Text(child.parentFio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (child.phone.isNotBlank()) {
                        IconButton(onClick = { dialPhone(context, child.phone) }) {
                            Icon(Icons.Filled.Call, contentDescription = "Позвонить родителю")
                        }
                    }
                }
                HorizontalDivider()
            }
            item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ErrorText(error)
                    Button(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    // Отправляем отметку по каждому ребёнку группы, включая «не был».
                                    vm.api.saveAttendance(groupId, date, roster.associate { it.id to (draft[it.id] == true) })
                                    history.reload()
                                    snackbar.showSnackbar("Посещаемость сохранена")
                                } catch (e: ApiException) {
                                    if (e.status == 0) {
                                        // Нет связи (например, на поле) — сохраняем на телефоне, отправится само.
                                        PendingAttendance.enqueue(context, PendingAttendance.Item(groupId, date, roster.associate { it.id to (draft[it.id] == true) }))
                                        snackbar.showSnackbar("Нет связи: отметки сохранены на телефоне и отправятся автоматически")
                                    } else {
                                        error = e.message
                                    }
                                } catch (e: Exception) {
                                    error = e.message
                                }
                                busy = false
                            }
                        },
                    ) { Text(if (busy) "Сохраняем…" else "Сохранить посещаемость") }
                }
            }
            item {
                Text(
                    "Нажмите на имя ребёнка, чтобы открыть заметки о нём.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            val recent = history.value.orEmpty().take(10)
            if (recent.isNotEmpty()) {
                item { SectionTitle("Последние занятия") }
                items(recent, key = { "h-" + it.date }) { h ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(Dates.dayTitle(h.date), modifier = Modifier.weight(1f))
                        Text("${h.present} / ${h.total}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
