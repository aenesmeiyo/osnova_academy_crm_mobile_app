package ru.osnova.academy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Branch
import ru.osnova.academy.data.Child
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.Payment
import ru.osnova.academy.data.PaymentStatus
import ru.osnova.academy.ui.components.Badge
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.InfoRow
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.Panel
import ru.osnova.academy.ui.components.SectionTitle
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand

@Composable
fun PaymentBadge(status: String) {
    when (status) {
        PaymentStatus.PAID -> Badge(status, Brand.OkBg, Brand.OkText)
        PaymentStatus.PARTIAL -> Badge(status, Brand.WarnBg, Brand.WarnText)
        else -> Badge(status, Brand.BadBg, Brand.BadText)
    }
}

/** Кабинет родителя: карточки детей с оплатой и посещаемостью. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildrenScreen(vm: AppViewModel, padding: PaddingValues) {
    data class Data(val children: List<Child>, val groups: List<Group>, val branches: List<Branch>, val payments: List<Payment>)
    val data = rememberLoadable { Data(vm.api.children(), vm.api.groups(), vm.api.branches(), vm.api.payments()) }

    PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload, modifier = Modifier.padding(padding)) {
        LoadableContent(data) { d ->
            if (d.children.isEmpty()) {
                EmptyBox("К вашему аккаунту пока не привязан ни один ребёнок. Обратитесь к администратору академии.")
                return@LoadableContent
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(d.children, key = { it.id }) { child ->
                    val group = d.groups.find { it.id == child.groupId }
                    val branch = d.branches.find { it.id == group?.branchId }
                    ChildCard(vm, child, group, branch, d.payments.filter { it.childId == child.id }.sortedByDescending { it.period })
                }
            }
        }
    }
}

@Composable
private fun ChildCard(vm: AppViewModel, child: Child, group: Group?, branch: Branch?, payments: List<Payment>) {
    val attendance = rememberLoadable(child.id) { vm.api.childAttendance(child.id) }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(child.fio, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(group?.name ?: "Группа не назначена", branch?.name).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            InfoRow("Дата рождения", Dates.full(child.dob))

            SectionTitle("Оплата")
            val current = payments.find { it.period == Dates.currentPeriod() }
            if (current == null && payments.isEmpty()) {
                Text("Данных об оплате пока нет.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            payments.take(6).forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Dates.period(p.period), fontWeight = if (p == current) FontWeight.Bold else null)
                        val details = listOfNotNull(p.amount.takeIf { it > 0 }?.let { "$it ₽" }, p.note.ifBlank { null }).joinToString(" · ")
                        if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall)
                    }
                    PaymentBadge(p.status)
                }
            }

            SectionTitle("Посещаемость")
            LoadableContent(attendance) { history ->
                if (history.isEmpty()) {
                    Text("Пока нет отметок о посещаемости.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Посещено ${history.count { it.present }} из ${history.size} занятий", fontWeight = FontWeight.SemiBold)
                    history.take(8).forEach { h ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Dates.dayTitle(h.date), modifier = Modifier.weight(1f))
                            if (h.present) Badge("Был(а)", Brand.OkBg, Brand.OkText) else Badge("Не был(а)", Brand.BadBg, Brand.BadText)
                        }
                    }
                }
            }
        }
    }
}
