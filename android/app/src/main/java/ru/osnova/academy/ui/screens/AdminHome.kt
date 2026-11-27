package ru.osnova.academy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Dashboard
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.User
import ru.osnova.academy.ui.components.AnnouncementCard
import ru.osnova.academy.ui.components.AnnouncementDialog
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.SectionTitle
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand

/** Сводка администратора над списком заявок: цифры дня, проблемы, посещаемость, объявления. */
@Composable
fun AdminHomeHeader(vm: AppViewModel, user: User, openTab: (String) -> Unit) {
    val dash = rememberLoadable { vm.api.dashboard() }
    val announcements = rememberLoadable { vm.api.announcements() }
    val groups = rememberLoadable { vm.api.groups() }
    var posting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        dash.value?.let { d -> DashboardTiles(d, openTab) }

        dash.value?.groupsWithoutSchedule?.takeIf { it.isNotEmpty() }?.let { list ->
            Surface(color = Brand.BadBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().clickable { openTab("Groups") }) {
                Text(
                    "Нет расписания у групп: ${list.joinToString { it.name }}. Нажмите, чтобы задать.",
                    color = Brand.BadText,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        dash.value?.attendance30?.takeIf { it.isNotEmpty() }?.let { stats ->
            SectionTitle("Посещаемость за 30 дней")
            stats.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text(s.groupName, modifier = Modifier.width(140.dp), maxLines = 1, fontSize = 13.sp)
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brand.Chalk)) {
                        val rate = s.rate
                        if (rate != null) {
                            Box(
                                Modifier.fillMaxWidth(rate / 100f).fillMaxHeight()
                                    .background(if (rate >= 70) Brand.OkText else if (rate >= 40) Brand.WarnText else Brand.BadText)
                            )
                        }
                    }
                    Text(s.rate?.let { "$it%" } ?: "нет данных", fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp).width(70.dp))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Объявления", Modifier.weight(1f))
            TextButton(onClick = { posting = true }) { Text("+ Написать") }
        }
        announcements.value.orEmpty().take(3).forEach { a ->
            AnnouncementCard(a, onDelete = {
                scope.launch {
                    runCatching { vm.api.deleteAnnouncement(a.id) }
                    announcements.reload()
                }
            })
        }
        if (announcements.value?.isEmpty() == true) {
            Text("Объявлений пока нет.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        SectionTitle("Заявки")
    }

    if (posting) {
        AnnouncementDialog(groups.value.orEmpty(), allowAcademy = true, onDismiss = { posting = false }) { title, body, groupId ->
            vm.api.postAnnouncement(title, body, groupId)
            posting = false
            announcements.reload()
            snackbar.showSnackbar("Объявление отправлено")
        }
    }
}

@Composable
private fun DashboardTiles(d: Dashboard, openTab: (String) -> Unit) {
    val month = Dates.period(d.period.ifBlank { Dates.currentPeriod() }).lowercase()
    val tiles = listOf(
        Triple("Новые заявки", d.newApplications, null),
        Triple("Занятий сегодня", d.lessonsToday, "Schedule"),
        Triple("Не придут сегодня", d.absencesToday, "Schedule"),
        Triple("Должники ($month)", d.debtorsCount, "Payments"),
        Triple("Детей всего", d.childrenTotal, "Groups"),
        Triple("Без группы", d.childrenWithoutGroup, "Groups"),
    )
    tiles.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, value, tab) ->
                val alert = (label.startsWith("Должники") || label == "Без группы" || label == "Новые заявки") && value > 0
                Surface(
                    color = if (alert) Brand.WarnBg else Brand.Chalk,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).then(if (tab != null) Modifier.clickable { openTab(tab) } else Modifier),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("$value", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (alert) Brand.WarnText else Color.Unspecified)
                        Text(label, fontSize = 11.sp, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
