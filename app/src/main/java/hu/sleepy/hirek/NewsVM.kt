package hu.sleepy.hirek

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class Period(val label: String) {
    LastHour("Elmúlt 1 óra"), Today("Ma"), Yesterday("Tegnap"),
    Last7("Elmúlt 7 nap"), Last30("Elmúlt 30 nap"), All("Mind"), Custom("Egyéni")
}

class NewsVM(private val app: Application) : AndroidViewModel(app) {
    private val store = SourceStore(app)
    private val seen = SeenStore(app)
    private var job: Job? = null

    var sources by mutableStateOf(store.load()); private set
    var articles by mutableStateOf(listOf<Article>()); private set
    var hidden by mutableStateOf(store.loadHidden()); private set
    var read by mutableStateOf(store.loadRead()); private set
    var interval by mutableStateOf(store.loadInterval()); private set
    var quiet by mutableStateOf(store.loadQuiet()); private set
    var interestIn by mutableStateOf(store.loadTopics("topics_in")); private set     // "Érdekel" témák
    var interestOut by mutableStateOf(store.loadTopics("topics_out")); private set   // "Nem érdekel" témák
    var loading by mutableStateOf(false); private set
    var errors by mutableStateOf(listOf<String>()); private set
    var pending by mutableStateOf(setOf<String>()); private set            // katalógus: éppen keresett oldalak
    var catalogErrors by mutableStateOf(mapOf<String, String>()); private set
    var selected by mutableStateOf(setOf<String>())                         // üres = minden téma
    var query by mutableStateOf("")
    var period by mutableStateOf(Period.LastHour)                            // alapból csak az utolsó egy óra hírei
    var customFrom by mutableStateOf<LocalDate?>(null)
    var customTo by mutableStateOf<LocalDate?>(null)
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
        reschedule(false)
    }

    fun topics(): List<String> =
        sources.map { it.topic }.filter { it.isNotBlank() }.distinct().sorted()

    // ---------- időszak ----------
    private fun bounds(): Pair<Long, Long>? {
        val z = ZoneId.systemDefault()
        val today = LocalDate.now(z)
        fun start(d: LocalDate) = d.atStartOfDay(z).toInstant().toEpochMilli()
        return when (period) {
            Period.LastHour -> (System.currentTimeMillis() - 3_600_000L) to Long.MAX_VALUE
            Period.Today -> start(today) to start(today.plusDays(1))
            Period.Yesterday -> start(today.minusDays(1)) to start(today)
            Period.Last7 -> start(today.minusDays(6)) to start(today.plusDays(1))
            Period.Last30 -> start(today.minusDays(29)) to start(today.plusDays(1))
            Period.All -> null
            Period.Custom -> {
                val f = customFrom
                if (f == null) null else start(f) to start((customTo ?: f).plusDays(1))
            }
        }
    }

    /** A dátum nélküli hírek (date == 0) minden időszakban látszanak, mert nem szűrhetők. */
    private fun inPeriod(a: Article, b: Pair<Long, Long>?): Boolean =
        b == null || a.date == 0L || (a.date >= b.first && a.date < b.second)

    fun periodLabel(): String {
        if (period != Period.Custom) return period.label
        val f = customFrom ?: return Period.All.label
        val t = customTo ?: f
        val fmt = DateTimeFormatter.ofPattern("yyyy.MM.dd.")
        return if (f == t) f.format(fmt) else "${f.format(fmt)} – ${t.format(fmt)}"
    }

    fun visible(): List<Article> {
        val b = bounds()
        return articles.filter { a ->
            a.link !in hidden && inPeriod(a, b) && matchesInterests(a) &&
                (selected.isEmpty() || a.topic in selected) &&
                (query.isBlank() || a.title.contains(query, true) || a.summary.contains(query, true))
        }
    }

    fun hiddenCount(): Int {
        val b = bounds()
        return articles.count { it.link in hidden && inPeriod(it, b) }
    }

    // ---------- érdeklődési körök (témák) ----------
    /**
     * Ha az "Érdekel" halmaz nem üres, csak az abba tartozó hírek látszanak; az "Érdekel" találat erősebb
     * a "Nem érdekel"-nél. A "Nem érdekel" témába tartozó hír (ha nincs érdekelt témája) rejtve marad.
     */
    private fun matchesInterests(a: Article): Boolean {
        if (interestIn.isEmpty() && interestOut.isEmpty()) return true
        val t = a.interests.ifEmpty { listOf(Topics.OTHER) }
        if (t.any { it in interestIn }) return true
        if (t.any { it in interestOut }) return false
        return interestIn.isEmpty()
    }

    /** 0 = mind (semleges), 1 = érdekel, 2 = nem érdekel */
    fun topicState(t: String): Int = when (t) {
        in interestIn -> 1
        in interestOut -> 2
        else -> 0
    }

    fun cycleTopic(t: String) {
        when (topicState(t)) {
            0 -> interestIn = interestIn + t
            1 -> { interestIn = interestIn - t; interestOut = interestOut + t }
            else -> interestOut = interestOut - t
        }
        store.saveTopics("topics_in", interestIn)
        store.saveTopics("topics_out", interestOut)
    }

    fun clearInterests() {
        interestIn = emptySet(); interestOut = emptySet()
        store.saveTopics("topics_in", interestIn)
        store.saveTopics("topics_out", interestOut)
    }

    // ---------- elrejtés ----------
    /** Az elrejtéssel olvasottnak jelölt hírek; a "Visszavon" ezt is visszaállítja. */
    private val autoRead = mutableSetOf<String>()

    fun hide(link: String) {
        val h = hidden + link
        hidden = if (h.size > 3000) h.toList().takeLast(3000).toSet() else h
        store.saveHidden(hidden)
        if (link !in read) {
            autoRead += link
            markRead(link)
        }
    }

    fun unhide(link: String) {
        hidden = hidden - link
        store.saveHidden(hidden)
        if (autoRead.remove(link)) {      // az elrejtés jelölte olvasottnak -> visszavonáskor újra olvasatlan
            read = read - link
            store.saveRead(read)
        }
    }

    /** Az összes elrejtett újra látszik; olvasottak maradnak. */
    fun unhideAll() {
        hidden = emptySet()
        store.saveHidden(hidden)
        autoRead.clear()
    }

    // ---------- olvasott ----------
    fun markRead(link: String) {
        if (link in read) return
        val r = read + link
        read = if (r.size > 5000) r.toList().takeLast(5000).toSet() else r
        store.saveRead(read)
    }

    // ---------- értesítések ----------
    /** Elindítja/újraütemezi az előtér-szolgáltatást, ha van értesítésre jelölt forrás, különben leállítja. */
    private fun reschedule(@Suppress("UNUSED_PARAMETER") replace: Boolean) =
        Notify.sync(app, sources.any { it.notify })

    fun setNotify(id: String, on: Boolean) {
        sources = sources.map { if (it.id == id) it.copy(notify = on) else it }
        store.save(sources)
        if (on) {
            Notify.ensureChannel(app)
            // a már betöltött híreket alapállapotnak tekintjük, hogy ne kapjunk értesítést a régiekről
            val links = articles.filter { it.sourceId == id }.map { it.link }
            if (links.isNotEmpty()) seen.put(id, links)
        } else {
            seen.remove(id)
        }
        reschedule(true)
    }

    fun changeInterval(minutes: Int) {
        interval = minutes
        store.saveInterval(minutes)
        reschedule(true)
    }

    fun changeQuiet(q: QuietHours) {
        quiet = q
        store.saveQuiet(q)
    }

    // ---------- források ----------
    /** Az oldal főcíméből megkeresi az RSS-t és hozzáadja. done(null) = siker, különben hibaüzenet. */
    fun addSite(name: String, site: String, topic: String, done: (String?) -> Unit) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Feeds.discover(site) } }
            val d = r.getOrNull()
            if (d == null) {
                done("Nem sikerült: ${r.exceptionOrNull()?.message ?: "ismeretlen hiba"}")
                return@launch
            }
            if (sources.any { it.url.equals(d.feedUrl, true) }) {
                done("Ez a forrás már szerepel.")
                return@launch
            }
            val host = runCatching { URL(d.feedUrl).host }.getOrDefault(site).removePrefix("www.")
            val s = Source(
                UUID.randomUUID().toString(),
                name.trim().ifBlank { d.title.ifBlank { host } }.take(100),
                d.feedUrl, topic.trim().take(40), site.trim()
            )
            sources = sources + s
            store.save(sources)
            refresh()
            done(null)
        }
    }

    fun toggleCatalog(c: CatalogItem) {
        val existing = sources.filter { it.site == c.site }
        if (existing.isNotEmpty()) {
            existing.forEach { seen.remove(it.id) }
            sources = sources.filterNot { it.site == c.site }
            store.save(sources)
            selected = selected.intersect(topics().toSet())
            reschedule(false)
            refresh()
            return
        }
        if (c.site in pending) return
        pending = pending + c.site
        catalogErrors = catalogErrors - c.site
        addSite(c.name, c.site, c.topic) { err ->
            pending = pending - c.site
            if (err != null) catalogErrors = catalogErrors + (c.site to err)
        }
    }

    fun remove(id: String) {
        seen.remove(id)
        sources = sources.filterNot { it.id == id }
        store.save(sources)
        selected = selected.intersect(topics().toSet())
        reschedule(false)
        refresh()
    }

    // ---------- export / import ----------
    fun exportTo(cr: ContentResolver, uri: Uri) {
        val json = Backup.export(sources)
        val count = sources.size
        viewModelScope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching {
                    val os = cr.openOutputStream(uri) ?: error("a fájl nem írható")
                    os.use { it.write(json.toByteArray()) }
                    "Exportálva: $count forrás"
                }.getOrElse { "Export sikertelen: ${it.message}" }
            }
        }
    }

    fun importFrom(cr: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val ins = cr.openInputStream(uri) ?: error("a fájl nem olvasható")
                    Backup.parse(ins.use { Backup.read(it) })
                }
            }
            val list = res.getOrNull()
            if (list == null) {
                message = "Import sikertelen: ${res.exceptionOrNull()?.message}"
                return@launch
            }
            val known = sources.map { it.url.lowercase() }.toSet()
            val fresh = list.distinctBy { it.url.lowercase() }.filter { it.url.lowercase() !in known }
            val add = fresh.take((Backup.MAX_SOURCES - sources.size).coerceAtLeast(0))
            if (add.isNotEmpty()) {
                sources = sources + add
                store.save(sources)
                reschedule(false)
                refresh()
            }
            message = "Importálva: ${add.size} új forrás" +
                if (list.size - add.size > 0) " (${list.size - add.size} már megvolt vagy érvénytelen)" else ""
        }
    }

    // ---------- frissítés ----------
    fun refresh() {
        val list = sources
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            val results = withContext(Dispatchers.IO) {
                coroutineScope {
                    list.map { s -> async { s to runCatching { Feeds.load(s) } } }.awaitAll()
                }
            }
            articles = results.flatMap { it.second.getOrDefault(emptyList()) }
                .distinctBy { it.link }
                .sortedByDescending { it.date }
            errors = results.filter { it.second.isFailure }
                .map { "${it.first.name}: ${it.second.exceptionOrNull()?.message ?: "hiba"}" }
            // amit az app megmutatott, arról már nem küldünk értesítést
            results.forEach { (s, r) ->
                val l = r.getOrNull()
                if (l != null && sources.any { it.id == s.id && it.notify }) seen.merge(s.id, l.map { it.link })
            }
            loading = false
        }
    }
}
