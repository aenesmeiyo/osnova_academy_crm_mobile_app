package ru.osnova.academy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.osnova.academy.AppViewModel
import ru.osnova.academy.data.Dates
import ru.osnova.academy.ui.components.EmptyBox
import ru.osnova.academy.ui.components.LoadableContent
import ru.osnova.academy.ui.components.Panel
import ru.osnova.academy.ui.components.rememberLoadable
import ru.osnova.academy.ui.theme.Brand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val data = rememberLoadable { vm.api.notifications().items }
    ScreenScaffold(title = "Уведомления", onBack = onBack) { padding ->
        PullToRefreshBox(isRefreshing = data.loading && data.value != null, onRefresh = data.reload, modifier = Modifier.padding(padding)) {
            LoadableContent(data) { items ->
                if (items.isEmpty()) {
                    EmptyBox("Здесь появятся отметки на занятиях, отмены и переносы тренировок.")
                    return@LoadableContent
                }
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items, key = { it.id }) { n ->
                        val (icon, tint) = when {
                            n.kind == "attendance_present" -> Icons.Filled.CheckCircle to Brand.OkText
                            n.kind == "attendance_absent" -> Icons.Filled.PersonOff to Brand.BadText
                            n.kind == "absence" -> (if (n.title.contains("всё-таки")) Icons.Filled.EventAvailable else Icons.Filled.PersonOff) to Brand.WarnText
                            n.kind == "payment" -> Icons.Filled.Payments to Brand.WarnText
                            n.kind == "application" -> Icons.Filled.Inbox to Brand.InfoText
                            n.kind == "announcement" -> Icons.Filled.Campaign to Brand.InfoText
                            n.title.contains("отмен", ignoreCase = true) -> Icons.Filled.EventBusy to Brand.BadText
                            else -> Icons.Filled.Info to Brand.InfoText
                        }
                        Panel {
                            Row {
                                Icon(icon, contentDescription = null, tint = tint)
                                Spacer(Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(n.title, fontWeight = FontWeight.SemiBold)
                                    if (n.body.isNotBlank()) Text(n.body, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        Dates.dateTime(n.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
