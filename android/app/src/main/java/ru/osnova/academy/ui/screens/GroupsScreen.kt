package ru.osnova.academy.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Branch
import ru.osnova.academy.data.Child
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.Group
import ru.osnova.academy.data.ParentAccountResult
import ru.osnova.academy.data.Slot
import ru.osnova.academy.data.StaffUser
import ru.osnova.academy.data.Weekdays
import ru.osnova.academy.ui.components.ActionDialog
import ru.osnova.academy.ui.components.Badge
import ru.osnova.academy.ui.components.DateField
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.InfoRow
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.LocalSnackbar
import ru.osnova.academy.ui.components.Panel
import ru.osnova.academy.ui.components.SectionTitle
import ru.osnova.academy.ui.components.TimeField
import ru.osnova.academy.ui.components.dialPhone
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand
import java.time.LocalDate
import java.time.LocalTime

/** Всё, что нужно экрану групп, загружается одним запросом-пакетом. */
private data class OrgData(
    val branches: List<Branch>,
    val groups: List<Group>,
    val children: List<Child>,
    val trainers: List<StaffUser>,
    val slots: Map<String, List<Slot>>,
) {
    fun branchTitle(id: String) = branches.find { it.id == id }?.let { it.location.ifBlank { it.title } } ?: "—"
    fun trainerName(id: String) = trainers.find { it.id == id }?.let { it.fio.ifBlank { it.username } }
    fun kids(groupId: String?) = children.filter { if (groupId == null) it.groupId.isBlank() else it.groupId == groupId }
}

/** 1 ребёнок, 2 ребёнка, 5 детей */
private fun childrenCount(n: Int): String = "$n " + when {
    n % 10 == 1 && n % 100 != 11 -> "ребёнок"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "ребёнка"
    else -> "детей"
}

private fun slotsText(slots: List<Slot>) =
    slots.sortedWith(compareBy({ it.weekday }, { it.start })).joinToString(", ") { "${Weekdays.name(it.weekday)} ${it.start}–${it.end}" }

/** Вкладка администратора «Группы»: филиалы → группы → состав, расписание, тренер. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(vm: AppViewModel, user: ru.osnova.academy.data.User, padding: PaddingValues) {
    val data = rememberLoadable {
        val groups = vm.api.groups()
        OrgData(
            branches = vm.api.branches(),
            groups = groups,
            children = vm.api.children(),
            trainers = vm.api.trainers(),
            slots = groups.associate { it.id to vm.api.slots(it.id) },
        )
    }
    var branchFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var openedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var showUnassigned by rememberSaveable { mutableStateOf(false) }
    var creatingGroup by remember { mutableStateOf(false) }

    Box(Modifier.padding(padding).fillMaxSize()) {
        PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload) {
            LoadableContent(data) { d ->
                val opened = d.groups.find { it.id == openedGroupId }
                when {
                    opened != null -> {
                        BackHandler { openedGroupId = null }
                        GroupDetail(vm, user, d, opened, onBack = { openedGroupId = null }, onChanged = data.reload)
                    }
                    showUnassigned -> {
                        BackHandler { showUnassigned = false }
                        GroupDetail(vm, user, d, null, onBack = { showUnassigned = false }, onChanged = data.reload)
                    }
                    else -> GroupList(d, branchFilter, { branchFilter = it }, { openedGroupId = it }, { showUnassigned = true })
                }
            }
        }
        if (openedGroupId == null && !showUnassigned && data.value != null) {
            ExtendedFloatingActionButton(
                onClick = { creatingGroup = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Группа") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
    val d = data.value
    if (creatingGroup && d != null) {
        GroupDialog(vm, d, null, branchFilter, onDismiss = { creatingGroup = false }) {
            creatingGroup = false
            data.reload()
        }
    }
}

@Composable
private fun GroupList(
    d: OrgData,
    branchFilter: String?,
    onBranch: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onUnassigned: () -> Unit,
) {
    val branchesWithGroups = d.branches.filter { b -> d.groups.any { it.branchId == b.id } }
    val shown = d.groups.filter { branchFilter == null || it.branchId == branchFilter }.sortedBy { it.name }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = branchFilter == null, onClick = { onBranch(null) }, label = { Text("Все филиалы") })
                branchesWithGroups.forEach { b ->
                    FilterChip(selected = branchFilter == b.id, onClick = { onBranch(b.id) }, label = { Text(d.branchTitle(b.id).take(40)) })
                }
            }
        }
        val unassigned = d.kids(null)
        if (unassigned.isNotEmpty()) {
            item {
                Panel(Modifier.clickable(onClick = onUnassigned)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Дети без группы", fontWeight = FontWeight.SemiBold)
                            Text("Нажмите, чтобы распределить по группам", style = MaterialTheme.typography.bodySmall)
                        }
                        Badge("${unassigned.size}", Brand.WarnBg, Brand.WarnText)
                    }
                }
            }
        }
        if (shown.isEmpty()) item { EmptyBox("Групп пока нет. Создайте первую кнопкой «Группа».") }
        items(shown, key = { it.id }) { g ->
            val slots = d.slots[g.id].orEmpty()
            Panel(Modifier.clickable { onOpen(g.id) }) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Badge(childrenCount(d.kids(g.id).size), Brand.Chalk, Brand.Ink)
                    }
                    Text(d.branchTitle(g.branchId), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    Text("Тренер: ${d.trainerName(g.trainerId) ?: "не назначен"}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        if (slots.isEmpty()) "Расписание не задано" else slotsText(slots),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (slots.isEmpty()) Brand.BadText else Brand.Ink,
                    )
                }
            }
        }
    }
}

/** Карточка группы (или список «без группы», если group == null). */
@Composable
private fun GroupDetail(vm: AppViewModel, user: ru.osnova.academy.data.User, d: OrgData, group: Group?, onBack: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var editingGroup by remember { mutableStateOf(false) }
    var deletingGroup by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Slot?>(null) }
    var addingSlot by remember { mutableStateOf(false) }
    var deletingSlot by remember { mutableStateOf<Slot?>(null) }
    var movingChild by remember { mutableStateOf<Child?>(null) }
    var addingChild by remember { mutableStateOf(false) }
    var accountFor by remember { mutableStateOf<Child?>(null) }
    var notesFor by remember { mutableStateOf<Child?>(null) }
    val kids = d.kids(group?.id).sortedBy { it.fio }
    val slots = group?.let { d.slots[it.id] }.orEmpty().sortedWith(compareBy({ it.weekday }, { it.start }))

    fun changed(message: String) {
        onChanged()
        scope.launch { snackbar.showSnackbar(message) }
    }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
        item {
            TextButton(onClick = onBack) { Text("← Все группы") }
            Text(group?.name ?: "Дети без группы", style = MaterialTheme.typography.titleLarge)
            if (group != null) {
                Text(d.branchTitle(group.branchId), style = MaterialTheme.typography.bodySmall)
                InfoRow("Тренер", d.trainerName(group.trainerId) ?: "не назначен")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editingGroup = true }) { Text("Изменить группу") }
                    if (kids.isEmpty()) OutlinedButton(onClick = { deletingGroup = true }) { Text("Удалить") }
                }

                SectionTitle("Регулярное расписание")
                if (slots.isEmpty()) Text("Занятий пока нет — добавьте дни и время.", color = Brand.BadText)
            }
        }
        if (group != null) {
            items(slots, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${Weekdays.name(s.weekday)}, ${s.start}–${s.end}", fontWeight = FontWeight.SemiBold)
                        if (s.place.isNotBlank()) Text(s.place, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { editingSlot = s }) { Text("Изменить") }
                    TextButton(onClick = { deletingSlot = s }) { Text("Удалить", color = Brand.RedDeep) }
                }
            }
            item {
                OutlinedButton(onClick = { addingSlot = true }) { Text("+ День занятий") }
                Text(
                    "Отмены и переносы конкретных дней — во вкладке «Расписание».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Дети (${kids.size})", Modifier.weight(1f))
                if (group != null) TextButton(onClick = { addingChild = true }) { Text("+ Добавить") }
            }
            if (kids.isEmpty()) Text("Пока никого нет.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(kids, key = { it.id }) { child ->
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(child.fio)
                    val sub = listOfNotNull(child.parentFio.ifBlank { null }, child.phone.ifBlank { null }).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                    if (child.parentUserId.isBlank()) Text("нет аккаунта родителя", style = MaterialTheme.typography.bodySmall, color = Brand.WarnText)
                }
                if (child.phone.isNotBlank()) {
                    IconButton(onClick = { dialPhone(context, child.phone) }) { Icon(Icons.Filled.Call, contentDescription = "Позвонить") }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Действия") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Заметки") }, onClick = { menu = false; notesFor = child })
                        DropdownMenuItem(text = { Text(if (group == null) "Назначить группу" else "Перевести в группу") }, onClick = { menu = false; movingChild = child })
                        if (group != null) {
                            DropdownMenuItem(text = { Text("Убрать из группы") }, onClick = {
                                menu = false
                                scope.launch {
                                    runCatching { vm.api.moveChild(child.id, null) }
                                        .onSuccess { changed("${child.fio}: без группы") }
                                        .onFailure { snackbar.showSnackbar(it.message ?: "Ошибка") }
                                }
                            })
                        }
                        if (child.parentUserId.isBlank()) {
                            DropdownMenuItem(text = { Text("Создать аккаунт родителя") }, onClick = { menu = false; accountFor = child })
                        }
                    }
                }
            }
            HorizontalDivider()
        }
    }

    if (editingGroup && group != null) {
        GroupDialog(vm, d, group, null, onDismiss = { editingGroup = false }) { editingGroup = false; changed("Группа сохранена") }
    }
    if (deletingGroup && group != null) {
        ActionDialog("Удалить группу «${group.name}»?", "Удалить", { deletingGroup = false }, {
            vm.api.deleteGroup(group.id)
            deletingGroup = false
            onBack()
            changed("Группа удалена")
        }) { Text("Регулярное расписание и история посещаемости группы тоже будут удалены.") }
    }
    if ((addingSlot || editingSlot != null) && group != null) {
        SlotDialog(editingSlot, onDismiss = { addingSlot = false; editingSlot = null }) { wd, s, e, place ->
            vm.api.saveSlot(group.id, editingSlot?.id, wd, s, e, place)
            addingSlot = false
            editingSlot = null
            changed("Расписание сохранено")
        }
    }
    deletingSlot?.let { s ->
        ActionDialog("Удалить занятие?", "Удалить", { deletingSlot = null }, {
            vm.api.deleteSlot(s.id)
            deletingSlot = null
            changed("Занятие удалено из расписания")
        }) { Text("${Weekdays.name(s.weekday)}, ${s.start}–${s.end} больше не будет в расписании группы. Родители увидят это в приложении.") }
    }
    movingChild?.let { child ->
        MoveChildDialog(d, child, onDismiss = { movingChild = null }) { target ->
            vm.api.moveChild(child.id, target.id)
            movingChild = null
            changed("${child.fio} → ${target.name}")
        }
    }
    if (addingChild && group != null) {
        AddChildDialog(vm, d, group, onDismiss = { addingChild = false }) { created ->
            addingChild = false
            changed("Ребёнок добавлен в группу")
            if (created != null && created.parentUserId.isBlank()) accountFor = created
        }
    }
    notesFor?.let { c -> ru.osnova.academy.ui.components.NotesDialog(vm, user, c.id, c.fio, onDismiss = { notesFor = null }) }
    accountFor?.let { child ->
        ParentAccountDialog(vm, child, onDismiss = { accountFor = null }, onDone = { accountFor = null; onChanged() })
    }
}

@Composable
private fun GroupDialog(vm: AppViewModel, d: OrgData, group: Group?, preferredBranch: String?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf(group?.name ?: "") }
    var branchId by remember { mutableStateOf(group?.branchId ?: preferredBranch) }
    var trainerId by remember { mutableStateOf(group?.trainerId?.ifBlank { null }) }
    ActionDialog(if (group == null) "Новая группа" else "Группа", "Сохранить", onDismiss, {
        if (name.isBlank()) error("Укажите название группы")
        val b = branchId ?: error("Выберите филиал")
        if (group == null) vm.api.createGroup(name.trim(), b, trainerId) else vm.api.updateGroup(group.id, name.trim(), b, trainerId)
        onSaved()
    }) {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it.take(120) }, label = { Text("Название, например «Дошкольники 5–6 лет»") }, modifier = Modifier.fillMaxWidth())
            Text("Тренер", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = trainerId == null, onClick = { trainerId = null }, label = { Text("не назначен") })
                d.trainers.forEach { t ->
                    FilterChip(selected = trainerId == t.id, onClick = { trainerId = t.id }, label = { Text(t.fio.ifBlank { t.username }) })
                }
            }
            Text("Филиал", fontWeight = FontWeight.SemiBold)
            d.branches.forEach { b ->
                FilterChip(selected = branchId == b.id, onClick = { branchId = b.id }, label = { Text(b.name, maxLines = 2) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SlotDialog(slot: Slot?, onDismiss: () -> Unit, onSave: suspend (Int, String, String, String) -> Unit) {
    var weekday by remember { mutableStateOf(slot?.weekday) }
    var start by remember { mutableStateOf(slot?.start?.let(LocalTime::parse)) }
    var end by remember { mutableStateOf(slot?.end?.let(LocalTime::parse)) }
    var place by remember { mutableStateOf(slot?.place ?: "") }
    ActionDialog(if (slot == null) "Новый день занятий" else "Изменить занятие", "Сохранить", onDismiss, {
        val wd = weekday ?: error("Выберите день недели")
        val s = start ?: error("Укажите начало")
        val e = end ?: error("Укажите окончание")
        if (e <= s) error("Окончание должно быть позже начала")
        onSave(wd, s.toString(), e.toString(), place.trim())
    }) {
        Text("Каждую неделю в:", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Weekdays.short.forEachIndexed { i, name ->
                FilterChip(selected = weekday == i + 1, onClick = { weekday = i + 1 }, label = { Text(name) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Начало", start, { start = it; if (end == null) end = it.plusHours(1) }, Modifier.weight(1f))
            TimeField("Конец", end, { end = it }, Modifier.weight(1f))
        }
        OutlinedTextField(place, { place = it.take(200) }, label = { Text("Место (если не адрес филиала)") }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun MoveChildDialog(d: OrgData, child: Child, onDismiss: () -> Unit, onMove: suspend (Group) -> Unit) {
    var target by remember { mutableStateOf<Group?>(null) }
    ActionDialog("Перевести: ${child.fio}", "Перевести", onDismiss, {
        onMove(target ?: error("Выберите группу"))
    }) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Группы, сгруппированные по филиалам.
            d.branches.forEach { b ->
                val groups = d.groups.filter { it.branchId == b.id && it.id != child.groupId }
                if (groups.isEmpty()) return@forEach
                Text(d.branchTitle(b.id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                groups.forEach { g ->
                    FilterChip(selected = target?.id == g.id, onClick = { target = g }, label = { Text("${g.name} (${d.kids(g.id).size})") })
                }
            }
        }
    }
}

@Composable
private fun AddChildDialog(vm: AppViewModel, d: OrgData, group: Group, onDismiss: () -> Unit, onDone: suspend (Child?) -> Unit) {
    var newChild by remember { mutableStateOf(d.kids(null).isEmpty()) }
    var picked by remember { mutableStateOf<Child?>(null) }
    var search by remember { mutableStateOf("") }
    var fio by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf<LocalDate?>(null) }
    var gender by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var parentFio by remember { mutableStateOf("") }

    ActionDialog("Добавить в «${group.name}»", if (newChild) "Добавить" else "Перевести сюда", onDismiss, {
        if (newChild) {
            if (fio.isBlank()) error("Укажите ФИО ребёнка")
            onDone(vm.api.createChild(fio.trim(), dob?.toString(), gender, phone.trim(), parentFio.trim(), group.id))
        } else {
            val c = picked ?: error("Выберите ребёнка")
            vm.api.moveChild(c.id, group.id)
            onDone(null)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !newChild, onClick = { newChild = false }, label = { Text("Уже в базе") })
            FilterChip(selected = newChild, onClick = { newChild = true }, label = { Text("Новый ребёнок") })
        }
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (newChild) {
                OutlinedTextField(fio, { fio = it.take(120) }, label = { Text("ФИО ребёнка *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DateField("Дата рождения", dob, { dob = it }, maxDate = Dates.today(), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Мужской", "Женский").forEach { FilterChip(selected = gender == it, onClick = { gender = it }, label = { Text(it) }) }
                }
                OutlinedTextField(parentFio, { parentFio = it.take(120) }, label = { Text("ФИО родителя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    phone, { phone = it.take(25) }, label = { Text("Телефон родителя") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(search, { search = it }, label = { Text("Поиск по ФИО или телефону") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                // Сначала дети без группы, потом из других групп.
                val candidates = d.children
                    .filter { it.groupId != group.id }
                    .filter { search.isBlank() || it.fio.contains(search, true) || it.phone.contains(search) || it.parentFio.contains(search, true) }
                    .sortedWith(compareBy({ it.groupId.isNotBlank() }, { it.fio }))
                    .take(50)
                if (candidates.isEmpty()) Text("Никого не нашлось.")
                candidates.forEach { c ->
                    val from = d.groups.find { it.id == c.groupId }?.name ?: "без группы"
                    FilterChip(selected = picked?.id == c.id, onClick = { picked = c }, label = { Text("${c.fio} · $from") }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ParentAccountDialog(vm: AppViewModel, child: Child, onDismiss: () -> Unit, onDone: () -> Unit) {
    var username by remember { mutableStateOf(suggestUsername(child.parentFio.ifBlank { child.fio })) }
    var password by remember { mutableStateOf(suggestPassword()) }
    var result by remember { mutableStateOf<ParentAccountResult?>(null) }
    val r = result
    if (r != null) {
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text("Аккаунт создан") },
            text = {
                Column {
                    Text("Передайте родителю данные для входа (показываются один раз):")
                    InfoRow("Логин", r.username)
                    InfoRow("Пароль", r.password)
                }
            },
            confirmButton = { TextButton(onClick = onDone) { Text("Готово") } },
        )
        return
    }
    ActionDialog("Аккаунт родителя", "Создать", onDismiss, {
        result = vm.api.createParentAccount(child.id, username.trim(), password)
    }) {
        Text("Для ребёнка «${child.fio}». Родитель сможет войти в приложение и на сайт.")
        OutlinedTextField(username, { username = it.take(50) }, label = { Text("Логин") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it.take(128) }, label = { Text("Пароль") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}
