package hu.sleepy.hirek

/**
 * Hírek besorolása érdeklődési körökbe (témákba) kulcsszavak alapján.
 * A címet, a kivonatot és a hírcsatorna saját kategóriáit (RSS <category>) nézi, a forrás témáját is figyelembe veszi.
 * Egy hír több témába is tartozhat; ha egyikbe sem, az "Egyéb" témát kapja.
 *
 * Kulcsszó-jelölések: sima szöveg = szókezdet (a magyar ragozott alakokra is illik, pl. "foci" -> "focista"),
 * "!" a végén = egész szó, "~" az elején = nyers reguláris kifejezés (szókezdet után).
 */
object Topics {
    const val OTHER = "Egyéb"

    private fun build(vararg tokens: String): Regex {
        val parts = tokens.map { t ->
            when {
                t.startsWith("~") -> t.substring(1)
                t.endsWith("!") -> Regex.escape(t.dropLast(1)) + "(?!\\p{L})"
                else -> Regex.escape(t)
            }
        }
        return Regex("(?<!\\p{L})(?:" + parts.joinToString("|") + ")")
    }

    private val defs: LinkedHashMap<String, Regex> = linkedMapOf(
        "Politika" to build(
            "kormány", "parlament", "országgyűlés", "miniszter", "államfő", "köztársasági elnök",
            "választás", "választási", "szavaz", "párt!", "pártok", "képviselő", "polgármester",
            "önkormányzat", "alkotmánybíróság", "törvényjavaslat", "törvény", "kampány", "ellenzék",
            "közvélemény-kutatás", "kormányfő", "miniszterelnök"),
        "Külföld" to build(
            "ukrajn", "oroszország", "orosz!", "putyin", "háború", "fegyverszünet", "nato!", "európai unió",
            "brüsszel", "eu!", "usa!", "egyesült államok", "trump", "biden", "kína", "kínai", "izrael",
            "gázai", "közel-kelet", "irán", "szankció", "külügy", "nagykövet", "menekült", "migráci", "ensz!"),
        "Gazdaság" to build(
            "gazdaság", "gazdasági", "infláció", "forint", "árfolyam", "tőzsde", "részvény", "kamat",
            "adó!", "adók", "adózás", "költségvetés", "gdp!", "mnb!", "jegybank", "hitel", "bank!", "bankok",
            "vállalat", "profit", "nyereség", "export", "import", "ipari", "munkanélküli", "minimálbér",
            "nyugdíj", "üzleti", "befektet", "bitcoin", "kriptó", "áremelkedés", "eurózóna"),
        "Közlekedés" to build(
            "közlekedés", "közlekedő", "autópálya", "autóút", "gyorsforgalm", "forgalom", "forgalmi",
            "közút", "vasút", "máv!", "gysev!", "vonat", "mozdony", "vágány", "pályaudvar", "metró",
            "villamosvonal", "villamosforgalom", "troli", "busz", "autóbusz", "bkk!", "bkv!", "volán",
            "menetrend", "kerékpársáv", "bicikliút", "lezárás", "lezárják", "dugó", "torlódás", "repülő!",
            "repülőtér", "reptér", "légitársaság", "hév!", "taxi", "matrica", "útdíj", "útfelújítás",
            "útépítés", "hídfelújítás", "forgalomkorlátozás", "karambol", "ingázó", "közúti", "főút",
            "kamion", "gázol", "ütközött", "ütközik", "sofőr"),
        "Autó" to build(
            "~autó(?!pály|út|busz)", "gépjármű", "személyautó", "villanyautó", "hibrid", "dízel", "benzin",
            "tesztvezet", "autógyártó", "suv!", "tesla", "bmw!", "audi!", "volkswagen", "toyota", "mercedes",
            "opel", "suzuki", "škoda", "skoda", "renault", "peugeot", "hyundai", "motorkerékpár",
            "üzemanyag", "gumiabroncs", "autópiac", "rendszám", "műszaki vizsga"),
        "Sport" to build(
            "sport", "foci", "labdarúg", "bajnokság", "bajnok", "mérkőzés", "meccs", "olimpi", "paralimpi",
            "tenisz", "~forma[-–— ]?1", "kézilabd", "kosárlabd", "vízilabd", "röplabd", "jégkorong",
            "atlétik", "úszás", "úszó", "ökölvív", "birkóz", "vívó", "kajak", "evezős", "cselgáncs",
            "gólkirály", "gól!", "edző", "válogatott", "uefa", "fifa", "bajnokok ligája", "premier league",
            "világbajnok", "európa-bajnok", "futball", "nba!", "nfl!", "tour de france", "wimbledon",
            "szurkoló", "stadion"),
        "Bűnügy és baleset" to build(
            "rendőrség", "rendőr", "letartóz", "őrizetbe", "bűncselekmény", "bűnügy", "gyilkos", "lopás",
            "rablás", "csalás", "csaló", "bíróság", "vádemel", "ítélet", "börtön", "nyomoz", "baleset",
            "karambol", "tűz!", "tűzoltó", "lángol", "mentők", "katasztrófavédelem", "életét vesztette",
            "meghalt", "robban"),
        "Időjárás" to build(
            "időjárás", "időjárási", "hőmérséklet", "vihar", "zivatar", "havazás", "hóesés", "hidegfront",
            "melegfront", "meteorológ", "hungaromet", "kánikula", "hőség", "fagy!", "fagyos", "szélvihar",
            "jégeső", "csapadék", "köd!", "árvíz", "belvíz", "áradás", "vízállás", "viharjelzés"),
        "Tech" to build(
            "technológia", "technológiai", "szoftver", "app!", "okostelefon", "iphone", "android", "samsung",
            "apple", "google", "microsoft", "mesterséges intelligencia", "ai!", "chatgpt", "openai",
            "kiberbiztonság", "kibertámadás", "hacker", "adatvédelem", "internet", "wi-fi", "5g!", "processzor",
            "videokártya", "nvidia", "laptop", "számítógép", "linux", "nyílt forráskód", "nyílt forrású",
            "szabad szoftver", "operációs rendszer", "félvezető", "robot", "drón", "kvantum", "blokklánc",
            "szerver", "felhő"),
        "Tudomány" to build(
            "tudomány", "tudós", "kutató", "kutatás", "felfedez", "csillagász", "űr!", "űrhajó", "űrkutatás",
            "nasa!", "esa!", "bolygó", "klímaváltozás", "éghajlat", "fosszília", "genetik", "dns!",
            "fizik", "kémia", "biológ"),
        "Egészség" to build(
            "egészség", "betegség", "kórház", "orvos", "járvány", "vírus", "vakcina", "oltás", "gyógyszer",
            "gyógyít", "diagnózis", "rák!", "daganat", "cukorbeteg", "mentális", "pszichológ", "ápoló",
            "covid", "influenza", "allergia", "diéta"),
        "Kultúra" to build(
            "kultúra", "kulturális", "film!", "filmek", "mozi", "színház", "színész", "rendező", "könyv",
            "regény", "költő", "zene!", "zenei", "koncert", "album", "zenekar", "fesztivál", "kiállítás",
            "múzeum", "galéria", "festő", "festmény", "opera", "sorozat", "oscar", "irodalm", "kiadó"),
        "Életmód" to build(
            "életmód", "recept", "főz", "sütemény", "étterem", "gasztro", "utazás", "nyaralás", "szálloda",
            "hotel", "divat", "szépség", "lakberendezés", "kertészet", "párkapcsolat", "wellness", "fitness",
            "fogyás", "horoszkóp", "karácsony")
    )

    /** A hírcsatorna saját témája (katalógus/kézi) -> érdeklődési kör. */
    private val sourceMap = mapOf(
        "Gazdaság" to "Gazdaság", "IT" to "Tech", "Tech" to "Tech", "Linux / nyílt forrás" to "Tech",
        "Sport" to "Sport", "Autó" to "Autó", "Kultúra" to "Kultúra", "Életmód" to "Életmód",
        "Egészség" to "Egészség"
    )

    /** A felületen megjelenő témák sorrendben (az "Egyéb" a végén). */
    val all: List<String> = defs.keys.toList() + OTHER

    fun classify(title: String, summary: String, cats: String, sourceTopic: String): List<String> {
        val text = "$title $cats $summary".lowercase()
        val out = LinkedHashSet<String>()
        for ((name, rx) in defs) if (rx.containsMatchIn(text)) out += name
        sourceMap[sourceTopic]?.let { out += it }
        return if (out.isEmpty()) listOf(OTHER) else out.toList()
    }
}
