package ru.osnova.academy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Announcement
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.theme.Brand

/** Плашка «нет связи»: экран показывает данные, сохранённые на телефоне. */
@Composable
fun OfflineBanner(visible: Boolean) {
    if (!visible) return
    Surface(color = Brand.WarnBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            "Нет связи с сервером — показаны данные, сохранённые на телефоне.",
            color = Brand.WarnText,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(10.dp),
        )
    }
}

/** Карточка объявления академии. */
@Composable
fun AnnouncementCard(a: Announcement, onDelete: (() -> Unit)? = null) {
    Surface(color = Brand.InfoBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.title, fontWeight = FontWeight.SemiBold, color = Brand.InfoText, modifier = Modifier.weight(1f))
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Удалить", color = Brand.RedDeep) }
            }
            if (a.body.isNotBlank()) Text(a.body, style = MaterialTheme.typography.bodyMedium)
            Text(
                listOfNotNull(a.groupName.ifBlank { "Вся академия" }, a.authorName.ifBlank { null }, Dates.dateTime(a.createdAt)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Может ли пользователь удалить объявление (админ — любое, тренер — своё). */
fun canDelete(user: User, a: Announcement) = user.role == Roles.ADMIN || a.authorId == user.id

/** Новое объявление. allowAcademy — можно ли писать всей академии (только администратор). */
@Composable
fun AnnouncementDialog(
    groups: List<Group>,
    allowAcademy: Boolean,
    onDismiss: () -> Unit,
    onPost: suspend (title: String, body: String, groupId: String?) -> Unit,
) {
    var groupId by remember { mutableStateOf(if (allowAcademy) null else groups.firstOrNull()?.id) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    ActionDialog("Новое объявление", "Отправить", onDismiss, {
        if (title.isBlank()) error("Напишите заголовок")
        if (!allowAcademy && groupId == null) error("Выберите группу")
        onPost(title.trim(), body.trim(), groupId)
    }) {
        Text("Кому", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (allowAcademy) FilterChip(selected = groupId == null, onClick = { groupId = null }, label = { Text("Вся академия") })
            groups.forEach { g -> FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) }) }
        }
        OutlinedTextField(title, { title = it.take(150) }, label = { Text("Заголовок, например «Турнир в субботу»") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(body, { body = it.take(2000) }, label = { Text("Текст") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Text("Родители (и тренер группы) получат уведомление.", style = MaterialTheme.typography.bodySmall)
    }
}

/** Заметки о ребёнке — видят только тренер и администратор. */
@Composable
fun NotesDialog(vm: AppViewModel, user: User, childId: String, childFio: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val notes = rememberLoadable(childId) { vm.api.notes(childId) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заметки: $childFio") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Видят только тренер и администратор, родителям не показываются.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(text, { text = it.take(1000) }, label = { Text("Новая заметка") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                TextButton(enabled = !busy && text.isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            vm.api.addNote(childId, text.trim())
                            text = ""
                            notes.reload()
                        } catch (e: Exception) {
                            error = e.message
                        }
                        busy = false
                    }
                }) { Text("Добавить заметку") }
                ErrorText(error)
                LoadableContent(notes) { list ->
                    if (list.isEmpty()) Text("Заметок пока нет.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.forEach { n ->
                        HorizontalDivider()
                        Text(n.text)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${n.authorName} · ${Dates.dateTime(n.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (user.role == Roles.ADMIN || n.authorId == user.id) {
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { vm.api.deleteNote(n.id) }.onFailure { error = it.message }
                                        notes.reload()
                                    }
                                }) { Text("Удалить", color = Brand.RedDeep) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
