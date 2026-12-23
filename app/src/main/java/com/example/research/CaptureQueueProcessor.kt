package com.example.research

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.ScreenshotAiAnalyzer
import com.example.data.LedgerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CaptureStatus
import com.example.data.storage.ScreenshotVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "CaptureQueueProcessor"
const val CHANNEL_RESEARCH_ID = "bukuharga_research_channel"
const val CHANNEL_REVIEW_ID = "bukuharga_review_channel"
const val EXTRA_OPEN_TAB = "extra_open_tab"
const val TAB_KEY_REVIEW = "review"
const val EXTRA_START_RESEARCH_FROM_TILE = "extra_start_research_from_tile"

object CaptureQueueProcessor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val analyzer = ScreenshotAiAnalyzer()
    private var activeJob: Job? = null

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val researchChannel = NotificationChannel(
                CHANNEL_RESEARCH_ID,
                context.getString(R.string.notif_channel_research_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_research_desc)
                setShowBadge(false)
            }
            val reviewChannel = NotificationChannel(
                CHANNEL_REVIEW_ID,
                context.getString(R.string.notif_channel_review_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_review_desc)
            }
            manager.createNotificationChannel(researchChannel)
            manager.createNotificationChannel(reviewChannel)
        }
    }

    fun triggerProcessing(context: Context) {
        val appContext = context.applicationContext
        ensureNotificationChannels(appContext)
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            mutex.withLock {
                val repository = LedgerRepository(AppDatabase.getInstance(appContext).ledgerDao())
                while (true) {
                    val next = repository.getNextQueuedCapture() ?: break
                    processSingle(appContext, repository, next.id)
                }
            }
        }
    }

    suspend fun retrySingle(context: Context, captureId: Long) {
        val appContext = context.applicationContext
        val repository = LedgerRepository(AppDatabase.getInstance(appContext).ledgerDao())
        val existing = repository.getPendingCapture(captureId) ?: return
        repository.updatePendingCapture(
            existing.copy(
                status = CaptureStatus.QUEUED,
                errorMessage = null
            )
        )
        triggerProcessing(appContext)
    }

    private suspend fun processSingle(
        context: Context,
        repository: LedgerRepository,
        captureId: Long
    ) {
        val item = repository.getPendingCapture(captureId) ?: return
        repository.updatePendingCapture(
            item.copy(status = CaptureStatus.ANALYZING, errorMessage = null)
        )
        ResearchSessionState.setStatusText("Menganalisis screenshot dengan AI...")

        val bitmap = ScreenshotVault.loadBitmapForAi(item.localPath, maxDim = 1280)
        if (bitmap == null) {
            repository.updatePendingCapture(
                item.copy(
                    status = CaptureStatus.FAILED,
                    errorMessage = "File screenshot tidak dapat dibuka."
                )
            )
            return
        }

        try {
            val analysis = analyzer.analyzeScreenshot(
                bitmap = bitmap,
                lockedContextLabel = item.lockedContextLabel
            )
            if (analysis.postUnit.isPostVisible && analysis.postUnit.modelName.isNotBlank()) {
                ResearchSessionState.updateAutoDetectedContext(
                    brand = analysis.postUnit.brand,
                    modelName = analysis.postUnit.modelName,
                    storageVariant = analysis.postUnit.storageVariant
                )
            }
            repository.updatePendingCapture(
                item.copy(
                    status = CaptureStatus.READY,
                    aiResultJson = analysis.toJsonString(),
                    errorMessage = null,
                    analyzedAt = System.currentTimeMillis()
                )
            )

            val modelHint = when {
                analysis.postUnit.isPostVisible && analysis.postUnit.modelName.isNotBlank() ->
                    listOf(analysis.postUnit.brand, analysis.postUnit.modelName).filter { it.isNotBlank() }.joinToString(" ")
                !item.lockedContextLabel.isNullOrBlank() -> item.lockedContextLabel
                else -> "Screenshot"
            }
            val title = "Siap ditinjau: $modelHint"
            val body = "${analysis.sellerPrices.size} harga seller • ${analysis.relevantOffers.size} tawaran • ${analysis.ignoredComments.size} disaring"
            ResearchSessionState.setStatusText(body)
            showReviewReadyNotification(context, item.id.toInt(), title, body)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Analisis AI timeout untuk capture $captureId", e)
            val msg = "Waktu analisis AI habis. Periksa koneksi lalu coba lagi."
            repository.updatePendingCapture(
                item.copy(status = CaptureStatus.FAILED, errorMessage = msg)
            )
            ResearchSessionState.setStatusText(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Analisis AI gagal untuk capture $captureId", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Gagal menganalisis screenshot dengan AI."
            repository.updatePendingCapture(
                item.copy(status = CaptureStatus.FAILED, errorMessage = msg)
            )
            ResearchSessionState.setStatusText(msg)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun showReviewReadyNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String
    ) {
        try {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, TAB_KEY_REVIEW)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                2000 + notifId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_REVIEW_ID)
                .setSmallIcon(R.drawable.ic_tile_research)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notify(3000 + notifId, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Izin notifikasi belum diberikan", e)
        }
    }
}
