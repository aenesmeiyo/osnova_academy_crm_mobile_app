package ru.osnova.academy

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.osnova.academy.data.Api
import ru.osnova.academy.data.ServerConfig
import ru.osnova.academy.data.SessionStore
import ru.osnova.academy.data.User
import ru.osnova.academy.notify.NotificationSync

/** Состояние всего приложения: кто вошёл и нужно ли обновиться. */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SessionStore(application).also { ServerConfig.init(application) }

    var user by mutableStateOf(store.load()?.user)
        private set

    var updateRequired by mutableStateOf(false)
        private set

    /** Сообщение на экране входа (например, «Сессия истекла»). */
    var loginNotice by mutableStateOf<String?>(null)

    val api = Api(store, application.cacheDir) {
        // Сервер ответил 401: сессию отозвали (выход на всех устройствах,
        // смена пароля, удаление аккаунта) или она истекла.
        viewModelScope.launch {
            user = null
            loginNotice = "Сессия завершена. Войдите снова."
            NotificationSync.stop(getApplication())
        }
    }

    init {
        viewModelScope.launch {
            runCatching { api.meta() }.onSuccess { updateRequired = it.minAppVersion > BuildConfig.VERSION_CODE }
            // Проверяем, что сохранённая сессия ещё действует, и обновляем ФИО/роль.
            if (user != null) {
                runCatching { api.me() }.onSuccess { fresh -> onLoggedIn(store.load()?.token ?: return@onSuccess, fresh) }
            }
        }
    }

    suspend fun login(username: String, password: String) {
        val result = api.login(username.trim(), password)
        onLoggedIn(result.token, result.user)
        loginNotice = null
    }

    private fun onLoggedIn(token: String, fresh: User) {
        store.save(SessionStore.Session(token, fresh))
        api.setToken(token)
        user = fresh
        NotificationSync.schedule(getApplication())
    }

    fun logout(everywhere: Boolean = false) {
        viewModelScope.launch {
            if (everywhere) runCatching { api.logoutAll() } else api.logout()
            NotificationSync.stop(getApplication())
            api.clearCache()
            store.clear()
            api.setToken(null)
            user = null
        }
    }
}
