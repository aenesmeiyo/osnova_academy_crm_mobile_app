package ru.osnova.academy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Announcement
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.Lesson
import ru.osnova.academy.data.LessonStatus
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.AnnouncementCard
import ru.osnova.academy.ui.components.AnnouncementDialog
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.LessonCard
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.OfflineBanner
import ru.osnova.academy.ui.components.SectionTitle
import ru.osnova.academy.ui.components.canDelete
import ru.osnova.academy.ui.components.rememberLoadable

/**
 * Главный экран тренера: занятия сегодня (кто предупредил, что не придёт,
 * и кнопка «Отметить»), завтра — коротко, и объявления.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(vm: AppViewModel, user: User, padding: PaddingValues, onMarkAttendance: (AttendanceTarget) -> Unit) {
    data class Data(val lessons: List<Lesson>, val groups: List<Group>, val announcements: List<Announcement>)
    val today = Dates.iso(Dates.today())
    val tomorrow = Dates.iso(Dates.today().plusDays(1))
    val data = rememberLoadable { Data(vm.api.schedule(today, tomorrow), vm.api.groups(), vm.api.announcements()) }
    var posting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload, modifier = Modifier.padding(padding).fillMaxSize()) {
        LoadableContent(data) { d ->
            val todayLessons = d.lessons.filter { it.date == today }
            val tomorrowLessons = d.lessons.filter { it.date == tomorrow && it.status != LessonStatus.CANCELLED }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { OfflineBanner(vm.api.lastFromCache) }
                item { Text(Dates.dayTitle(today), style = MaterialTheme.typography.titleLarge) }
                if (todayLessons.isEmpty()) item { EmptyBox("Сегодня занятий нет.") }
                items(todayLessons, key = { "t-" + it.id }) { lesson ->
                    LessonCard(lesson, highlight = !Dates.isPast(lesson) && lesson.status != LessonStatus.CANCELLED) {
                        if (lesson.status != LessonStatus.CANCELLED) {
                            Button(onClick = { onMarkAttendance(AttendanceTarget(lesson.groupId, lesson.date)) }) {
                                Text("Отметить посещаемость")
                            }
                        }
                    }
                }
                item { SectionTitle("Завтра") }
                if (tomorrowLessons.isEmpty()) item { Text("Занятий нет.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(tomorrowLessons, key = { "m-" + it.id }) { lesson ->
                    val absent = if (lesson.absences.isNotEmpty()) " · не придут: ${lesson.absences.size}" else ""
                    Text("${lesson.start}–${lesson.end}  ${lesson.groupName}$absent")
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Объявления", Modifier.weight(1f))
                        if (d.groups.isNotEmpty()) TextButton(onClick = { posting = true }) { Text("+ Написать группе") }
                    }
                }
                if (d.announcements.isEmpty()) item { Text("Объявлений нет.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(d.announcements, key = { "a-" + it.id }) { a ->
                    AnnouncementCard(a, onDelete = if (canDelete(user, a)) {
                        {
                            scope.launch {
                                runCatching { vm.api.deleteAnnouncement(a.id) }
                                data.reload()
                            }
                        }
                    } else null)
                }
            }
            if (posting) {
                AnnouncementDialog(d.groups, allowAcademy = false, onDismiss = { posting = false }) { title, body, groupId ->
                    vm.api.postAnnouncement(title, body, groupId)
                    posting = false
                    data.reload()
                    snackbar.showSnackbar("Объявление отправлено")
                }
            }
        }
    }
}
