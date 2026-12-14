package hu.sleepy.hirek

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

const val GITHUB_URL = "https://github.com/mszabi22/android.news"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

fun openUrl(ctx: Context, url: String) {
    if (url.startsWith("https://") || url.startsWith("http://"))
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

enum class Screen { Feed, Settings, Catalog, About }

@Composable
fun App(vm: NewsVM = viewModel()) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) {
        var screen by rememberSaveable { mutableStateOf(Screen.Feed) }
        when (screen) {
            Screen.Feed -> FeedScreen(vm) { screen = Screen.Settings }
            Screen.Settings -> {
                BackHandler { screen = Screen.Feed }
                SettingsScreen(
                    vm,
                    onBack = { screen = Screen.Feed },
                    onCatalog = { screen = Screen.Catalog },
                    onAbout = { screen = Screen.About }
                )
            }
            Screen.Catalog -> {
                BackHandler { screen = Screen.Settings }
                CatalogScreen(vm) { screen = Screen.Settings }
            }
            Screen.About -> {
                BackHandler { screen = Screen.Settings }
                AboutScreen { screen = Screen.Settings }
            }
        }
    }
}

// ======================= HÍREK =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(vm: NewsVM, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val list = vm.visible()
    val hiddenCount = vm.hiddenCount()
    var showPeriod by remember { mutableStateOf(false) }
    var showRange by remember { mutableStateOf(false) }
    var showTopics by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(title = { Text("RSS Hírek") }, actions = {
                IconButton(onClick = { vm.refresh() }) { Icon(Icons.Default.Refresh, "Frissítés") }
                IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Beállítások") }
            })
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (showPeriod) PeriodDialog(
                current = vm.period,
                onPick = { vm.period = it; showPeriod = false },
                onCustom = { showPeriod = false; showRange = true },
                onDismiss = { showPeriod = false }
            )
            if (showTopics) TopicsDialog(vm) { showTopics = false }
            if (showRange) RangeDialog(
                onDismiss = { showRange = false },
                onPick = { f, t ->
                    vm.customFrom = f; vm.customTo = t; vm.period = Period.Custom; showRange = false
                }
            )
            OutlinedTextField(
                value = vm.query, onValueChange = { vm.query = it }, singleLine = true,
                placeholder = { Text("Keresés a hírek között…") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    AssistChip(
                        onClick = { showPeriod = true },
                        label = { Text(vm.periodLabel()) },
                        leadingIcon = { Icon(Icons.Default.DateRange, "Időszak", Modifier.size(18.dp)) }
                    )
                }
                item {
                    val n = vm.interestIn.size + vm.interestOut.size
                    AssistChip(
                        onClick = { showTopics = true },
                        label = { Text(if (n == 0) "Témák" else "Témák ($n)") },
                        leadingIcon = { Icon(Icons.Default.Star, "Témák", Modifier.size(18.dp)) }
                    )
                }
                item {
                    FilterChip(selected = vm.selected.isEmpty(), onClick = { vm.selected = emptySet() },
                        label = { Text("Mind") })
                }
                items(vm.topics()) { t ->
                    FilterChip(
                        selected = t in vm.selected,
                        onClick = { vm.selected = if (t in vm.selected) vm.selected - t else vm.selected + t },
                        label = { Text(t) })
                }
            }
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (vm.errors.isNotEmpty()) {
                Text("Nem sikerült: " + vm.errors.joinToString("; "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 12.dp))
            }
            if (hiddenCount > 0) {
                TextButton(onClick = { vm.unhideAll() }, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text("Elrejtett hírek: $hiddenCount – mind újra mutatása")
                }
            }
            if (vm.sources.isEmpty()) {
                Text("Még nincs forrás. A ⚙ gombbal a katalógusból vagy kézzel adhatsz hozzá oldalakat.",
                    modifier = Modifier.padding(16.dp))
            } else if (list.isEmpty() && !vm.loading) {
                Text(
                    if (vm.period != Period.All || vm.interestIn.isNotEmpty() || vm.interestOut.isNotEmpty()) "Nincs megjeleníthető hír ezekkel a szűrőkkel (${vm.periodLabel()}). Az időszak vagy a Témák chipre koppintva módosíthatod."
                    else "Nincs megjeleníthető hír.",
                    modifier = Modifier.padding(16.dp))
            }
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(list, key = { it.link }) { a ->
                    ArticleItem(
                        a,
                        read = a.link in vm.read,
                        onOpen = {
                            vm.markRead(a.link)
                            openUrl(ctx, a.link)
                        },
                        onHide = {
                            vm.hide(a.link)
                            scope.launch {
                                snack.currentSnackbarData?.dismiss()
                                val r = snack.showSnackbar("Hír elrejtve", "Visszavon", duration = SnackbarDuration.Short)
                                if (r == SnackbarResult.ActionPerformed) vm.unhide(a.link)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Balra húzással elrejthető hír; a megnyitott hír olvasottként (halványabban) jelenik meg. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleItem(a: Article, read: Boolean, onOpen: () -> Unit, onHide: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onHide(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) { Text("Elrejt", fontWeight = FontWeight.Bold) }
        }
    ) {
        Card(Modifier.fillMaxWidth().clickable { onOpen() }) {
            Column(Modifier.padding(14.dp).alpha(if (read) 0.55f else 1f)) {
                Text(a.title, fontWeight = if (read) FontWeight.Normal else FontWeight.Bold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                val meta = buildString {
                    if (read) append("✓ ")
                    append(a.source)
                    if (a.topic.isNotBlank()) append(" · ").append(a.topic)
                    if (a.date > 0) append(" · ").append(
                        DateUtils.getRelativeTimeSpanString(a.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                }
                Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (a.summary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(a.summary, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

// ======================= BEÁLLÍTÁSOK =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: NewsVM, onBack: () -> Unit, onCatalog: () -> Unit, onAbout: () -> Unit) {
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Source?>(null) }
    var timeDialog by remember { mutableStateOf<Int?>(null) }   // 0 = kezdet, 1 = vég

    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }
    val exportL = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(ctx.contentResolver, uri)
    }
    val importL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFrom(ctx.contentResolver, uri)
    }
    val notifL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message = "Értesítési engedély nélkül nem tudok értesítést küldeni."
    }
    fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifL.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(title = { Text("Beállítások") }, navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") }
            })
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad), contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Button(onClick = onCatalog, modifier = Modifier.fillMaxWidth()) {
                    Text("Katalógus – magyar híroldalak témák szerint")
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Kézi hozzáadás", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp))
                    OutlinedTextField(url, { url = it; error = null }, singleLine = true,
                        label = { Text("Az oldal címe (pl. telex.hu)") },
                        supportingText = { Text("Az RSS csatornát megkeresem. Ha magát a csatorna címét adod meg, az is jó.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(name, { name = it }, singleLine = true,
                        label = { Text("Név (nem kötelező)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(topic, { topic = it }, singleLine = true,
                        label = { Text("Téma (pl. Tech, Sport)") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(enabled = !busy && url.isNotBlank(), onClick = {
                            busy = true; error = null
                            vm.addSite(name, url, topic) { e ->
                                busy = false; error = e
                                if (e == null) { url = ""; name = ""; topic = "" }
                            }
                        }) { Text("Hozzáadás") }
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("RSS keresése…")
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportL.launch("rss-hirek-forrasok.json") }) { Text("Exportálás") }
                    OutlinedButton(onClick = { importL.launch(arrayOf("*/*")) }) { Text("Importálás") }
                }
                HorizontalDivider(Modifier.padding(top = 12.dp))
            }
            item {
                val active = vm.sources.count { it.notify }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Értesítések", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp))
                    Text(
                        "Az alábbi listán a kapcsolóval jelölheted be, mely hírcsatornák új híreiről kérsz értesítést. " +
                            "Az ellenőrzés a készüléken fut, időszakosan; az Android energiatakarékos módja miatt késhet. " +
                            "Amíg legalább egy csatornánál be van kapcsolva, egy állandó értesítés jelzi, hogy a figyelés fut.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { m ->
                            FilterChip(selected = vm.interval == m, onClick = { vm.changeInterval(m) },
                                label = { Text("$m percenként") })
                        }
                    }
                    Text(
                        if (active == 0) "Egy forrásnál sincs bekapcsolva az értesítés."
                        else "$active forrásnál aktív, ${vm.interval} percenként ellenőrzi.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ne zavarj", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Ebben az időszakban nem küld értesítést. Az időközben érkezett hírekről az időszak vége utáni ellenőrzéskor jön értesítés.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = vm.quiet.enabled,
                            onCheckedChange = { vm.changeQuiet(vm.quiet.copy(enabled = it)) })
                    }
                    if (vm.quiet.enabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { timeDialog = 0 }) {
                                Text("Mettől: ${QuietHours.fmt(vm.quiet.startMin)}")
                            }
                            OutlinedButton(onClick = { timeDialog = 1 }) {
                                Text("Meddig: ${QuietHours.fmt(vm.quiet.endMin)}")
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    Text("Források", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
            items(vm.sources, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.Bold)
                        Text(s.url, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (s.topic.isNotBlank())
                            Text(s.topic, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(checked = s.notify, onCheckedChange = { on ->
                            if (on) askNotifPermission()
                            vm.setNotify(s.id, on)
                        })
                        Text("Értesítés", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { toDelete = s }) { Icon(Icons.Default.Delete, "Törlés") }
                }
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { onAbout() }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, null)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Névjegy", style = MaterialTheme.typography.titleMedium)
                        Text("Verzió, GitHub, licenc, adatvédelem", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    timeDialog?.let { which ->
        TimeDialog(
            title = if (which == 0) "Ne zavarj – kezdete" else "Ne zavarj – vége",
            initialMin = if (which == 0) vm.quiet.startMin else vm.quiet.endMin,
            onDismiss = { timeDialog = null },
            onConfirm = { m ->
                vm.changeQuiet(if (which == 0) vm.quiet.copy(startMin = m) else vm.quiet.copy(endMin = m))
                timeDialog = null
            }
        )
    }

    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Forrás törlése") },
            text = { Text("Biztosan törlöd: ${s.name}?") },
            confirmButton = { TextButton(onClick = { vm.remove(s.id); toDelete = null }) { Text("Törlés") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Mégse") } }
        )
    }
}

// ======================= NÉVJEGY =======================

@Composable
private fun AboutSection(title: String, lines: List<String>) {
    Column(Modifier.padding(top = 20.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        lines.forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Névjegy") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") }
        })
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("RSS Hírek", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Verzió $version", style = MaterialTheme.typography.labelLarge)
            Text(
                "Privát RSS/Atom hírolvasó Androidra: több hírforrás tartalma egyetlen, kereshető és szűrhető hírfolyamban.",
                modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { openUrl(ctx, GITHUB_URL) }) { Text("GitHub") }
                OutlinedButton(onClick = { openUrl(ctx, "$GITHUB_URL/issues") }) { Text("Hibajelzés") }
            }
            Text(GITHUB_URL, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))

            AboutSection("Adatok", listOf(
                "Fejlesztő: @mszabi22",
                "Licenc: GNU General Public License v3.0",
                "Alkalmazásazonosító: hu.sleepy.hirek",
                "Android 8.0 (API 26) vagy újabb",
                "Kotlin, Jetpack Compose, Material 3"
            ))
            AboutSection("Főbb funkciók", listOf(
                "• Több RSS/Atom forrás egy hírfolyamban, dátum szerint rendezve",
                "• Keresés a címekben és kivonatokban, szűrés időszak szerint (elmúlt 1 óra, ma, tegnap, 7 és 30 nap, egyéni tartomány)",
                "• Témaszűrés érdeklődés szerint: kiválaszthatod, mely témák érdekelnek (pl. közlekedés), és melyeket nem (pl. sport)",
                "• Beépített katalógus magyar híroldalakkal; kézi hozzáadásnál elég az oldal címe, az RSS-t az app megkeresi",
                "• Hír elrejtése balra húzással (az elrejtett hír olvasottnak is számít), visszavonással és az elrejtettek újra megjelenítésével",
                "• A megnyitott hírek olvasottként jelennek meg",
                "• Értesítés kiválasztott csatornák új híreiről, 15, 30 vagy 60 perces ellenőrzéssel és időzíthető „Ne zavarj” móddal",
                "• A forráslista exportálása és importálása JSON fájlba"
            ))
            AboutSection("Adatvédelem", listOf(
                "• Nincs felhasználói fiók, saját szerver, reklám vagy elemzés",
                "• A források, az elrejtett és az olvasott hírek az app privát tárhelyén maradnak, a biztonsági mentés le van tiltva",
                "• Az app csak a felvett hírforrások felé kommunikál, kizárólag HTTPS-en",
                "• A cikkek a készülék böngészőjében nyílnak meg",
                "• Engedélyek: internet; az értesítésekhez értesítés küldése (Android 13-tól), előtér-szolgáltatás, automatikus indulás újraindítás után és rövid ébren tartás az ellenőrzés idejére. Ezeket csak akkor használja, ha bekapcsolod az értesítéseket"
            ))
            AboutSection("Ismert korlátok", listOf(
                "• Az értesítés nem szerveres push: az app a készüléken, időszakosan ellenőrzi a kiválasztott csatornákat, ezért az Android energiatakarékos módja miatt késhet; amíg be van kapcsolva, egy állandó értesítés látszik az értesítési sávban",
                "• Nincs beépített cikkolvasó, offline cikkarchívum vagy felhőszinkron",
                "• A katalógus oldalainak RSS-kínálata a szolgáltatóktól függ, és változhat"
            ))
        }
    }
}

// ======================= KATALÓGUS =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(vm: NewsVM, onBack: () -> Unit) {
    val groups = remember { CATALOG.groupBy { it.topic } }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Katalógus") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(12.dp)) {
            item {
                Text("Koppints egy oldalra a hozzáadáshoz, újra koppintva eltávolítod. Az RSS csatornát hozzáadáskor keresem meg.",
                    style = MaterialTheme.typography.bodySmall)
            }
            groups.forEach { (topic, list) ->
                item(key = "h-$topic") {
                    Text(topic, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                }
                items(list, key = { it.site }) { c ->
                    val added = vm.sources.any { it.site == c.site }
                    val busy = c.site in vm.pending
                    val err = vm.catalogErrors[c.site]
                    Column(Modifier.fillMaxWidth().clickable(enabled = !busy) { vm.toggleCatalog(c) }
                        .padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                Text(c.site.removePrefix("https://"), style = MaterialTheme.typography.bodySmall)
                            }
                            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else if (added) Icon(Icons.Default.Check, "Hozzáadva", tint = MaterialTheme.colorScheme.primary)
                        }
                        err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

// ======================= IDŐSZAK =======================

@Composable
fun PeriodDialog(current: Period, onPick: (Period) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Időszak") },
        text = {
            Column {
                Period.values().filter { it != Period.Custom }.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = current == p, onClick = { onPick(p) })
                        Text(p.label)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { onCustom() }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = current == Period.Custom, onClick = { onCustom() })
                    Text("Egyéni tartomány…")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Bezár") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RangeDialog(onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val st = rememberDateRangePickerState()
    fun toDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = st.selectedStartDateMillis != null,
                onClick = {
                    val s0 = st.selectedStartDateMillis
                    if (s0 != null) onPick(toDate(s0), toDate(st.selectedEndDateMillis ?: s0))
                }
            ) { Text("Rendben") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Mégse") } }
    ) {
        DateRangePicker(state = st, modifier = Modifier.height(500.dp))
    }
}

// ======================= IDŐPONT-VÁLASZTÓ =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initialMin: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val st = rememberTimePickerState(initialHour = initialMin / 60, initialMinute = initialMin % 60, is24Hour = true)
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(
                Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
                TimePicker(state = st)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Mégse") }
                    TextButton(onClick = { onConfirm(st.hour * 60 + st.minute) }) { Text("Rendben") }
                }
            }
        }
    }
}

// ======================= TÉMÁK (ÉRDEKLŐDÉSI KÖRÖK) =======================

@Composable
fun TopicsDialog(vm: NewsVM, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Témák") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Koppints egy témára: Mind → Érdekel → Nem érdekel. Ha van „Érdekel” téma, csak azokba tartozó híreket látsz. " +
                        "A „Nem érdekel” témák híreit elrejti, kivéve ha a hír egy érdekelt témába is tartozik. " +
                        "A besorolás kulcsszavak alapján történik, ezért nem tévedhetetlen.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp))
                Topics.all.forEach { t ->
                    val state = vm.topicState(t)
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.cycleTopic(t) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t, Modifier.weight(1f))
                        FilterChip(
                            selected = state != 0,
                            onClick = { vm.cycleTopic(t) },
                            label = { Text(when (state) { 1 -> "Érdekel"; 2 -> "Nem érdekel"; else -> "Mind" }) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (state == 2) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = if (state == 2) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        )
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = { vm.clearInterests() }) { Text("Mind törlése") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kész") } }
    )
}
