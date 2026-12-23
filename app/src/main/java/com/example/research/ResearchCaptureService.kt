package com.example.research

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.service.quicksettings.TileService
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LedgerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CaptureSource
import com.example.data.storage.ScreenshotVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

private const val TAG = "ResearchCaptureService"
private const val NOTIFICATION_ID = 1001

class ResearchCaptureService : Service() {

    companion object {
        const val ACTION_START = "com.example.research.ACTION_START"
        const val ACTION_CAPTURE = "com.example.research.ACTION_CAPTURE"
        const val ACTION_STOP = "com.example.research.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ResearchCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ResearchCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system")
            stopResearchAndCleanup()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CaptureQueueProcessor.ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(buildNotification(getString(R.string.notif_research_body_default)))
                initMediaProjection(resultCode, resultData)
            }

            ACTION_CAPTURE -> {
                captureSingleFrame()
            }

            ACTION_STOP -> {
                stopResearchAndCleanup()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initMediaProjection(resultCode: Int, resultData: Intent) {
        try {
            val mgr = getSystemService(MediaProjectionManager::class.java)
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
            val projection = mgr.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                ResearchSessionState.setStatusText("Izin tangkap layar tidak tersedia. Coba nyalakan ulang.")
                stopResearchAndCleanup()
                return
            }
            projection.registerCallback(projectionCallback, mainHandler)
            mediaProjection = projection
            ResearchSessionState.setActive(true)
            refreshQuickSettingsTile()
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memulai MediaProjection", e)
            ResearchSessionState.setStatusText("Gagal memulai Mode Riset: ${e.localizedMessage}")
            stopResearchAndCleanup()
        }
    }

    private fun captureSingleFrame() {
        val projection = mediaProjection
        if (projection == null) {
            ResearchSessionState.setStatusText("Sesi Mode Riset tidak aktif. Silakan nyalakan kembali.")
            stopResearchAndCleanup()
            return
        }
        if (ResearchSessionState.state.value.isCapturing) return

        ResearchSessionState.setCapturing(true, "Menangkap layar...")
        updateNotification("Menangkap layar ke brankas privat...")

        serviceScope.launch {
            try {
                // Beri jeda singkat agar panel notifikasi sempat menutup saat user menekan tombol di notifikasi
                delay(420L)

                val displayManager = getSystemService(DisplayManager::class.java)
                val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                display?.getRealMetrics(metrics)
                val width = metrics.widthPixels.coerceAtLeast(720)
                val height = metrics.heightPixels.coerceAtLeast(1280)
                val density = metrics.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_DEFAULT)

                val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                imageReader = reader
                virtualDisplay = projection.createVirtualDisplay(
                    "BukuHargaCapture",
                    width,
                    height,
                    density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface,
                    null,
                    mainHandler
                )

                var capturedBitmap: Bitmap? = null
                repeat(12) {
                    delay(120L)
                    val image = reader.acquireLatestImage()
                    if (image != null) {
                        try {
                            val plane = image.planes[0]
                            val buffer: ByteBuffer = plane.buffer
                            val pixelStride = plane.pixelStride
                            val rowStride = plane.rowStride
                            val rowPadding = rowStride - pixelStride * width
                            val paddedBitmap = Bitmap.createBitmap(
                                width + rowPadding / pixelStride,
                                height,
                                Bitmap.Config.ARGB_8888
                            )
                            paddedBitmap.copyPixelsFromBuffer(buffer)
                            capturedBitmap = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                            if (paddedBitmap !== capturedBitmap) {
                                paddedBitmap.recycle()
                            }
                        } finally {
                            image.close()
                        }
                        return@repeat
                    }
                }

                releaseVirtualDisplay()

                val bitmap = capturedBitmap
                if (bitmap == null) {
                    ResearchSessionState.setCapturing(false, "Gagal mengambil frame layar. Coba tekan Tangkap lagi.")
                    updateNotification("Gagal mengambil layar. Coba ketuk ulang.")
                    return@launch
                }

                val savedPath = ScreenshotVault.saveBitmap(this@ResearchCaptureService, bitmap)
                bitmap.recycle()

                val ctx = ResearchSessionState.state.value.activeContext
                val repo = LedgerRepository(AppDatabase.getInstance(this@ResearchCaptureService).ledgerDao())
                repo.enqueuePendingCapture(
                    localPath = savedPath,
                    source = CaptureSource.RESEARCH_CAPTURE,
                    lockedModelId = ctx?.modelId,
                    lockedVariantId = ctx?.variantId,
                    lockedConditionId = ctx?.conditionId,
                    lockedContextLabel = ctx?.displayLabel?.takeIf { it.isNotBlank() }
                )
                ResearchSessionState.incrementCaptured()
                ResearchSessionState.setCapturing(false, "Tersimpan! Menganalisis di latar belakang...")
                val contextInfo = ctx?.displayLabel?.takeIf { it.isNotBlank() }?.let { " • Konteks: $it" } ?: ""
                updateNotification("Tangkapan #${ResearchSessionState.state.value.totalCapturedInSession} sedang dianalisis AI$contextInfo")
                CaptureQueueProcessor.triggerProcessing(this@ResearchCaptureService)
            } catch (e: Exception) {
                Log.e(TAG, "Error saat menangkap layar", e)
                releaseVirtualDisplay()
                ResearchSessionState.setCapturing(false, "Gagal menangkap layar: ${e.localizedMessage}")
                updateNotification("Terjadi kendala saat menangkap layar.")
            }
        }
    }

    private fun releaseVirtualDisplay() {
        try {
            virtualDisplay?.release()
            virtualDisplay = null
            imageReader?.close()
            imageReader = null
        } catch (_: Exception) {
        }
    }

    private fun stopResearchAndCleanup() {
        releaseVirtualDisplay()
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        ResearchSessionState.setActive(false)
        refreshQuickSettingsTile()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun refreshQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                TileService.requestListeningState(
                    this,
                    ComponentName(this, ResearchTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun buildNotification(bodyText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val captureIntent = Intent(this, ResearchCaptureService::class.java).apply {
            action = ACTION_CAPTURE
        }
        val capturePending = PendingIntent.getService(
            this,
            101,
            captureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ResearchCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_RESEARCH_ID)
            .setSmallIcon(R.drawable.ic_tile_research)
            .setContentTitle(getString(R.string.notif_research_title))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notif_action_capture), capturePending)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .build()
    }

    private fun updateNotification(bodyText: String) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification(bodyText))
    }

    override fun onDestroy() {
        releaseVirtualDisplay()
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        ResearchSessionState.setActive(false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
