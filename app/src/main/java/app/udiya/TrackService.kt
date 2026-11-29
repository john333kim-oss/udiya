package app.udiya

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.udiya.core.Fix
import app.udiya.core.TimeWindow
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.time.LocalTime
import java.util.Date
import java.util.Locale

/**
 * 기록 시간 동안만 도는 위치 기록 서비스. 아이가 알 수 있게 상시 알림을 띄운다.
 * 5분마다 위치를 폰에 저장하고, 인터넷이 되면 바로 시트에 올린다(안 되면 쌓아 두었다가 나중에).
 */
class TrackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveLock = Mutex()
    private lateinit var client: FusedLocationProviderClient
    private var updating = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::onFix)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val p = Prefs(this)
        val w = p.window
        // startForegroundService로 불렸으면 먼저 알림을 띄워야 한다(안 그러면 시스템이 앱을 종료)
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, notification(w, null), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!p.records || w == null || !w.contains(LocalTime.now())) {
            stopNow()
            return START_NOT_STICKY
        }
        running = true
        if (!updating) startUpdates()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startUpdates() {
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS)
            .setMinUpdateIntervalMillis(INTERVAL_MS - 30_000)
            .setMaxUpdateDelayMillis(0)
            .build()
        try {
            client.requestLocationUpdates(req, callback, Looper.getMainLooper())
            updating = true
            // 시작하자마자 한 번 기록
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { it?.let(::onFix) }
        } catch (e: SecurityException) {
            stopNow()
        }
    }

    private fun onFix(loc: Location) {
        val p = Prefs(this)
        val w = p.window
        if (!p.records || w == null || !w.contains(LocalTime.now())) {
            stopNow()
            Scheduler.apply(this)
            return
        }
        val ts = System.currentTimeMillis() / 1000 * 1000
        scope.launch {
            val saved = saveLock.withLock {
                val store = PointStore.get(this@TrackService)
                val last = store.last()
                if (last != null && ts - last.ts < MIN_GAP_MS) return@withLock false
                store.insert(Fix(ts, loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else 0f), uploaded = false)
            }
            if (!saved) return@launch
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(w, ts))
            if (SheetSync.uploadPending(applicationContext).isFailure) SyncWorker.uploadWhenOnline(applicationContext)
        }
    }

    private fun stopNow() {
        if (updating) runCatching { client.removeLocationUpdates(callback) }
        updating = false
        running = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (updating) runCatching { client.removeLocationUpdates(callback) }
        updating = false
        running = false
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(w: TimeWindow?, lastTs: Long?): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "위치 기록 중 표시", NotificationManager.IMPORTANCE_LOW).apply {
                description = "위치를 기록하는 동안 항상 표시됩니다"
                setShowBadge(false)
            })
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val until = w?.let { "${TimeWindow.fmt(it.endMin)}까지" } ?: ""
        val last = lastTs?.let { " · 마지막 " + SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(it)) } ?: ""
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setContentTitle("어디야: 위치 기록 중")
            .setContentText("5분마다 위치를 저장합니다 $until$last".trim())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val INTERVAL_MS = 5 * 60_000L
        private const val MIN_GAP_MS = 4 * 60_000L
        private const val NOTIF_ID = 7
        private const val CHANNEL = "tracking"
        @Volatile var running = false
            private set

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TrackService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, TrackService::class.java)) }
        }
    }
}
