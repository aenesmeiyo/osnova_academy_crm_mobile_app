package ru.osnova.academy.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Lesson
import ru.osnova.academy.data.LessonStatus
import ru.osnova.academy.ui.theme.Brand
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun LessonStatusBadge(lesson: Lesson) {
    when (lesson.status) {
        LessonStatus.CANCELLED -> Badge("Отменено", Brand.BadBg, Brand.BadText)
        LessonStatus.MOVED -> Badge("Перенесено", Brand.WarnBg, Brand.WarnText)
        LessonStatus.EXTRA -> Badge("Доп. занятие", Brand.InfoBg, Brand.InfoText)
    }
}

/**
 * Карточка занятия. showGroupInfo — показывать тренера (для админа),
 * showChildren — кто из детей родителя ходит в группу.
 */
@Composable
fun LessonCard(
    lesson: Lesson,
    highlight: Boolean = false,
    showTrainer: Boolean = false,
    showChildren: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
) {
    val cancelled = lesson.status == LessonStatus.CANCELLED
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) Brand.BadBg.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (highlight) 2.dp else 1.dp, if (highlight) Brand.Red else Brand.Line),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(
                    "${lesson.start}–${lesson.end}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textDecoration = if (cancelled) TextDecoration.LineThrough else null,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    lesson.groupName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                    textDecoration = if (cancelled) TextDecoration.LineThrough else null,
                )
            }
            Text(lesson.place.ifBlank { lesson.branchName }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (showTrainer && lesson.trainerFio.isNotBlank()) {
                Text("Тренер: ${lesson.trainerFio}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showChildren) {
                lesson.children.forEach { c ->
                    val reason = if (c.reason.isNotBlank()) " (${c.reason})" else ""
                    Text(
                        if (c.absent) "${c.fio} — не придёт$reason" else c.fio,
                        fontSize = 13.sp,
                        color = if (c.absent) Brand.WarnText else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (lesson.absences.isNotEmpty()) {
                Text(
                    "Не придут: " + lesson.absences.joinToString { a -> a.fio + if (a.reason.isNotBlank()) " (${a.reason})" else "" },
                    fontSize = 13.sp,
                    color = Brand.WarnText,
                )
            }
            if (lesson.status == LessonStatus.MOVED && lesson.originalDate != null) {
                Text(
                    "Перенесено с ${Dates.short(lesson.originalDate)}, ${lesson.originalStart}",
                    fontSize = 13.sp,
                    color = Brand.WarnText,
                )
            }
            if (lesson.note.isNotBlank()) {
                Text(lesson.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (highlight) Badge("Ближайшая", Brand.OkBg, Brand.OkText)
                LessonStatusBadge(lesson)
            }
            if (actions != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
            }
        }
    }
}

/** Заголовок дня в списке занятий. */
@Composable
fun DayHeader(iso: String) {
    val today = Dates.iso(Dates.today())
    val tomorrow = Dates.iso(Dates.today().plusDays(1))
    val suffix = when (iso) {
        today -> " · сегодня"
        tomorrow -> " · завтра"
        else -> ""
    }
    Text(
        Dates.dayTitle(iso) + suffix,
        fontWeight = FontWeight.Bold,
        color = if (iso == today) Brand.Red else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

/** Диалог с действием, которое выполняется на сервере; ошибки показываются внутри. */
@Composable
fun ActionDialog(
    title: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: suspend () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        onConfirm()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.message
                    }
                    busy = false
                }
            }) { Text(if (busy) "Сохраняем…" else confirmText) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun CancelLessonDialog(lesson: Lesson, onDismiss: () -> Unit, onConfirm: suspend (note: String) -> Unit) {
    var note by remember { mutableStateOf("") }
    ActionDialog("Отменить занятие?", "Отменить занятие", onDismiss, { onConfirm(note.trim()) }) {
        Text("${lesson.groupName}, ${Dates.dayTitle(lesson.date)}, ${lesson.start}–${lesson.end}. Родители увидят отмену в приложении.")
        OutlinedTextField(note, { note = it.take(300) }, label = { Text("Причина (необязательно)") }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun MoveLessonDialog(
    lesson: Lesson,
    allowPast: Boolean,
    onDismiss: () -> Unit,
    onConfirm: suspend (date: String, start: String, end: String, note: String) -> Unit,
) {
    var date by remember { mutableStateOf<LocalDate?>(Dates.parse(lesson.date)) }
    var start by remember { mutableStateOf<LocalTime?>(LocalTime.parse(lesson.start)) }
    var end by remember { mutableStateOf<LocalTime?>(LocalTime.parse(lesson.end)) }
    var note by remember { mutableStateOf(lesson.note) }
    ActionDialog("Перенести занятие", "Перенести", onDismiss, {
        val d = date ?: error("Выберите дату")
        val s = start ?: error("Укажите начало")
        val e = end ?: error("Укажите окончание")
        if (e <= s) error("Окончание должно быть позже начала")
        onConfirm(d.toString(), s.toString(), e.toString(), note.trim())
    }) {
        DateField("Новая дата", date, { date = it }, minDate = if (allowPast) null else Dates.today())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Начало", start, { start = it }, Modifier.weight(1f))
            TimeField("Конец", end, { end = it }, Modifier.weight(1f))
        }
        OutlinedTextField(note, { note = it.take(300) }, label = { Text("Комментарий") }, modifier = Modifier.fillMaxWidth())
    }
}
