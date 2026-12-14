package com.ai1.models

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ModelSpec(
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val fileName: String
)

val MODEL = ModelSpec(
    url = "https://github.com/sumant4113/ai-model-host/releases/download/v1.0/gemma3-1b-it-int4.litertlm",
    sha256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be",
    sizeBytes = 584_417_280L,
    fileName = "gemma3-1b-it-int4.litertlm"
)

fun modelFile(context: Context): File = File(context.noBackupFilesDir, MODEL.fileName)

const val WORK = "model-download"

class ModelDownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val target = modelFile(applicationContext)
        if (target.exists()) return Result.success()

        val parent = target.parentFile ?: return Result.failure(
            workDataOf("error" to "Storage directory unavailable.")
        )
        val part = File(parent, target.name + ".part")
        val needed = (MODEL.sizeBytes - part.length()).coerceAtLeast(0L) + 100_000_000L
        if (parent.usableSpace < needed) {
            return Result.failure(
                workDataOf("error" to "Not enough space: free ${needed / 1_000_000} MB")
            )
        }

        setForeground(foregroundInfo(part.length()))
        return try {
            download(part)
            setProgress(workDataOf("stage" to "checking"))
            if (!sha256(part).equals(MODEL.sha256, ignoreCase = true)) {
                part.delete()
                return Result.failure(workDataOf("error" to "The file was damaged. Try again."))
            }
            if (!part.renameTo(target)) throw IOException("Rename failed")
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount < 5) Result.retry()
            else Result.failure(workDataOf("error" to "Network problem: ${e.message}"))
        }
    }

    private suspend fun download(part: File) = withContext(Dispatchers.IO) {
        val have = part.length()
        if (have >= MODEL.sizeBytes) return@withContext

        val conn = (URL(MODEL.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        try {
            val append = when (conn.responseCode) {
                206 -> true
                200 -> false
                else -> throw IOException("HTTP ${conn.responseCode}")
            }
            var done = if (append) have else 0L
            var reported = done
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (done - reported >= 4_000_000) {
                            reported = done
                            setProgress(workDataOf("done" to done))
                            setForeground(foregroundInfo(done))
                        }
                    }
                }
            }
            if (done != MODEL.sizeBytes) {
                throw IOException("Got $done of ${MODEL.sizeBytes} bytes")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun foregroundInfo(done: Long): ForegroundInfo {
        val ctx = applicationContext
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("model", "Model download", NotificationManager.IMPORTANCE_LOW)
        )
        val pct = ((done * 100) / MODEL.sizeBytes.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        val notification = NotificationCompat.Builder(ctx, "model")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading the AI model")
            .setContentText("${done / 1_000_000} of ${MODEL.sizeBytes / 1_000_000} MB")
            .setProgress(100, pct, false)
            .setOngoing(true)
            .addAction(0, "Cancel", WorkManager.getInstance(ctx).createCancelPendingIntent(id))
            .build()

        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(42, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(42, notification)
        }
    }
}

suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}

fun startModelDownload(context: Context, wifiOnly: Boolean, replace: Boolean = false) {
    val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
        )
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        .build()

    WorkManager.getInstance(context).enqueueUniqueWork(
        WORK,
        if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
        request
    )
}

sealed interface ModelState {
    data object NotDownloaded : ModelState
    data object Waiting : ModelState
    data class Downloading(val doneMb: Long, val totalMb: Long) : ModelState
    data object Checking : ModelState
    data object Ready : ModelState
    data class Failed(val reason: String) : ModelState
}

fun modelState(context: Context): Flow<ModelState> =
    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK).map { infos ->
        val info = infos.firstOrNull()
        when {
            modelFile(context).exists() -> ModelState.Ready
            info == null -> ModelState.NotDownloaded
            info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                ModelState.Waiting
            info.state == WorkInfo.State.RUNNING ->
                if (info.progress.getString("stage") == "checking") ModelState.Checking
                else ModelState.Downloading(
                    doneMb = info.progress.getLong("done", 0) / 1_000_000,
                    totalMb = MODEL.sizeBytes / 1_000_000
                )
            info.state == WorkInfo.State.FAILED ->
                ModelState.Failed(info.outputData.getString("error") ?: "Unknown error")
            else -> ModelState.NotDownloaded
        }
    }