package app.udiya

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** 시작·종료 시각에 알람을 걸어 기록 서비스를 켜고 끈다. 시간이 설정되지 않았으면 아무것도 기록하지 않는다 */
object Scheduler {
    private const val ACTION_TICK = "app.udiya.TICK"

    fun apply(ctx: Context) {
        val c = ctx.applicationContext
        val p = Prefs(c)
        val w = p.window
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 1, Intent(c, TickReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (!p.records || w == null) {
            TrackService.stop(c)
            return
        }
        if (w.contains(LocalTime.now())) {
            if (Perms.location(c) && !TrackService.running) TrackService.start(c)
        } else {
            TrackService.stop(c)
        }
        val next = w.nextBoundary(LocalDateTime.now()) ?: return
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2_000
        if (Perms.exactAlarm(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        SyncWorker.schedule(c)
    }
}

/** 시작·종료 알람, 재부팅, 앱 업데이트, 시간대 변경 때 다시 맞춘다 */
class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.apply(context)
    }
}

object Perms {
    private fun granted(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    fun location(c: Context) = granted(c, Manifest.permission.ACCESS_FINE_LOCATION) || granted(c, Manifest.permission.ACCESS_COARSE_LOCATION)
    fun preciseLocation(c: Context) = granted(c, Manifest.permission.ACCESS_FINE_LOCATION)
    fun background(c: Context) = granted(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    fun notifications(c: Context) = Build.VERSION.SDK_INT < 33 || granted(c, Manifest.permission.POST_NOTIFICATIONS)
    fun batteryExempt(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    fun exactAlarm(c: Context) = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
