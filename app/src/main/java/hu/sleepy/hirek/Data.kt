package hu.sleepy.hirek

import android.content.Context
import android.text.Html
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** url = a feed címe; site = az oldal főcíme, amiből a feedet megtaláltuk (katalógus-egyezéshez). */
data class Source(val id: String, val name: String, val url: String, val topic: String, val site: String = "",
                  val notify: Boolean = false)

data class Article(
    val title: String, val link: String, val summary: String,
    val date: Long, val source: String, val topic: String, val sourceId: String = "",
    val interests: List<String> = emptyList()
)

class Discovered(val feedUrl: String, val title: String)

/** Források és az elrejtett hírek tárolása az app saját, privát tárhelyén (nincs backup, nincs felhő). */
class SourceStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("sources", Context.MODE_PRIVATE)

    fun load(): List<Source> = runCatching {
        val arr = JSONArray(prefs.getString("list", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Source(o.getString("id"), o.getString("name"), o.getString("url"),
                o.optString("topic"), o.optString("site"), o.optBoolean("notify", false))
        }
    }.getOrDefault(emptyList())

    fun save(list: List<Source>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)
                .put("topic", it.topic).put("site", it.site).put("notify", it.notify))
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    fun loadHidden(): Set<String> = runCatching {
        val arr = JSONArray(prefs.getString("hidden", "[]"))
        val s = LinkedHashSet<String>()
        for (i in 0 until arr.length()) s.add(arr.getString(i))
        s as Set<String>
    }.getOrDefault(emptySet())

    fun saveHidden(h: Set<String>) {
        prefs.edit().putString("hidden", JSONArray(h.toList()).toString()).apply()
    }

    /** Megnyitott (olvasottnak jelölt) hírek hivatkozásai. */
    fun loadRead(): Set<String> = runCatching {
        val arr = JSONArray(prefs.getString("read", "[]"))
        val s = LinkedHashSet<String>()
        for (i in 0 until arr.length()) s.add(arr.getString(i))
        s as Set<String>
    }.getOrDefault(emptySet())

    fun saveRead(r: Set<String>) {
        prefs.edit().putString("read", JSONArray(r.toList()).toString()).apply()
    }

    /** Értesítés-ellenőrzés gyakorisága percben (15, 30 vagy 60). */
    fun loadInterval(): Int = prefs.getInt("interval", 30).let { if (it == 15 || it == 30 || it == 60) it else 30 }

    fun saveInterval(m: Int) { prefs.edit().putInt("interval", m).apply() }

    /** "Ne zavarj" időszak az értesítésekhez. */
    fun loadQuiet(): QuietHours = QuietHours(
        enabled = prefs.getBoolean("quiet_on", false),
        startMin = prefs.getInt("quiet_start", 22 * 60).coerceIn(0, 1439),
        endMin = prefs.getInt("quiet_end", 7 * 60).coerceIn(0, 1439)
    )

    fun saveQuiet(q: QuietHours) {
        prefs.edit().putBoolean("quiet_on", q.enabled)
            .putInt("quiet_start", q.startMin).putInt("quiet_end", q.endMin).apply()
    }

    /** Érdeklődési körök: "érdekel" és "nem érdekel" témák (nevek). */
    fun loadTopics(key: String): Set<String> = runCatching {
        val arr = JSONArray(prefs.getString(key, "[]"))
        val s = LinkedHashSet<String>()
        for (i in 0 until arr.length()) s.add(arr.getString(i))
        s as Set<String>
    }.getOrDefault(emptySet())

    fun saveTopics(key: String, topics: Set<String>) {
        prefs.edit().putString(key, JSONArray(topics.toList()).toString()).apply()
    }
}

/**
 * "Ne zavarj" időszak (percben, a nap kezdetétől). Az éjfélen átnyúló tartomány is jó (pl. 22:00–07:00).
 * Ha a kezdet és a vég azonos, nincs csendes időszak.
 */
data class QuietHours(val enabled: Boolean = false, val startMin: Int = 22 * 60, val endMin: Int = 7 * 60) {
    fun isActive(nowMin: Int): Boolean {
        if (!enabled || startMin == endMin) return false
        return if (startMin < endMin) nowMin in startMin until endMin
        else nowMin >= startMin || nowMin < endMin
    }

    companion object {
        fun fmt(m: Int): String = String.format(java.util.Locale.ROOT, "%02d:%02d", m / 60, m % 60)
    }
}

/** Források exportja/importja (JSON). Importnál minden mezőt ellenőrzünk. */
object Backup {
    const val MAX_SOURCES = 500

    fun export(list: List<Source>): String {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("name", it.name).put("url", it.url)
                .put("topic", it.topic).put("site", it.site).put("notify", it.notify))
        }
        return JSONObject().put("app", "hirek").put("version", 1).put("sources", arr).toString(2)
    }

    fun read(ins: InputStream, max: Int = 1_000_000): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = ins.read(buf)
            if (n < 0) break
            if (out.size() + n > max) error("a fájl túl nagy")
            out.write(buf, 0, n)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    fun parse(text: String): List<Source> {
        val t = text.trim()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).getJSONArray("sources")
        val out = mutableListOf<Source>()
        for (i in 0 until minOf(arr.length(), MAX_SOURCES)) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (!url.startsWith("https://") || url.length > 500) continue
            val host = runCatching { URL(url).host }.getOrNull()
            if (host.isNullOrBlank()) continue
            out += Source(
                UUID.randomUUID().toString(),
                o.optString("name").trim().take(100).ifBlank { host },
                url,
                o.optString("topic").trim().take(40),
                o.optString("site").trim().take(500),
                o.optBoolean("notify", false)
            )
        }
        return out
    }
}

class Downloaded(val url: URL, val bytes: ByteArray)

object Feeds {
    private const val MAX_BYTES = 3 * 1024 * 1024
    private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)

    fun load(s: Source): List<Article> = parse(download(s.url).bytes, s)

    /**
     * Csak HTTPS, kézi átirányítás-követés (https->http letiltva), méretlimit, időkorlátok.
     * truncate = true: a limit elérésekor megáll és a addigi részt adja vissza (oldal-fejléc keresésnél elég).
     */
    private fun download(start: String, maxBytes: Int = MAX_BYTES, truncate: Boolean = false): Downloaded {
        var u = URL(start)
        for (i in 0..4) {
            require(u.protocol == "https") { "Csak HTTPS engedélyezett" }
            val c = u.openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "RSSHirek/1.1")
                c.setRequestProperty("Accept",
                    "application/rss+xml, application/atom+xml, application/xml, text/xml, text/html;q=0.8, */*;q=0.5")
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: error("Hibás átirányítás")
                    u = URL(u, loc)
                    continue
                }
                if (code != 200) error("HTTP $code")
                c.inputStream.use { ins ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        if (out.size() + n > maxBytes) {
                            if (truncate) { out.write(buf, 0, maxBytes - out.size()); break }
                            error("A válasz túl nagy")
                        }
                        out.write(buf, 0, n)
                    }
                    return Downloaded(u, out.toByteArray())
                }
            } finally {
                c.disconnect()
            }
        }
        error("Túl sok átirányítás")
    }

    // ---------- RSS/Atom csatorna keresése egy oldal főcíméből ----------

    fun discover(input: String): Discovered {
        var raw = input.trim()
        require(raw.isNotEmpty()) { "Add meg az oldal címét" }
        if (!raw.contains("://")) raw = "https://$raw"
        require(raw.startsWith("https://")) { "csak https:// cím adható meg" }
        require(raw.length <= 500) { "túl hosszú cím" }

        val page = download(raw, 1_500_000, true)
        if (isFeed(page.bytes)) return Discovered(page.url.toString(), feedTitle(page.bytes))

        val html = String(page.bytes, Charsets.UTF_8)
        val candidates = LinkedHashSet<String>()

        // 1) <link rel="alternate" type="application/rss+xml|atom+xml" href="...">
        for (m in linkTag.findAll(html)) {
            val tag = m.value
            val rel = attr(tag, "rel")?.lowercase() ?: continue
            val type = attr(tag, "type")?.lowercase() ?: continue
            val href = attr(tag, "href") ?: continue
            if (!rel.contains("alternate") || !(type.contains("rss") || type.contains("atom"))) continue
            val title = (attr(tag, "title") ?: "").lowercase()
            if (title.contains("comment") || title.contains("komment") || href.contains("comment")) continue
            val abs = runCatching {
                URL(page.url, Html.fromHtml(href, Html.FROM_HTML_MODE_COMPACT).toString().trim()).toString()
            }.getOrNull() ?: continue
            candidates += if (abs.startsWith("http://")) "https://" + abs.removePrefix("http://") else abs
        }
        // 2) szokásos útvonalak
        for (p in listOf("/feed", "/feed/", "/rss", "/rss.xml", "/feed.xml", "/atom.xml", "/index.xml", "/rss/all.xml")) {
            runCatching { candidates += URL(page.url, p).toString() }
        }

        for ((i, c) in candidates.withIndex()) {
            if (i >= 12) break
            val d = runCatching { download(c, MAX_BYTES, true) }.getOrNull() ?: continue
            if (isFeed(d.bytes)) return Discovered(d.url.toString(), feedTitle(d.bytes))
        }
        error("nem találtam RSS/Atom csatornát ezen az oldalon")
    }

    private fun attr(tag: String, name: String): String? {
        val m = Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(tag) ?: return null
        return m.groups[1]?.value ?: m.groups[2]?.value
    }

    private fun isFeed(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8).lowercase()
        return (head.contains("<rss") || head.contains("<feed") || head.contains("<rdf:rdf")) && !head.contains("<html")
    }

    private fun feedTitle(bytes: ByteArray): String {
        val s = String(bytes, 0, minOf(bytes.size, 20_000), Charsets.UTF_8)
        val m = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(s) ?: return ""
        return clean(m.groupValues[1].replace("<![CDATA[", "").replace("]]>", ""), 60)
    }

    // ---------- Feed feldolgozás ----------

    private fun parse(data: ByteArray, s: Source): List<Article> {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        try { p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) } catch (_: Exception) {}
        p.setInput(ByteArrayInputStream(data), null)

        val out = mutableListOf<Article>()
        var inItem = false
        var title = ""; var link = ""; var desc = ""; var date = ""
        val cats = mutableListOf<String>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val n = p.name
                if (n == "item" || n == "entry") {
                    inItem = true; title = ""; link = ""; desc = ""; date = ""; cats.clear()
                } else if (inItem) {
                    when (n) {
                        "title" -> title = text(p)
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            val t = text(p)
                            if (href != null) { if (rel == null || rel == "alternate") link = href }
                            else if (t.isNotBlank()) link = t
                        }
                        "description", "summary", "content:encoded", "content" ->
                            { val t = text(p); if (desc.isEmpty()) desc = t }
                        "category", "dc:subject" -> {
                            val term = p.getAttributeValue(null, "term")   // Atom: <category term="..."/>
                            val t = text(p)
                            val v = (term ?: t).trim()
                            if (v.isNotEmpty() && cats.size < 12) cats += v
                        }
                        "pubDate", "published", "updated", "dc:date" ->
                            { val t = text(p); if (date.isEmpty()) date = t }
                    }
                }
            } else if (ev == XmlPullParser.END_TAG && (p.name == "item" || p.name == "entry") && inItem) {
                inItem = false
                if (title.isNotBlank() && link.startsWith("http")) {
                    val t = clean(title, 200)
                    val d = clean(desc, 300)
                    out += Article(t, link.trim(), d, parseDate(date), s.name, s.topic, s.id,
                        Topics.classify(t, d, cats.joinToString(" "), s.topic))
                }
            }
            ev = p.next()
        }
        return out
    }

    /** Az aktuális elem teljes szövege (beágyazott elemekkel együtt), az elem végéig. */
    private fun text(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(p.text)
                XmlPullParser.END_DOCUMENT -> return sb.toString().trim()
            }
        }
        return sb.toString().trim()
    }

    private fun clean(html: String, max: Int): String {
        val t = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
            .replace('\uFFFC', ' ').replace(Regex("\\s+"), " ").trim()
        return if (t.length > max) t.take(max).trimEnd() + "…" else t
    }

    private fun parseDate(s: String): Long {
        if (s.isBlank()) return 0
        val t = s.trim()
        return runCatching { OffsetDateTime.parse(t, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }
            .getOrDefault(0)
    }
}
