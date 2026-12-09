package hu.sleepy.hirek

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/** Forrásonként a már látott hírek hivatkozásai, hogy csak az újakról kapjunk értesítést. */
class SeenStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("seen", Context.MODE_PRIVATE)

    fun get(id: String): Set<String>? {
        val raw = prefs.getString(id, null) ?: return null
        return runCatching {
            val a = JSONArray(raw)
            val s = LinkedHashSet<String>()
            for (i in 0 until a.length()) s.add(a.getString(i))
            s as Set<String>
        }.getOrNull()
    }

    fun put(id: String, links: Collection<String>) {
        prefs.edit().putString(id, JSONArray(links.take(500)).toString()).apply()
    }

    fun merge(id: String, links: Collection<String>) {
        val all = LinkedHashSet<String>(links)
        all.addAll(get(id) ?: emptySet())
        put(id, all.toList())
    }

    fun remove(id: String) { prefs.edit().remove(id).apply() }
}

object Notify {
    const val CHANNEL = "new_articles"
    private const val WORK = "feed_check"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Új hírek", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Értesítés a megjelölt hírcsatornák új híreiről"
            nm.createNotificationChannel(ch)
        }
    }

    /**
     * Időszakos ellenőrzés (WorkManager). Ha egy forrásnál sincs értesítés, leáll.
     * replace = true: az új gyakoriság azonnal érvénybe lép, false: a futó ütemezés marad.
     */
    fun reschedule(ctx: Context, anyEnabled: Boolean, minutes: Int, replace: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!anyEnabled) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<FeedCheckWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }
}

class FeedCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val store = SourceStore(ctx)
        val seen = SeenStore(ctx)
        val hidden = store.loadHidden()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Notify.ensureChannel(ctx)
        val cutoff = System.currentTimeMillis() - 24L * 3600_000L

        for (s in store.load().filter { it.notify }) {
            val arts = runCatching { Feeds.load(s) }.getOrNull() ?: continue
            val old = seen.get(s.id)
            // old == null: első futás ennél a forrásnál -> csak alapállapot, nem értesítünk a régiekről
            if (old != null && nm.areNotificationsEnabled()) {
                val fresh = arts
                    .filter { it.link !in old && it.link !in hidden && (it.date == 0L || it.date >= cutoff) }
                    .sortedByDescending { it.date }
                post(ctx, nm, s, fresh)
            }
            seen.merge(s.id, arts.map { it.link })
        }
        Result.success()
    }

    private fun pi(ctx: Context, code: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(ctx, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun post(ctx: Context, nm: NotificationManager, s: Source, fresh: List<Article>) {
        if (fresh.isEmpty()) return
        if (fresh.size <= 3) {
            for (a in fresh) {
                val open = Intent(Intent.ACTION_VIEW, Uri.parse(a.link))
                val n = Notification.Builder(ctx, Notify.CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(s.name)
                    .setContentText(a.title)
                    .setStyle(Notification.BigTextStyle().bigText(a.title))
                    .setContentIntent(pi(ctx, a.link.hashCode(), open))
                    .setAutoCancel(true)
                    .build()
                nm.notify(a.link.hashCode(), n)
            }
        } else {
            val style = Notification.InboxStyle()
            fresh.take(5).forEach { style.addLine(it.title) }
            val b = Notification.Builder(ctx, Notify.CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(s.name)
                .setContentText("${fresh.size} új hír")
                .setStyle(style)
                .setAutoCancel(true)
            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let {
                b.setContentIntent(pi(ctx, s.id.hashCode(), it))
            }
            nm.notify(s.id.hashCode(), b.build())
        }
    }
}
