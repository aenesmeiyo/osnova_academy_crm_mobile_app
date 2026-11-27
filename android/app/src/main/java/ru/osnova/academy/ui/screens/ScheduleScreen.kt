package ru.osnova.academy.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.ChildRef
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.PaymentStatus
import ru.osnova.academy.data.Lesson
import ru.osnova.academy.data.LessonStatus
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.ActionDialog
import ru.osnova.academy.ui.components.CancelLessonDialog
import ru.osnova.academy.ui.components.DateField
import ru.osnova.academy.ui.components.DayHeader
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.ErrorBox
import ru.osnova.academy.ui.components.LessonCard
import ru.osnova.academy.ui.components.LoadingBox
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.MoveLessonDialog
import ru.osnova.academy.ui.components.TimeField
import ru.osnova.academy.ui.components.AnnouncementCard
import ru.osnova.academy.ui.components.OfflineBanner
import ru.osnova.academy.ui.theme.Brand
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import ru.osnova.academy.ui.components.rememberLoadable
import java.time.LocalDate
import java.time.LocalTime

/** Сколько дней показывать на одной «странице» расписания. */
private const val PAGE_DAYS = 14L

/** Тренер может отмечать посещаемость только за последние 14 дней (так же проверяет сервер). */
const val TRAINER_ATTENDANCE_DAYS = 14L

private sealed interface LessonAction {
    data class Cancel(val lesson: Lesson) : LessonAction
    data class Move(val lesson: Lesson) : LessonAction
    data class Undo(val lesson: Lesson) : LessonAction
    data object Add : LessonAction
    data class ReportAbsence(val lesson: Lesson, val child: ChildRef) : LessonAction
    data class CancelAbsence(val lesson: Lesson, val child: ChildRef) : LessonAction
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: AppViewModel, user: User, padding: PaddingValues, onMarkAttendance: (AttendanceTarget) -> Unit) {
    val canEdit = user.role == Roles.ADMIN || user.role == Roles.TRAINER
    var pageStart by rememberSaveable { mutableStateOf(Dates.iso(Dates.today())) }
    val from = Dates.parse(pageStart)
    val to = from.plusDays(PAGE_DAYS - 1)
    val lessons = rememberLoadable(pageStart) { vm.api.schedule(Dates.iso(from), Dates.iso(to)) }
    val groups = rememberLoadable(user.id) { if (canEdit) vm.api.groups() else emptyList() }
    var groupFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var action by remember { mutableStateOf<LessonAction?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    fun done(message: String) {
        action = null
        lessons.reload()
        scope.launch { snackbar.showSnackbar(message) }
    }

    Box(Modifier.padding(padding).fillMaxSize()) {
        PullToRefreshBox(isRefreshing = lessons.loading && lessons.value != null, onRefresh = lessons.reload) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { pageStart = Dates.iso(from.minusDays(7)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Раньше")
                        }
                        Text(
                            "${Dates.short(Dates.iso(from))} — ${Dates.short(Dates.iso(to))}",
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (from != Dates.today()) {
                            TextButton(onClick = { pageStart = Dates.iso(Dates.today()) }) { Text("Сегодня") }
                        }
                        IconButton(onClick = { pageStart = Dates.iso(from.plusDays(7)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Позже")
                        }
                    }
                }
                item { OfflineBanner(vm.api.lastFromCache && lessons.value != null) }
                if (user.role == Roles.PARENT) item { ParentHeader(vm) }
                val allGroups = groups.value.orEmpty()
                if (allGroups.size > 1) {
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = groupFilter == null, onClick = { groupFilter = null }, label = { Text("Все группы") })
                            allGroups.forEach { g ->
                                FilterChip(selected = groupFilter == g.id, onClick = { groupFilter = g.id }, label = { Text(g.name) })
                            }
                        }
                    }
                }

                val list = lessons.value
                when {
                    list == null && lessons.error != null -> item { ErrorBox(lessons.error, lessons.reload) }
                    list == null -> item { LoadingBox() }
                    else -> {
                        val shown = list.filter { groupFilter == null || it.groupId == groupFilter }
                        val next = shown.firstOrNull { it.status != LessonStatus.CANCELLED && !Dates.isPast(it) }
                        if (shown.isEmpty()) {
                            item { EmptyBox(if (user.role == Roles.PARENT) "В эти дни тренировок нет." else "В эти дни занятий нет.") }
                        }
                        shown.groupBy { it.date }.forEach { (date, dayLessons) ->
                            item(key = "day-$date") { DayHeader(date) }
                            items(dayLessons, key = { it.id }) { lesson ->
                                LessonCard(
                                    lesson = lesson,
                                    highlight = lesson == next,
                                    showTrainer = user.role == Roles.ADMIN,
                                    showChildren = user.role == Roles.PARENT,
                                    actions = when {
                                        canEdit -> {
                                            { LessonActions(lesson, user, onAction = { action = it }, onMarkAttendance = onMarkAttendance) }
                                        }
                                        lesson.status != LessonStatus.CANCELLED && !Dates.isPast(lesson) && lesson.children.isNotEmpty() -> {
                                            { ParentLessonActions(lesson, onAction = { action = it }) }
                                        }
                                        else -> null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (canEdit) {
            ExtendedFloatingActionButton(
                onClick = { action = LessonAction.Add },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Занятие") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    when (val a = action) {
        is LessonAction.Cancel -> CancelLessonDialog(a.lesson, { action = null }) { note ->
            vm.api.cancelLesson(a.lesson, note)
            done("Занятие отменено")
        }
        is LessonAction.Move -> MoveLessonDialog(a.lesson, allowPast = user.role == Roles.ADMIN, onDismiss = { action = null }) { d, s, e, note ->
            vm.api.moveLesson(a.lesson, d, s, e, note)
            done("Занятие перенесено")
        }
        is LessonAction.Undo -> {
            val extra = a.lesson.status == LessonStatus.EXTRA
            ActionDialog(
                title = if (extra) "Удалить доп. занятие?" else "Вернуть как было?",
                confirmText = if (extra) "Удалить" else "Вернуть",
                onDismiss = { action = null },
                onConfirm = {
                    vm.api.undoLessonChange(a.lesson.exceptionId ?: return@ActionDialog)
                    done(if (extra) "Занятие удалено" else "Изменение отменено")
                },
            ) {
                Text(
                    if (extra) "Занятие пропадёт из расписания у родителей."
                    else "Занятие вернётся на обычное время по расписанию группы."
                )
            }
        }
        LessonAction.Add -> AddLessonDialog(groups.value.orEmpty(), allowPast = user.role == Roles.ADMIN, onDismiss = { action = null }) { g, d, s, e, place, note ->
            vm.api.addExtraLesson(g, d, s, e, place, note)
            done("Занятие добавлено")
        }
        is LessonAction.ReportAbsence -> {
            var reason by remember { mutableStateOf("") }
            ActionDialog("${a.child.fio} не придёт?", "Предупредить тренера", { action = null }, {
                vm.api.reportAbsence(a.child.id, a.lesson.date, reason.trim())
                done("Тренер предупреждён")
            }) {
                Text("${a.lesson.groupName}, ${Dates.dayTitle(a.lesson.date)}, ${a.lesson.start}. Тренер получит уведомление.")
                OutlinedTextField(reason, { reason = it.take(300) }, label = { Text("Причина (необязательно)") }, modifier = Modifier.fillMaxWidth())
            }
        }
        is LessonAction.CancelAbsence -> ActionDialog("${a.child.fio} всё-таки придёт?", "Да, придёт", { action = null }, {
            vm.api.cancelAbsence(a.child.absenceId ?: return@ActionDialog)
            done("Тренер увидит, что ребёнок придёт")
        }) { Text("Предупреждение об отсутствии будет снято.") }
        null -> Unit
    }
}

/** Кнопки родителя на карточке занятия: «Не придёт» / «Придёт» для каждого ребёнка. */
@Composable
private fun ParentLessonActions(lesson: Lesson, onAction: (LessonAction) -> Unit) {
    val many = lesson.children.size > 1
    lesson.children.forEach { c ->
        val who = if (many) " (${c.fio.substringBefore(' ')})" else ""
        if (c.absent) {
            OutlinedButton(onClick = { onAction(LessonAction.CancelAbsence(lesson, c)) }) { Text("Всё-таки придёт$who") }
        } else {
            OutlinedButton(onClick = { onAction(LessonAction.ReportAbsence(lesson, c)) }) { Text("Не придёт$who") }
        }
    }
}

/** Над расписанием родителя: напоминание об оплате и объявления академии. */
@Composable
private fun ParentHeader(vm: AppViewModel) {
    data class Info(val unpaid: List<String>, val announcements: List<ru.osnova.academy.data.Announcement>)
    val info = rememberLoadable {
        val period = Dates.currentPeriod()
        val payments = vm.api.payments()
        val unpaid = vm.api.children().filter { c ->
            c.groupId.isNotBlank() && payments.none { it.childId == c.id && it.period == period && it.status == PaymentStatus.PAID }
        }.map { it.fio }
        Info(unpaid, vm.api.announcements().take(3))
    }
    val d = info.value ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (d.unpaid.isNotEmpty()) {
            Surface(color = Brand.WarnBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Оплата за ${Dates.period(Dates.currentPeriod()).lowercase()} ещё не отмечена: ${d.unpaid.joinToString()}. " +
                        "Если вы уже оплатили — администратор скоро отметит.",
                    color = Brand.WarnText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
                // Здесь появится кнопка онлайн-оплаты (СБП/ЮKassa), когда академия
                // заключит договор с платёжным сервисом.
            }
        }
        d.announcements.forEach { AnnouncementCard(it) }
    }
}

@Composable
private fun LessonActions(
    lesson: Lesson,
    user: User,
    onAction: (LessonAction) -> Unit,
    onMarkAttendance: (AttendanceTarget) -> Unit,
) {
    val today = Dates.today()
    val date = Dates.parse(lesson.date)
    val isAdmin = user.role == Roles.ADMIN
    // Тренер не меняет прошедшие занятия — это же проверяет сервер.
    val editable = isAdmin || (date >= today && Dates.parse(lesson.slotDate) >= today)
    val canMark = lesson.status != LessonStatus.CANCELLED && date <= today &&
        (isAdmin || date >= today.minusDays(TRAINER_ATTENDANCE_DAYS))

    if (canMark) {
        Button(onClick = { onMarkAttendance(AttendanceTarget(lesson.groupId, lesson.date)) }) { Text("Отметить") }
    }
    if (!editable) return
    when (lesson.status) {
        LessonStatus.SCHEDULED -> {
            OutlinedButton(onClick = { onAction(LessonAction.Cancel(lesson)) }) { Text("Отменить") }
            OutlinedButton(onClick = { onAction(LessonAction.Move(lesson)) }) { Text("Перенести") }
        }
        LessonStatus.CANCELLED -> OutlinedButton(onClick = { onAction(LessonAction.Undo(lesson)) }) { Text("Вернуть") }
        LessonStatus.MOVED -> {
            OutlinedButton(onClick = { onAction(LessonAction.Move(lesson)) }) { Text("Перенести") }
            OutlinedButton(onClick = { onAction(LessonAction.Undo(lesson)) }) { Text("Вернуть") }
        }
        LessonStatus.EXTRA -> {
            OutlinedButton(onClick = { onAction(LessonAction.Move(lesson)) }) { Text("Перенести") }
            OutlinedButton(onClick = { onAction(LessonAction.Undo(lesson)) }) { Text("Удалить") }
        }
    }
}

@Composable
private fun AddLessonDialog(
    groups: List<Group>,
    allowPast: Boolean,
    onDismiss: () -> Unit,
    onConfirm: suspend (groupId: String, date: String, start: String, end: String, place: String, note: String) -> Unit,
) {
    var groupId by remember { mutableStateOf(groups.singleOrNull()?.id) }
    var date by remember { mutableStateOf<LocalDate?>(Dates.today()) }
    var start by remember { mutableStateOf<LocalTime?>(null) }
    var end by remember { mutableStateOf<LocalTime?>(null) }
    var place by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    ActionDialog("Дополнительное занятие", "Добавить", onDismiss, {
        val g = groupId ?: error("Выберите группу")
        val d = date ?: error("Выберите дату")
        val s = start ?: error("Укажите начало")
        val e = end ?: error("Укажите окончание")
        if (e <= s) error("Окончание должно быть позже начала")
        onConfirm(g, d.toString(), s.toString(), e.toString(), place.trim(), note.trim())
    }) {
        if (groups.isEmpty()) Text("Нет доступных групп.")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.forEach { g ->
                FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) })
            }
        }
        DateField("Дата", date, { date = it }, minDate = if (allowPast) null else Dates.today())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Начало", start, { start = it }, Modifier.weight(1f))
            TimeField("Конец", end, { end = it }, Modifier.weight(1f))
        }
        OutlinedTextField(place, { place = it.take(200) }, label = { Text("Место (если не как обычно)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(note, { note = it.take(300) }, label = { Text("Комментарий") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Text("Родители группы увидят занятие в приложении.", style = MaterialTheme.typography.bodySmall)
    }
}
