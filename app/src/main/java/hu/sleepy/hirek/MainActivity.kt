package hu.sleepy.hirek

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

enum class Screen { Feed, Sources, Catalog }

@Composable
fun App(vm: NewsVM = viewModel()) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) {
        var screen by rememberSaveable { mutableStateOf(Screen.Feed) }
        when (screen) {
            Screen.Feed -> FeedScreen(vm) { screen = Screen.Sources }
            Screen.Sources -> {
                BackHandler { screen = Screen.Feed }
                SourcesScreen(vm, onBack = { screen = Screen.Feed }, onCatalog = { screen = Screen.Catalog })
            }
            Screen.Catalog -> {
                BackHandler { screen = Screen.Sources }
                CatalogScreen(vm) { screen = Screen.Sources }
            }
        }
    }
}

// ======================= HÍREK =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(vm: NewsVM, onSources: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val list = vm.visible()
    val hiddenCount = vm.hiddenCount()
    var showPeriod by remember { mutableStateOf(false) }
    var showRange by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(title = { Text("Hírek") }, actions = {
                IconButton(onClick = { vm.refresh() }) { Icon(Icons.Default.Refresh, "Frissítés") }
                IconButton(onClick = onSources) { Icon(Icons.Default.Settings, "Források") }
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
                    if (vm.period != Period.All) "Nincs hír ebben az időszakban (${vm.periodLabel()}). Az időszak chipre koppintva szélesebbet is választhatsz."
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
                        onOpen = {
                            if (a.link.startsWith("https://") || a.link.startsWith("http://"))
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link)))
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

/** Jobbra húzással elrejthető hír. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleItem(a: Article, onOpen: () -> Unit, onHide: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.StartToEnd) { onHide(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text("Elrejt", fontWeight = FontWeight.Bold) }
        }
    ) {
        Card(Modifier.fillMaxWidth().clickable { onOpen() }) {
            Column(Modifier.padding(14.dp)) {
                Text(a.title, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val meta = buildString {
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

// ======================= FORRÁSOK =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesScreen(vm: NewsVM, onBack: () -> Unit, onCatalog: () -> Unit) {
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Source?>(null) }

    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }
    val exportL = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(ctx.contentResolver, uri)
    }
    val importL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFrom(ctx.contentResolver, uri)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(title = { Text("Források") }, navigationIcon = {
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
                    OutlinedButton(onClick = { exportL.launch("hirek-forrasok.json") }) { Text("Exportálás") }
                    OutlinedButton(onClick = { importL.launch(arrayOf("*/*")) }) { Text("Importálás") }
                }
                HorizontalDivider(Modifier.padding(top = 12.dp))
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
                    IconButton(onClick = { toDelete = s }) { Icon(Icons.Default.Delete, "Törlés") }
                }
            }
        }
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
