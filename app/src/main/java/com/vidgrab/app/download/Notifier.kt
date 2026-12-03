package com.vidgrab.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.vidgrab.app.R
import com.vidgrab.app.ui.MainActivity
import com.vidgrab.app.util.Fmt

object Notifier {
    private const val CH_ACTIVE = "active"
    private const val CH_DONE = "done"
    const val FOREGROUND_ID = 7

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ACTIVE, "Active downloads", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openDownloads(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_DOWNLOADS)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, name: String): PendingIntent = PendingIntent.getBroadcast(
        context, name.hashCode(),
        Intent(context, DownloadActions::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun active(context: Context, active: List<DownloadTask>): Notification {
        val running = active.filter { it.status == TaskStatus.RUNNING }
        val queued = active.count { it.status == TaskStatus.QUEUED }
        val first = running.firstOrNull()
        val title = when {
            running.size == 1 && first != null -> first.title
            running.size > 1 -> "Downloading ${running.size} items"
            else -> "Preparing download…"
        }
        val amount = first?.takeIf { it.downloaded > 0 }?.let { t ->
            if (t.total > 0) "${Fmt.bytes(t.downloaded)} of ${Fmt.bytes(t.total)}" else Fmt.bytes(t.downloaded)
        }
        val text = listOfNotNull(
            amount ?: first?.stage?.takeIf { it.isNotBlank() },
            first?.speed?.takeIf { it > 0 }?.let { Fmt.bytes(it) + "/s" },
            if (queued > 0) "$queued queued" else null,
        ).joinToString(" · ")
        val p = first?.progress ?: -1f
        return NotificationCompat.Builder(context, CH_ACTIVE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openDownloads(context))
            .setProgress(100, (p * 100).toInt().coerceIn(0, 100), p < 0)
            .addAction(0, if (active.size > 1) "Pause all" else "Pause", action(context, DownloadActions.PAUSE_ALL))
            .addAction(0, if (active.size > 1) "Cancel all" else "Cancel", action(context, DownloadActions.CANCEL_ALL))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun finished(context: Context, task: DownloadTask) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val ok = task.status == TaskStatus.DONE
        val file = task.files.firstOrNull()
        val tap = if (ok && file != null) PendingIntent.getActivity(
            context, task.id.hashCode(),
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(file.uri), file.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        ) else openDownloads(context)
        val n = NotificationCompat.Builder(context, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(if (ok) "Downloaded • ${task.option.label}" else "Download failed")
            .setContentText(task.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (ok) task.title else "${task.title}\n${task.error.orEmpty()}"))
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        try {
            nm.notify(task.id.hashCode(), n)
        } catch (_: SecurityException) {
        }
    }
}
