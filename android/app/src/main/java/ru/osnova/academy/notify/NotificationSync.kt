package ru.osnova.academy.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.osnova.academy.MainActivity
import ru.osnova.academy.R
import ru.osnova.academy.data.Api
import ru.osnova.academy.data.AppNotification
import ru.osnova.academy.data.SessionStore
import java.util.concurrent.TimeUnit

/**
 * Уведомления без сторонних push-сервисов: приложение само спрашивает у
 * сервера «что нового?» (GET /api/notifications?after=…) и показывает
 * системные уведомления.
 *
 * - В фоне — через WorkManager раз в 15 минут (чаще Android не разрешает;
 *   в режиме глубокого сна телефона проверка может откладываться).
 * - Пока приложение открыто — каждые 30 секунд (см. MainScreen).
 */
object NotificationSync {
    private const val CHANNEL_ID = "trainings"
    private const val WORK_NAME = "notification-sync"
    private const val PREFS = "notifications"
    private const val MAX_SHOWN = 5

    private val mutex = Mutex()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<Worker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** При выходе из аккаунта: больше не проверяем и забываем, что уже показали. */
    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        NotificationManagerCompat.from(context).cancelAll()
        // Офлайн-кэш и неотправленные отметки принадлежат вышедшему пользователю.
        java.io.File(context.cacheDir, "api-cache").deleteRecursively()
        ru.osnova.academy.data.PendingAttendance.clear(context)
    }

    /** Забрать новые уведомления с сервера и показать их. */
    suspend fun sync(context: Context, api: Api, userId: String) = mutex.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "last_$userId"
        val last = prefs.getLong(key, -1)
        if (last < 0) {
            // Первый запуск после входа: старые уведомления не показываем
            // всплывашками, только запоминаем, с какого места начинать.
            prefs.edit().putLong(key, api.notifications().lastId).apply()
            return@withLock
        }
        val fresh = api.notifications(after = last)
        if (fresh.items.isEmpty()) return@withLock
        show(context, fresh.items)
        prefs.edit().putLong(key, fresh.items.maxOf { it.id }).apply()
    }

    private fun show(context: Context, items: List<AppNotification>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val manager = NotificationManagerCompat.from(context)
        // Если накопилось много (телефон долго был без сети) — показываем
        // последние несколько, остальные доступны в списке в приложении.
        items.takeLast(MAX_SHOWN).forEach { n ->
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFFE9130E.toInt())
                .setContentTitle(n.title)
                .setContentText(n.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            try {
                manager.notify(n.id.toInt(), notification)
            } catch (e: SecurityException) {
                // разрешение отозвали прямо сейчас — просто не показываем
            }
        }
    }

    private fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Тренировки", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Отметки на занятиях, отмены и переносы тренировок"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Фоновая проверка. Работает, даже если приложение закрыто. */
    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            ru.osnova.academy.data.ServerConfig.init(applicationContext)
            val store = SessionStore(applicationContext)
            val session = store.load() ?: return Result.success()
            val api = Api(store, applicationContext.cacheDir) { NotificationSync.stop(applicationContext) }
            return try {
                sync(applicationContext, api, session.user.id)
                runCatching { Reminders.check(applicationContext, api, session.user) }
                runCatching { ru.osnova.academy.data.PendingAttendance.flush(applicationContext, api) }
                Result.success()
            } catch (e: Exception) {
                // Нет сети или сервер недоступен — попробуем в следующий раз.
                Result.success()
            }
        }
    }
}
