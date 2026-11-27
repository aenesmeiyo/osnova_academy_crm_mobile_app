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
import ru.osnova.academy.MainActivity
import ru.osnova.academy.R
import ru.osnova.academy.data.Api
import ru.osnova.academy.data.Dates
import ru.osnova.academy.data.LessonStatus
import ru.osnova.academy.data.Roles
import ru.osnova.academy.data.User
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Напоминания о тренировках — считаются прямо на телефоне по расписанию,
 * сервер для них не нужен:
 *  - вечером накануне (с 18:00 до 22:00): «Завтра тренировка в 18:00»;
 *  - незадолго до начала (за 3 часа и меньше): «Сегодня в 18:00 тренировка».
 * Проверка идёт вместе с проверкой уведомлений (раз в 15 минут в фоне).
 */
object Reminders {
    private const val CHANNEL_ID = "reminders"
    private const val PREFS = "reminders"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SENT = "sent"

    fun isEnabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    suspend fun check(context: Context, api: Api, user: User) {
        if (!isEnabled(context) || user.role == Roles.ADMIN) return
        val today = Dates.today()
        val lessons = api.schedule(Dates.iso(today), Dates.iso(today.plusDays(1)))
        val now = LocalDateTime.now(Dates.zone)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sent = prefs.getStringSet(KEY_SENT, emptySet()).orEmpty()
            // Храним только ключи за последние дни, чтобы набор не рос.
            .filter { it.substringAfterLast('|') >= Dates.iso(today.minusDays(2)) }
            .toMutableSet()

        for (lesson in lessons) {
            if (lesson.status == LessonStatus.CANCELLED) continue
            // Родителю не напоминаем, если он уже предупредил, что никто из его детей не придёт.
            if (user.role == Roles.PARENT && lesson.children.isNotEmpty() && lesson.children.all { it.absent }) continue
            val start = LocalDateTime.of(Dates.parse(lesson.date), LocalTime.parse(lesson.start))
            val minutesLeft = Duration.between(now, start).toMinutes()
            val who = if (user.role == Roles.PARENT) {
                lesson.children.filterNot { it.absent }.joinToString { it.fio.substringBefore(' ').ifBlank { it.fio } }
                    .ifBlank { null }
            } else null
            val place = lesson.place.ifBlank { lesson.branchName }

            val soonKey = "soon|${lesson.id}|${lesson.date}"
            if (minutesLeft in 1..180 && soonKey !in sent) {
                show(context, soonKey.hashCode(), "Сегодня в ${lesson.start} тренировка",
                    listOfNotNull(lesson.groupName, who, place).joinToString(" · "))
                sent += soonKey
                continue
            }
            val eveKey = "eve|${lesson.id}|${lesson.date}"
            if (lesson.date == Dates.iso(today.plusDays(1)) && now.hour in 18..21 && eveKey !in sent) {
                show(context, eveKey.hashCode(), "Завтра в ${lesson.start} тренировка",
                    listOfNotNull(lesson.groupName, who, place).joinToString(" · "))
                sent += eveKey
            }
        }
        prefs.edit().putStringSet(KEY_SENT, sent).apply()
    }

    private fun show(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Напоминания о тренировках", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Вечером накануне и незадолго до начала"
            }
        )
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFE9130E.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (e: SecurityException) {
            // разрешение отозвано — пропускаем
        }
    }
}
