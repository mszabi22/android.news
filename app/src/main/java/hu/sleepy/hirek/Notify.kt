package hu.sleepy.hirek

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray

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
    const val SERVICE_CHANNEL = "background_check"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Új hírek", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Értesítés a megjelölt hírcsatornák új híreiről"
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(SERVICE_CHANNEL) == null) {
            val ch = NotificationChannel(SERVICE_CHANNEL, "Háttérfigyelés", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Állandó értesítés, amíg az új hírek figyelése aktív"
            nm.createNotificationChannel(ch)
        }
    }

    /**
     * Elindítja (vagy újraütemezi) az előtér-szolgáltatást, ha van értesítésre jelölt forrás,
     * különben leállítja. Csak akkor hívható, ha az app előtérben van (felhasználói művelet).
     */
    fun sync(ctx: Context, anyEnabled: Boolean) {
        val i = Intent(ctx, FeedService::class.java).setAction(FeedService.ACTION_START)
        if (anyEnabled) {
            runCatching { ctx.startForegroundService(i) }
        } else {
            FeedService.cancelAlarm(ctx)
            ctx.stopService(i)
        }
    }
}

/** Egy ellenőrzési kör: lekéri az értesítésre jelölt csatornákat, és értesít az újakról. Blokkoló, IO szálról hívandó. */
object FeedChecker {

    fun run(ctx: Context) {
        val store = SourceStore(ctx)
        // "Ne zavarj": ilyenkor nem ellenőrzünk és nem jelölünk semmit láttnak,
        // így az új hírekről az időszak vége utáni első ellenőrzéskor jön értesítés
        val nowT = java.time.LocalTime.now()
        if (store.loadQuiet().isActive(nowT.hour * 60 + nowT.minute)) return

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
