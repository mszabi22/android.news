# RSS Hírek – privát RSS/Atom olvasó Androidra

Egyszerű, magyar nyelvű hírolvasó Androidra, amellyel több hírforrás tartalma gyűjthető össze egyetlen, kereshető és szűrhető hírfolyamba.

Az alkalmazás Kotlin nyelven, Jetpack Compose és Material 3 felhasználói felülettel készül. A források és az elrejtett hírek az eszközön, az alkalmazás saját tárhelyén tárolódnak. Nincs szükség felhasználói fiókra vagy saját szerverre.

**GitHub:** https://github.com/mszabi22/android.news  
**Alkalmazásazonosító:** `hu.sleepy.hirek`  
**Licenc:** GNU GPL v3.0 – lásd a [LICENSE](LICENSE) fájlt.

---

## Funkciók

### Hírfolyam

- Több RSS/Atom hírforrás cikkeinek összesített megjelenítése.
- Hírek rendezése dátum szerint, a legfrissebbekkel elöl.
- A cikk címe, forrása, témája, relatív dátuma és rövid kivonata jelenik meg.
- Koppintásra a cikk hivatkozása a készülék alapértelmezett böngészőjében nyílik meg.
- A megnyitott hír olvasottként (halványabban, „✓” jellel) jelenik meg.
- Kézi frissítés a hírfolyam képernyőről.
- A források lekérése párhuzamosan történik; a betöltés állapota és az egyes források hibái láthatók.

### Keresés és szűrés

- Keresés a hírek címében és rövid kivonatában.
- Szűrés a forrásokhoz rendelt témák szerint.
- Több téma egyidejű kiválasztása.
- Témaszűrés érdeklődés szerint (a „Témák” chip): minden hír automatikusan témákba kerül (Politika, Külföld, Gazdaság, Közlekedés, Autó, Sport, Bűnügy és baleset, Időjárás, Tech, Tudomány, Egészség, Kultúra, Életmód, Egyéb). Témánként beállítható: Mind / Érdekel / Nem érdekel. Ha van „Érdekel” téma, csak azokba tartozó hírek látszanak; a „Nem érdekel” témák híreit elrejti, kivéve ha a hír egy érdekelt témába is tartozik. A beállítás megmarad az app újraindítása után is.
- A besorolás kulcsszavak alapján történik (cím, kivonat, a hírcsatorna saját kategóriái és a forrás témája), ezért nem tévedhetetlen.
- Időszak szerinti szűrés:
  - Elmúlt 1 óra
  - Ma
  - Tegnap
  - Elmúlt 7 nap
  - Elmúlt 30 nap
  - Mind
  - Egyéni dátumtartomány
- Az alapértelmezett időszak az elmúlt 1 óra; az app indításakor mindig ezzel nyílik meg.
- A dátum nélkül érkező hírek minden időszak-szűrésnél megmaradnak, mert dátum alapján nem szűrhetők.

### Hírek elrejtése

- Egy hír balra húzással elrejthető; az elrejtett hír egyben olvasottnak is számít.
- Az elrejtés után megjelenő „Visszavon” művelettel azonnal visszaállítható.
- Az aktuális időszakban elrejtett hírek száma megjelenik.
- Az összes elrejtett hír egyszerre újra megjeleníthető.
- Az elrejtett hírek listája helyben tárolódik.

### Forráskezelés

- Beépített, témák szerint rendezett katalógus magyar és Magyarországhoz kapcsolódó hírforrásokkal.
- A katalógusban egy oldal kiválasztásával hozzáadható, ismételt kiválasztásával eltávolítható a forrás.
- Saját weboldal vagy közvetlen RSS/Atom cím kézi megadása.
- RSS/Atom-csatorna automatikus felderítése a weboldal címéből.
- Opcionális, egyéni forrásnév és témacímke megadása.
- A források áttekintése és törlése megerősítéssel.
- A már felvett RSS-csatorna ismételt hozzáadását az alkalmazás megakadályozza.

A beépített katalógus többek között IT, közélet, gazdaság, sport, autó, kultúra, életmód, egészség, bulvár, régió és angol nyelvű kategóriákat tartalmaz. A katalógusban szereplő weboldalak elérhetősége és RSS-kínálata a külső szolgáltatók változásaitól függ.

### Értesítések új hírekről

- A Beállítások képernyőn forrásonként kapcsolóval jelölhető, melyik hírcsatornáról kérsz értesítést.
- Az ellenőrzés gyakorisága 15, 30 vagy 60 perc.
- Az ellenőrzést egy előtérben futó szolgáltatás (foreground service) végzi a készüléken, állandó értesítéssel; nincs szerver és nincs külső push-szolgáltatás.
- Az időzítést az AlarmManager adja, így a figyelés Doze módban is felébred; újraindítás után a szolgáltatás magától elindul.
- A szolgáltatás csak addig fut, amíg legalább egy csatornánál be van kapcsolva az értesítés.
- Egy bekapcsolt csatornánál az addig ismert hírekről nem jön értesítés, csak az újakról. Amit az app a képernyőn már megmutatott, arról sem.
- Legfeljebb 3 új hír esetén hírenként külön, több esetén egy összesítő értesítés érkezik.
- Android 13-tól az első bekapcsoláskor az app értesítési engedélyt kér.
- „Ne zavarj” időszak: kapcsolóval bekapcsolható, kezdő és záró időponttal (éjfélen átnyúló is lehet, pl. 22:00–07:00). Ebben az időszakban az app nem ellenőriz és nem küld értesítést; az időközben érkezett hírekről az időszak vége utáni ellenőrzéskor jön értesítés.
- Az Android energiatakarékos módja miatt az ellenőrzés késhet.

### Források exportálása és importálása

- A felvett források JSON-fájlba exportálhatók.
- Korábban exportált JSON-forráslista importálható.
- Importáláskor a már meglévő címek nem kerülnek be újra.
- A program ellenőrzi a beolvasott adatokat, és korlátozza az importálható források számát.
- Az export/import a **forráslistára** vonatkozik; az elrejtett hírek és a letöltött cikkek nem részei a mentésnek.

---

## RSS/Atom támogatás és hálózati működés

Az alkalmazás saját, Android XML Pull Parser-alapú feldolgozót használ. A forráskódban az RSS `item` és az Atom `entry` elemek feldolgozása szerepel.

A forrás hozzáadásakor az alkalmazás:

1. elfogadja a weboldal címét vagy a közvetlen feed URL-t;
2. szükség esetén megkeresi a weboldal HTML-fejlécében az RSS/Atom hivatkozást;
3. néhány gyakori feed-útvonalat is ellenőriz;
4. ellenőrzi, hogy a megtalált tartalom valóban feednek látszik-e;
5. siker esetén elmenti a csatorna címét és letölti a híreket.

**Hálózati és biztonsági korlátozások a jelenlegi implementációban:**

- Kizárólag HTTPS URL-ek használhatók.
- A HTTP-re visszairányító átirányításokat az alkalmazás nem követi.
- A hálózati kapcsolódási időkorlát 10 másodperc, az olvasási időkorlát 15 másodperc.
- A feedletöltés maximális mérete 3 MB.
- A csatorna felderítése korlátozott méretű oldalválaszt és legfeljebb 12 lehetséges feedcímet vizsgál.
- A források frissítése az alkalmazás indításakor, forrás hozzáadásakor/törlésekor, illetve a frissítés gombbal történik.

A különböző szolgáltatók eltérő RSS/Atom-megvalósításai miatt nem garantálható minden feed teljes kompatibilitása. A jelenlegi feldolgozó a cím, hivatkozás, leírás/kivonat és publikálási dátum mezőket kezeli; összetett vagy szokatlan feedeknél egyes adatok hiányozhatnak.

---

## Adatvédelem

Az alkalmazás jelenlegi forráskódja alapján:

- nem használ felhasználói fiókot vagy saját háttérszervert;
- a forráslistát és az elrejtett hírek hivatkozásait az alkalmazás privát `SharedPreferences` tárhelyén tárolja;
- a híreket frissítéskor közvetlenül a beállított feed-szolgáltatóktól tölti le;
- a cikkek megnyitása a készülék külső böngészőjében történik;
- az Android `INTERNET` engedélye mellett az értesítésekhez `POST_NOTIFICATIONS` (Android 13-tól), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED` és `WAKE_LOCK` engedélyt kér;
- az alkalmazás manifestjében az Android biztonsági mentés le van tiltva (`allowBackup=false`).

A hálózati adatforgalom a felvett híroldalak és feed-szolgáltatók felé történik. Az adott oldalak saját adatkezelési gyakorlata ettől független.

---

## Képernyők

### Hírek
Az összesített hírfolyam, keresőmező, időszak- és témaszűrők, frissítés, valamint az elrejtett hírek visszaállítása.

### Beállítások
A forráskatalógus megnyitása, saját oldal hozzáadása, JSON importálás és exportálás, az értesítések gyakorisága, a források listája (értesítés-kapcsolóval, törléssel), alul a Névjegy.

### Névjegy

Verzió, GitHub-hivatkozás, licenc, főbb funkciók, adatvédelmi és korlátozási összefoglaló.

### Katalógus
A beépített, témák szerint csoportosított hírforrások listája. Egy elem kiválasztásakor az alkalmazás megpróbálja felderíteni és hozzáadni az adott oldal RSS/Atom-csatornáját.

---

## Technológiai háttér

| Összetevő | Technológia |
|---|---|
| Platform | Android |
| Programozási nyelv | Kotlin |
| Felhasználói felület | Jetpack Compose |
| UI komponensek | Material 3 |
| Állapotkezelés | Android ViewModel, Compose state |
| Aszinkron műveletek | Kotlin Coroutines |
| XML feldolgozás | Android XmlPullParser |
| Háttérfeladat | Előtér-szolgáltatás (foreground service), AlarmManager |
| Helyi tárolás | SharedPreferences |
| JSON kezelés | `org.json` |
| Hálózati kommunikáció | `HttpURLConnection` |
| Android Gradle Plugin | 8.5.2 |
| Kotlin | 2.0.20 |
| Gradle Wrapper | 8.9 |

A projekt jelenleg egyetlen Android alkalmazásmodult (`app`) használ, külső RSS-feldolgozó vagy hálózati könyvtár nélkül.

---

## Rendszerkövetelmények

A projekt konfigurációja alapján:

- **Minimális Android-verzió:** Android 8.0 (API 26)
- **Cél Android-verzió:** Android 14 (API 34)
- **Compile SDK:** 34
- **Java-kompatibilitás:** Java 17
- **Fejlesztőkörnyezet:** Android Studio, a projekt által használt Android SDK és Gradle komponensekkel

A cél SDK a projekt konfigurációját tükrözi; ez nem jelenti azt, hogy az alkalmazás csak Android 14-en fut.

---

## Fordítás és futtatás

### 1. A forráskód letöltése

```bash
git clone https://github.com/mszabi22/android.news.git
cd android.news
```

### 2. Megnyitás Android Studióban

1. Indítsd el az Android Studiót.
2. Válaszd az **Open** lehetőséget.
3. Nyisd meg a klónozott `android.news` könyvtárat.
4. Várd meg a Gradle szinkronizálását.
5. Indítsd el az alkalmazást emulátoron vagy USB-n csatlakoztatott Android készüléken.

### 3. APK készítése parancssorból

Linuxon:

```bash
./gradlew assembleDebug
```

Az elkészült debug APK helye:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Windows rendszeren:

```bat
gradlew.bat assembleDebug
```

Android Studióban az APK a **Build → Build Bundle(s) / APK(s) → Build APK(s)** menüponttal is elkészíthető.

---

## Ismert korlátok és a projekt jelenlegi hatóköre

A dokumentáció a repositoryban jelenleg megtalálható forráskódot írja le. Az alábbi funkciók nem részei a mostani implementációnak:

- nincs beépített, teljes cikkolvasó/WebView; a cikk külső böngészőben nyílik meg;
- nincs felhasználói fiók, felhőszinkronizáció vagy saját szerver;
- az értesítés nem szerveres push, hanem a készüléken futó, időszakos ellenőrzés, ezért késhet; amíg legalább egy csatornánál be van kapcsolva, egy állandó értesítés látszik; a hírfolyam háttérben nem frissül;
- nincs könyvjelző/„olvasás később” funkció;
- nincs teljes cikkarchívum vagy offline cikkolvasás;
- a JSON export/import csak a forráslistát menti.

Ezek későbbi fejlesztési lehetőségek lehetnek, de a README nem tünteti fel őket meglévő funkcióként.

---

## Hibajelzés és fejlesztési javaslat

Hiba vagy fejlesztési ötlet bejelentése a GitHub Issues felületén:

https://github.com/mszabi22/android.news/issues

Hibajelzés esetén érdemes megadni:
- az Android verzióját;
- a készülék típusát;
- az érintett RSS/Atom-forrás címét;
- a hiba reprodukálásának lépéseit;
- a megjelenő hibaüzenetet.

---

## Licenc

A projekt a **GNU General Public License v3.0 (GPL-3.0)** licenc feltételei szerint használható, módosítható és terjeszthető.

Részletek: [LICENSE](LICENSE).

---

**Fejlesztő:** [@mszabi22](https://github.com/mszabi22)  
**Repository:** https://github.com/mszabi22/android.news

## Kiadás aláírása és frissítés

Az Android csak akkor frissít egy telepített appot a helyén (adatvesztés és eltávolítás nélkül), ha az új APK
azonos alkalmazásazonosítójú (`hu.sleepy.hirek`), nagyobb `versionCode`-ú, és **ugyanazzal a kulccsal van aláírva**.
A debug APK aláírókulcsa gépenként különbözik, ezért a kiadásokat saját release-kulccsal kell aláírni.

1. Kulcstár létrehozása (egyszer; a fájlt és a jelszavakat biztonságosan, a repón kívül mentsd el, mert elvesztése
   után nem lehet frissítést kiadni):

   ```bash
   keytool -genkeypair -v -keystore ~/rsshirek-release.jks -alias rsshirek \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. A `keystore.properties.example` fájlt másold `keystore.properties` néven a projekt gyökerébe, és töltsd ki
   (a `.gitignore` miatt nem kerül a repóba).
3. Építés: `./gradlew assembleRelease`; az aláírt APK helye: `app/build/outputs/apk/release/app-release.apk`.
4. Ellenőrzés: `apksigner verify --print-certs app-release.apk` (az ujjlenyomatnak minden kiadásnál azonosnak kell lennie).
5. Minden új kiadásnál növeld a `versionCode`-ot (és a `versionName`-et) az `app/build.gradle.kts` fájlban.

Aláíró kulcs hiányában (például F-Droid vagy más fejlesztő buildjénél) a release APK aláíratlan marad.
