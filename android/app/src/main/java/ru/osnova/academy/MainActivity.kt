package ru.osnova.academy

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.osnova.academy.ui.screens.AuthFlow
import ru.osnova.academy.ui.screens.MainScreen
import ru.osnova.academy.ui.theme.OsnovaTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Верхняя панель везде тёмная — значки статус-бара делаем светлыми.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            OsnovaTheme {
                val user = vm.user
                when {
                    vm.updateRequired -> UpdateRequiredScreen()
                    user == null -> AuthFlow(vm)
                    else -> MainScreen(vm, user)
                }
            }
        }
    }
}

@Composable
private fun UpdateRequiredScreen() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(96.dp))
        Text("Нужно обновить приложение", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Эта версия больше не поддерживается. Установите обновление из RuStore.", textAlign = TextAlign.Center)
        Button(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.STORE_URL)))
        }) { Text("Открыть RuStore") }
    }
}
