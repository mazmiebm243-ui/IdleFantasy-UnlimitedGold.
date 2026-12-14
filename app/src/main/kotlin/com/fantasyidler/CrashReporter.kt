package com.fantasyidler

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes uncaught startup crashes to private app storage and posts a notification
 * that lets the player share the report without needing ADB or a computer.
 */
internal object CrashReporter {
    private const val CHANNEL_ID = "crash_diagnostics"
    private const val NOTIFICATION_ID = 23501

    fun install(application: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val reportDir = File(application.filesDir, "crash-reports")
                reportDir.mkdirs()
                val reportFile = File(reportDir, "latest-crash.txt")
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                reportFile.writeText(
                    buildString {
                        appendLine("IdleFantasy crash diagnostic")
                        appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ssZ", Locale.US).format(Date())}")
                        appendLine("App: ${application.packageName}")
                        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                        appendLine("Thread: ${thread.name}")
                        appendLine()
                        append(writer.toString())
                    }
                )
                showShareNotification(application, reportFile)
            } catch (_: Throwable) {
                // Never allow diagnostics to replace the original crash.
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun showShareNotification(application: Application, reportFile: File) {
        val manager = application.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Crash diagnostics", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val uri: Uri = FileProvider.getUriForFile(
            application,
            "${application.packageName}.fileprovider",
            reportFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "IdleFantasy crash report")
            putExtra(Intent.EXTRA_TEXT, "Laporan crash IdleFantasy terlampir.")
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newUri(application.contentResolver, "Crash report", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Kirim laporan crash IdleFantasy").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pendingIntent = PendingIntent.getActivity(
            application, NOTIFICATION_ID, chooser,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(application, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Laporan crash IdleFantasy tersedia")
            .setContentText("Ketuk untuk membagikan laporan kepada pengembang.")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
