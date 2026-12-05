package dev.hub.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    /** A link shared from another app, waiting to be shown in the Add dialog. */
    private var incoming by mutableStateOf<SharedLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the same intent comes back; only read it on a fresh start.
        if (savedInstanceState == null) readShare(intent)
        val store = SiteStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                HubApp(store, incoming = incoming, onIncomingHandled = { incoming = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShare(intent)
    }

    private fun readShare(shared: Intent?) {
        val i = shared ?: return
        if (i.action != Intent.ACTION_SEND) return
        val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val subject = (i.getCharSequenceExtra(Intent.EXTRA_SUBJECT) ?: i.getCharSequenceExtra(Intent.EXTRA_TITLE))?.toString()
        val link = extractSharedLink(text, subject)
        if (link == null) {
            Toast.makeText(this, "No link found in what you shared", Toast.LENGTH_SHORT).show()
        } else {
            incoming = link
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubApp(store: SiteStore, incoming: SharedLink?, onIncomingHandled: () -> Unit) {
    val ctx = LocalContext.current
    var sites by remember { mutableStateOf(store.load()) }
    var query by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Site?>(null) }
    var deleting by remember { mutableStateOf<Site?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var prefill by remember { mutableStateOf<SharedLink?>(null) }
    var sort by remember { mutableStateOf(store.loadSort()) }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            prefill = incoming
            showSettings = false
            adding = true
            onIncomingHandled()
        }
    }

    fun commit(updated: List<Site>) {
        sites = updated
        store.save(updated)
    }

    fun open(site: Site) {
        val opened = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site.url)))
        }.isSuccess
        if (opened) {
            commit(sites.map {
                if (it.id == site.id) it.copy(lastVisited = System.currentTimeMillis(), visits = it.visits + 1) else it
            })
        }
    }

    if (showSettings) {
        SettingsScreen(
            sites = sites,
            onImported = { list ->
                val r = mergeSites(sites, list, System.currentTimeMillis())
                commit(r.sites)
                r
            },
            onBack = { showSettings = false },
        )
        return
    }

    val q = query.trim()
    val shown = sortSites(
        sites.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true) },
        sort,
    )
    val now = System.currentTimeMillis()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hub") },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add site")
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search sites") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SortMode.entries.forEach { m ->
                    FilterChip(
                        selected = sort == m,
                        onClick = { sort = m; store.saveSort(m) },
                        label = { Text(m.label) },
                    )
                }
            }
            if (shown.isEmpty()) {
                Text(
                    text = if (sites.isEmpty()) "No sites yet. Tap + to add your first one." else "No site matches your search.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(shown, key = { it.id }) { site ->
                        SiteCard(
                            site = site,
                            now = now,
                            onOpen = { open(site) },
                            onPin = { commit(sites.map { if (it.id == site.id) it.copy(pinned = !it.pinned) else it }) },
                            onEdit = { editing = site },
                            onDelete = { deleting = site },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        SiteDialog(
            initial = null,
            prefillUrl = prefill?.url ?: "",
            prefillName = prefill?.name ?: "",
            onDismiss = { adding = false; prefill = null },
            onSave = { name, url ->
                if (sites.any { urlKey(it.url) == urlKey(url) }) {
                    Toast.makeText(ctx, "Already in Hub", Toast.LENGTH_SHORT).show()
                } else {
                    commit(sites + Site(id = System.currentTimeMillis(), name = name, url = url))
                }
                adding = false
                prefill = null
            },
        )
    }
    editing?.let { target ->
        SiteDialog(
            initial = target,
            onDismiss = { editing = null },
            onSave = { name, url ->
                commit(sites.map { if (it.id == target.id) it.copy(name = name, url = url) else it })
                editing = null
            },
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete site?") },
            text = { Text("\"${target.name}\" will be removed from Hub.") },
            confirmButton = {
                TextButton(onClick = {
                    commit(sites.filter { it.id != target.id })
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteCard(site: Site, now: Long, onOpen: () -> Unit, onPin: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(name = site.name, seed = hostOf(site.url))
            Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        site.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (site.pinned) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "Pinned",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    hostOf(site.url),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (site.lastVisited <= 0L) "Not visited yet"
                    else "Last visited: ${relativeTime(now, site.lastVisited).replaceFirstChar { it.lowercase() }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (site.pinned) "Unpin" else "Pin") }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
fun Avatar(name: String, seed: String) {
    val palette = listOf(
        Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEF4444),
        Color(0xFF8B5CF6), Color(0xFF14B8A6), Color(0xFFEC4899),
    )
    val color = palette[Math.floorMod(seed.hashCode(), palette.size)]
    Box(Modifier.size(44.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            text = name.trim().firstOrNull()?.uppercase() ?: "?",
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun SiteDialog(
    initial: Site?,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String) -> Unit,
    prefillUrl: String = "",
    prefillName: String = "",
) {
    var url by remember { mutableStateOf(initial?.url ?: prefillUrl) }
    var name by remember { mutableStateOf(initial?.name ?: prefillName) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add site" else "Edit site") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; problem = null },
                    label = { Text("Link") },
                    placeholder = { Text("github.com") },
                    singleLine = true,
                    isError = problem != null,
                    supportingText = { problem?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clean = normalizeUrl(url)
                if (clean == null) {
                    problem = "Enter a valid link, like github.com"
                } else {
                    onSave(name.trim().ifEmpty { hostOf(clean) }, clean)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(sites: List<Site>, onImported: (List<Site>) -> MergeResult, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                requireNotNull(ctx.contentResolver.openOutputStream(uri)).use {
                    it.write(SiteJson.exportJson(sites).toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            Toast.makeText(ctx, if (ok) "Exported ${sites.size} sites" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = runCatching { ctx.contentResolver.openInputStream(uri)?.use { readLimited(it, 2_000_000) } }.getOrNull()
            val list = bytes?.let { SiteJson.importJson(String(it, Charsets.UTF_8)) }
            if (list == null) {
                Toast.makeText(ctx, "That file is not a Hub export", Toast.LENGTH_LONG).show()
            } else {
                val r = onImported(list)
                val extra = if (r.skipped > 0) " (${r.skipped} skipped)" else ""
                Toast.makeText(ctx, "Imported ${r.added} sites$extra", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SettingsSection("Data")
                ListItem(
                    headlineContent = { Text("Export sites") },
                    supportingContent = { Text("Save all your sites to a JSON file you can keep or move to another phone.") },
                    modifier = Modifier.heightIn(min = 56.dp).clickable { exporter.launch(exportFileName(System.currentTimeMillis())) },
                )
                ListItem(
                    headlineContent = { Text("Import sites") },
                    supportingContent = { Text("Add sites from a Hub JSON file. Links you already have are not duplicated.") },
                    modifier = Modifier.heightIn(min = 56.dp).clickable { importer.launch(arrayOf("*/*")) },
                )
                SettingsSection("About")
                ListItem(
                    headlineContent = { Text("Version") },
                    supportingContent = { Text(version) },
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("from", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(
                    "Novyra",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}
