package hu.sleepy.hirek

data class CatalogItem(val name: String, val site: String, val topic: String)

/**
 * Beépített, kézzel összeállított lista. Csak az oldal főcíme van benne;
 * az RSS csatornát az app a hozzáadáskor keresi meg (Feeds.discover).
 */
val CATALOG: List<CatalogItem> = buildList {
    fun g(topic: String, vararg s: Pair<String, String>) = s.forEach { add(CatalogItem(it.first, it.second, topic)) }

    g("IT",
        "HUP – Hungarian Unix Portal" to "https://hup.hu",
        "NKI - Sérülékenységek" to "https://nki.gov.hu/feed/serulekenysegek",
        "NKI - Riasztások" to "https://nki.gov.hu/feed/riasztasok/",
        "HWSW" to "https://www.hwsw.hu",
        "PROHARDVER!" to "https://prohardver.hu",
        "Mobilarena" to "https://mobilarena.hu",
        "IT Café" to "https://itcafe.hu",
        "Computerworld" to "https://computerworld.hu",
        "FSF.hu" to "https://fsf.hu",
        "Debian" to "https://debian.org",
        "Rocky Linux" to "https://rockylinux.org",
        "Alma Linux" to "https://almalinux.org/",
        "Qubit" to "https://qubit.hu")
    g("Közélet",
	"Index" to "https://index.hu",
        "Telex" to "https://telex.hu",
        "Origo" to "https://www.origo.hu",
	"Vadhajtások" to "https://vadhajtasok.hu",
	"Infostart" to "https://infostart.hu/24ora/rss/",
        "24.hu" to "https://24.hu",
	"444" to "https://444.hu",
        "HVG" to "https://hvg.hu",
        "Magyar Nemzet" to "https://magyarnemzet.hu",
        "Népszava" to "https://nepszava.hu",
        "Mandiner" to "https://mandiner.hu",
        "Válasz Online" to "https://www.valaszonline.hu",
        "Magyar Hang" to "https://hang.hu",
        "Magyar Narancs" to "https://magyarnarancs.hu",
        "Átlátszó" to "https://atlatszo.hu",
        "Szabad Európa" to "https://www.szabadeuropa.hu",
        "Híradó (MTVA)" to "https://www.hirado.hu")
    g("Gazdaság",
        "Portfolio" to "https://www.portfolio.hu",
        "Világgazdaság" to "https://www.vg.hu",
        "Economx" to "https://economx.hu",
        "Privátbankár" to "https://privatbankar.hu",
        "Növekedés.hu" to "https://novekedes.hu",
        "Agrárszektor" to "https://www.agrarszektor.hu")
    g("Sport",
        "Nemzeti Sport" to "https://www.nemzetisport.hu",
        "Sportal" to "https://sportal.hu",
        "Csakfoci" to "https://csakfoci.hu",
        "Rangadó" to "https://rangado.hu")
    g("Autó",
        "Totalcar" to "https://totalcar.hu",
        "Autoblog" to "https://autoblog.hu",
        "Autónavigátor" to "https://autonavigator.hu",
        "Vezess" to "https://vezess.hu")
    g("Kultúra",
        "Librarius" to "https://librarius.hu",
        "Filmtekercs" to "https://www.filmtekercs.hu",
        "Revizor Online" to "https://revizoronline.com",
        "Múlt-kor" to "https://mult-kor.hu")
    g("Életmód",
        "Femina" to "https://femina.hu",
        "Nosalty" to "https://nosalty.hu",
        "Mindmegette" to "https://www.mindmegette.hu",
        "NLC" to "https://www.nlc.hu",
        "Utazómajom" to "https://utazomajom.hu")
    g("Egészség",
        "Medicalonline" to "https://medicalonline.hu",
        "Egészségkalauz" to "https://www.egeszsegkalauz.hu",
        "Webbeteg" to "https://www.webbeteg.hu",
        "HáziPatika" to "https://www.hazipatika.com")
    g("Bulvár",
        "Blikk" to "https://www.blikk.hu",
        "Bors" to "https://www.borsonline.hu",
        "Life.hu" to "https://www.life.hu",
        "Velvet" to "https://velvet.hu")
    g("Régió",
        "Bama.hu (Baranya)" to "https://www.bama.hu",
        "Teol.hu (Tolna)" to "https://www.teol.hu",
        "Zaol.hu (Zala)" to "https://www.zaol.hu",
        "Veol.hu (Veszprém)" to "https://www.veol.hu",
        "Délmagyar (Csongrád)" to "https://www.delmagyar.hu",
        "Kisalföld (Győr)" to "https://www.kisalfold.hu",
        "Haon.hu (Hajdú-Bihar)" to "https://www.haon.hu",
        "Szon.hu (Szabolcs)" to "https://www.szon.hu",
        "Heol.hu (Heves)" to "https://www.heol.hu",
        "Boon.hu (Bács-Kiskun)" to "https://www.boon.hu",
        "Beol.hu (Békés)" to "https://www.beol.hu",
        "Baon.hu (Borsod)" to "https://www.baon.hu",
        "Nool.hu (Nógrád)" to "https://www.nool.hu")
    g("Angol nyelvű",
        "Hungary Today" to "https://hungarytoday.hu",
        "Daily News Hungary" to "https://dailynewshungary.com",
        "Hungarian Spectrum" to "https://hungarianspectrum.org")
}
