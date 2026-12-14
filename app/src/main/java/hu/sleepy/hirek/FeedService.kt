package hu.sleepy.hirek

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Előtér-szolgáltatás az új hírek értesítéseihez. Amíg legalább egy csatornánál be van kapcsolva
 * az értesítés, fut, és egy állandó értesítés jelzi. Az ellenőrzések időzítését az AlarmManager
 * (setAndAllowWhileIdle) végzi, így Doze módban is felébred; az ellenőrzés idejére rövid wake lockot tart.
 */
class FeedService : Service() {

    companion object {
        const val ACTION_START = "hu.sleepy.hirek.START"
        const val ACTION_CHECK = "hu.sleepy.hirek.CHECK"
        private const val NOTIF_ID = 1001

        private fun alarmIntent(ctx: Context, flags: Int): PendingIntent? =
            PendingIntent.getForegroundService(
                ctx, 1,
                Intent(ctx, FeedService::class.java).setAction(ACTION_CHECK),
                flags or PendingIntent.FLAG_IMMUTABLE
            )

        fun cancelAlarm(ctx: Context) {
            alarmIntent(ctx, PendingIntent.FLAG_NO_CREATE)?.let {
                ctx.getSystemService(AlarmManager::class.java).cancel(it)
                it.cancel()
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = SourceStore(this)
        val enabled = store.load().count { it.notify }
        Notify.ensureChannel(this)

        // Az előtér-szolgáltatásnak azonnal értesítést kell mutatnia, akkor is, ha mindjárt leállunk.
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(enabled, store),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST
        )

        if (enabled == 0) {
            cancelAlarm(this)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_CHECK) runCheck() else scheduleNext(store.loadInterval())
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun runCheck() {
        if (!running.compareAndSet(false, true)) return
        val wl = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hirek:check")
        wl.acquire(2 * 60_000L)
        val ctx = applicationContext
        scope.launch {
            try {
                FeedChecker.run(ctx)
            } catch (_: Exception) {
                // egy hibás kör ne állítsa le a figyelést
            } finally {
                if (wl.isHeld) wl.release()
                running.set(false)
                scheduleNext(SourceStore(ctx).loadInterval())
            }
        }
    }

    private fun scheduleNext(minutes: Int) {
        val pi = alarmIntent(this, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + minutes * 60_000L,
            pi
        )
    }

    private fun buildNotification(enabled: Int, store: SourceStore): Notification {
        val q = store.loadQuiet()
        val text = buildString {
            append("$enabled csatorna figyelve, ${store.loadInterval()} percenként")
            if (q.enabled) append(" · Ne zavarj: ${QuietHours.fmt(q.startMin)}–${QuietHours.fmt(q.endMin)}")
        }
        val b = Notification.Builder(this, Notify.SERVICE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("RSS Hírek")
            .setContentText(text)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            b.setContentIntent(
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        }
        return b.build()
    }
}

/** Újraindítás után elindítja a figyelést, ha van értesítésre jelölt forrás. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (SourceStore(context).load().any { it.notify }) Notify.sync(context, true)
    }
}
