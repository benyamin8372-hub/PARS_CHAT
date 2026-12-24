package com.bentech.parssearch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bentech.parssearch.data.ArchiveEntry
import com.bentech.parssearch.data.ArchiveTransferCodec
import com.bentech.parssearch.data.RemoteDocument
import com.bentech.parssearch.data.RemoteSearchClient
import com.bentech.parssearch.data.RemoteSearchResult
import com.bentech.parssearch.data.SearchDocument
import com.bentech.parssearch.data.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

private const val DEFAULT_WEB_TEMPLATE = "https://www.google.com/search?q={query}"
private const val DEFAULT_CLOUD_SEARCH_TEMPLATE = "https://pars-search-gateway.benyamin8372.workers.dev/search?q={query}"
private const val PREFS_NAME = "pars_search_settings"
private const val MAX_TEXT_IMPORT_BYTES = 1_500_000

class MainActivity : ComponentActivity() {
    private val connected = mutableStateOf(false)
    private lateinit var connectivityManager: ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateConnectionState()
        override fun onLost(network: Network) = updateConnectionState()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            updateConnectionState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        updateConnectionState()
        setContent {
            ParsSearchApp(
                repository = SearchRepository(applicationContext),
                connected = connected.value
            )
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
            // The initial connectivity snapshot remains available.
        }
        updateConnectionState()
    }

    override fun onStop() {
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
            // Callback may not have been registered.
        }
        super.onStop()
    }

    private fun updateConnectionState() {
        val network = connectivityManager.activeNetwork
        val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) }
        connected.value = network != null && capabilities != null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParsSearchApp(repository: SearchRepository, connected: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    var savedOnly by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<SearchDocument>>(emptyList()) }
    var selected by remember { mutableStateOf<SearchDocument?>(null) }
    var selectedRemote by remember { mutableStateOf<RemoteDocument?>(null) }
    var showWebSettings by remember { mutableStateOf(false) }
    var showNodeSettings by remember { mutableStateOf(false) }
    var nodeTemplate by remember {
        mutableStateOf(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("node_template", DEFAULT_CLOUD_SEARCH_TEMPLATE) ?: DEFAULT_CLOUD_SEARCH_TEMPLATE
        )
    }
    var nodeTemplateDraft by remember { mutableStateOf(nodeTemplate) }
    var remoteResults by remember { mutableStateOf<List<RemoteSearchResult>>(emptyList()) }
    var remoteLoading by remember { mutableStateOf(false) }
    var remoteQuery by remember { mutableStateOf("") }
    var webTemplate by remember {
        mutableStateOf(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("web_template", DEFAULT_WEB_TEMPLATE) ?: DEFAULT_WEB_TEMPLATE
        )
    }
    var templateDraft by remember { mutableStateOf(webTemplate) }

    LaunchedEffect(query, savedOnly, refreshKey) {
        results = withContext(Dispatchers.IO) { repository.search(query, savedOnly) }
    }
    LaunchedEffect(query) {
        remoteResults = emptyList()
        remoteQuery = ""
    }

    val performCloudSearch: () -> Unit = {
        val requestedQuery = query.trim()
        if (requestedQuery.isBlank()) {
            scope.launch { snackbar.showSnackbar("اول عبارت جست‌وجو را بنویس.") }
        } else if (nodeTemplate.isBlank()) {
            nodeTemplateDraft = nodeTemplate
            showNodeSettings = true
        } else {
            scope.launch {
                remoteLoading = true
                val outcome = runCatching {
                    withContext(Dispatchers.IO) {
                        RemoteSearchClient.search(nodeTemplate, requestedQuery)
                    }
                }
                remoteLoading = false
                if (query.trim() == requestedQuery) {
                    outcome.onSuccess { found ->
                        remoteResults = found
                        remoteQuery = requestedQuery
                        if (found.isEmpty()) {
                            snackbar.showSnackbar("برای این عبارت نتیجه‌ای از وب دریافت نشد.")
                        }
                    }.onFailure {
                        remoteResults = emptyList()
                        snackbar.showSnackbar(it.message ?: "ارتباط با موتور جست‌وجوی آنلاین ناموفق بود.")
                    }
                }
            }
        }
    }

    var pendingRestore by remember { mutableStateOf<List<ArchiveEntry>?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.IO) {
                        val originalName = getDisplayName(context, uri)
                        val title = originalName.substringBeforeLast('.', originalName)
                        val body = readUriText(context, uri, MAX_TEXT_IMPORT_BYTES)
                        repository.addDocument(title, "فایل‌های من", body)
                    }
                }
                outcome.onSuccess {
                    refreshKey++
                    snackbar.showSnackbar("فایل به آرشیو آفلاین اضافه شد.")
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "واردکردن فایل ناموفق بود.")
                }
            }
        }
    }

    val transferImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.IO) {
                        ArchiveTransferCodec.decode(
                            readUriText(context, uri, ArchiveTransferCodec.MAX_FILE_BYTES)
                        )
                    }
                }
                outcome.onSuccess { transfer ->
                    if (transfer.isBackup) {
                        pendingRestore = transfer.entries
                    } else {
                        val added = withContext(Dispatchers.IO) {
                            repository.importKnowledgePack(transfer.entries)
                        }
                        refreshKey++
                        snackbar.showSnackbar("$added مطلب جدید از بسته دانش افزوده شد.")
                    }
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "فایل قابل‌شناسایی نیست.")
                }
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.IO) {
                        val json = ArchiveTransferCodec.encodeBackup(repository.exportEntries())
                        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                            output.write(json.toByteArray(StandardCharsets.UTF_8))
                        } ?: error("ساخت فایل پشتیبان ممکن نشد.")
                    }
                }
                outcome.onSuccess {
                    snackbar.showSnackbar("پشتیبان آرشیو ذخیره شد.")
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "ساخت پشتیبان ناموفق بود.")
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF78DCCB),
            onPrimary = Color(0xFF062B2A),
            primaryContainer = Color(0xFF173E46),
            onPrimaryContainer = Color(0xFFBDF7EA),
            secondary = Color(0xFFB4C7DC),
            tertiary = Color(0xFFEAC477),
            background = Color(0xFF08111F),
            surface = Color(0xFF111E30),
            surfaceVariant = Color(0xFF1A2B41),
            outline = Color(0xFF40556C)
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbar) },
                containerColor = MaterialTheme.colorScheme.background
            ) { padding ->
                if (selected != null) {
                    DocumentDetail(
                        document = selected!!,
                        onBack = { selected = null },
                        onBookmark = {
                            scope.launch(Dispatchers.IO) { repository.toggleBookmark(it.id) }
                            selected = selected!!.copy(bookmarked = !selected!!.bookmarked)
                            refreshKey++
                        },
                        onDelete = {
                            scope.launch(Dispatchers.IO) { repository.deleteDocument(it.id) }
                            selected = null
                            refreshKey++
                        }
                    )
                } else if (selectedRemote != null) {
                    RemoteDocumentDetail(
                        document = selectedRemote!!,
                        onBack = { selectedRemote = null },
                        onSave = { remote ->
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        repository.addDocument(
                                            remote.title,
                                            remote.category,
                                            remote.body + "\n\nنشانی منبع: " + remote.url
                                        )
                                    }
                                }
                                selectedRemote = null
                                result.onSuccess {
                                    refreshKey++
                                    snackbar.showSnackbar("مطلب شبکه برای مطالعه آفلاین ذخیره شد.")
                                }.onFailure {
                                    snackbar.showSnackbar(it.message ?: "ذخیره مطلب ناموفق بود.")
                                }
                            }
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("PARS SEARCH", style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold)
                                Text("جست‌وجوی ترکیبی، با هسته آفلاین",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary)
                            }
                            Surface(
                                color = if (connected) androidx.compose.ui.graphics.Color(0xFF173B32)
                                else androidx.compose.ui.graphics.Color(0xFF49351B),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    if (connected) "● شبکه شناسایی شد" else "● بدون شبکه",
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("جست‌وجو در دانشنامه و فایل‌ها") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    TextButton(onClick = { query = "" }) { Text("پاک") }
                                }
                            }
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !savedOnly,
                                onClick = { savedOnly = false },
                                label = { Text("همه مطالب") }
                            )
                            FilterChip(
                                selected = savedOnly,
                                onClick = { savedOnly = true },
                                label = { Text("نشان‌شده‌ها") }
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { importLauncher.launch(arrayOf("text/*")) }) {
                                Text("＋ افزودن فایل")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(onClick = {
                                backupExportLauncher.launch("PARS-Search-backup.json")
                            }) { Text("تهیه پشتیبان") }
                            TextButton(onClick = {
                                transferImportLauncher.launch(arrayOf("application/json", "*/*"))
                            }) { Text("بازیابی / بسته دانش") }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (query.isBlank()) {
                                        scope.launch { snackbar.showSnackbar("ابتدا عبارت جست‌وجو را وارد کن.") }
                                    } else if (nodeTemplate.isBlank()) {
                                        nodeTemplateDraft = nodeTemplate
                                        showNodeSettings = true
                                    } else {
                                        val requestedQuery = query
                                        scope.launch {
                                            remoteLoading = true
                                            val outcome = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    RemoteSearchClient.search(nodeTemplate, requestedQuery)
                                                }
                                            }
                                            remoteLoading = false
                                            if (query == requestedQuery) {
                                                outcome.onSuccess { found ->
                                                    remoteResults = found
                                                    remoteQuery = requestedQuery
                                                    if (found.isEmpty()) {
                                                        snackbar.showSnackbar("در سرویس شبکه نتیجه‌ای پیدا نشد.")
                                                    }
                                                }.onFailure {
                                                    snackbar.showSnackbar(
                                                        it.message ?: "ارتباط با موتور جست‌وجوی آنلاین ناموفق بود."
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !remoteLoading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(if (remoteLoading) "در حال جست‌وجو…" else "جست‌وجو در شبکه محلی")
                            }
                            OutlinedButton(
                                onClick = {
                                    nodeTemplateDraft = nodeTemplate
                                    showNodeSettings = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("تنظیم جست‌وجوی ابری") }
                        }
                        if (remoteLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (query.isBlank()) {
                                        scope.launch { snackbar.showSnackbar("ابتدا عبارت جست‌وجو را وارد کن.") }
                                    } else {
                                        // Open the configured endpoint even on local-only networks.
                                        val target = webTemplate.replace("{query}", Uri.encode(query))
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                        } catch (_: ActivityNotFoundException) {
                                            scope.launch { snackbar.showSnackbar("مرورگری برای بازکردن جست‌وجو پیدا نشد.") }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("جست‌وجو در وب") }

                            OutlinedButton(
                                onClick = {
                                    templateDraft = webTemplate
                                    showWebSettings = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("تنظیم موتور وب") }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (query.isBlank()) "مطالب موجود روی دستگاه"
                                else "نتایج جست‌وجوی محلی",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(results.size.toString() + " نتیجه",
                                color = MaterialTheme.colorScheme.secondary,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(8.dp))

                        if (results.isEmpty() && remoteResults.isEmpty()) {
                            EmptyState(
                                savedOnly = savedOnly,
                                query = query,
                                onShowAll = { savedOnly = false; query = "" }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                                contentPadding = PaddingValues(bottom = 14.dp)
                            ) {
                                items(results, key = { it.id }) { doc ->
                                    DocumentCard(
                                        document = doc,
                                        onOpen = { selected = doc },
                                        onBookmark = {
                                            scope.launch(Dispatchers.IO) { repository.toggleBookmark(doc.id) }
                                            refreshKey++
                                        }
                                    )
                                }
                                if (remoteResults.isNotEmpty()) {
                                    item {
                                        Text(
                                            "نتایج جست‌وجوی آنلاین برای «$remoteQuery»",
                                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    items(remoteResults, key = { "node-${it.url}" }) { remote ->
                                        RemoteResultCard(
                                            result = remote,
                                            onOpen = {
                                                if (remote.external) {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(remote.url))
                                                        )
                                                    }.onFailure {
                                                        scope.launch {
                                                            snackbar.showSnackbar("بازکردن پیوند ناموفق بود.")
                                                        }
                                                    }
                                                } else {
                                                    scope.launch {
                                                        remoteLoading = true
                                                        val outcome = runCatching {
                                                            withContext(Dispatchers.IO) {
                                                                RemoteSearchClient.fetchDocument(remote.url)
                                                            }
                                                        }
                                                        remoteLoading = false
                                                        outcome.onSuccess { selectedRemote = it }
                                                            .onFailure {
                                                                snackbar.showSnackbar(
                                                                    it.message ?: "بازکردن مطلب شبکه ناموفق بود."
                                                                )
                                                            }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            "نسخه ۰٫۶ • جست‌وجوی آفلاین و ابری",
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF173E46),
                                border = BorderStroke(1.dp, Color(0xFF32636B))
                            ) {
                                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                    Text("پ", color = Color(0xFFBDF7EA),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Black)
                                }
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("PARS", style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                                Text("موتور جست‌وجوی هوشمند",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary)
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (connected) Color(0xFF153B38) else Color(0xFF352C20),
                                border = BorderStroke(1.dp,
                                    if (connected) Color(0xFF28675E) else Color(0xFF6A5532))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(7.dp).background(
                                        if (connected) Color(0xFF78DCCB) else Color(0xFFEAC477),
                                        CircleShape
                                    ))
                                    Text(
                                        if (connected) "اتصال موجود" else "آفلاین",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (connected) Color(0xFFBDF7EA) else Color(0xFFF2D49D)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF153B47), Color(0xFF1B3150), Color(0xFF302B50))
                                    )
                                )
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("دنبال چه چیزی می‌گردی؟",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White)
                                    Text("وب را جست‌وجو کن؛ آرشیوت همیشه همراهت است.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFC3D5E8))
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0x22FFFFFF),
                                    border = BorderStroke(1.dp, Color(0x3378DCCB))
                                ) {
                                    Text("۰٫۶", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        color = Color(0xFFBDF7EA),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("جست‌وجوی هر موضوعی…") },
                                leadingIcon = {
                                    Text("⌕", color = Color(0xFFBDF7EA),
                                        style = MaterialTheme.typography.headlineMedium)
                                },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        TextButton(onClick = { query = "" }) {
                                            Text("پاک", color = Color(0xFFBDF7EA))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(17.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    keyboard?.hide()
                                    performCloudSearch()
                                }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedContainerColor = Color(0xFF10283A),
                                    unfocusedContainerColor = Color(0xFF10283A),
                                    focusedBorderColor = Color(0xFF78DCCB),
                                    unfocusedBorderColor = Color(0x665E93A0),
                                    focusedPlaceholderColor = Color(0xFF9BB6C8),
                                    unfocusedPlaceholderColor = Color(0xFF9BB6C8),
                                    cursorColor = Color(0xFF78DCCB)
                                )
                            )
                            Button(
                                onClick = {
                                    keyboard?.hide()
                                    performCloudSearch()
                                },
                                enabled = !remoteLoading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF78DCCB),
                                    contentColor = Color(0xFF062B2A)
                                )
                            ) {
                                if (remoteLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(19.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF062B2A)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Text("در حال جست‌وجو…", fontWeight = FontWeight.Bold)
                                } else {
                                    Text("جست‌وجو با PARS  ↗", fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                "جست‌وجوی آنلاین از طریق درگاه ابری • آرشیو محلی بدون اینترنت",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB7CBDC)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !savedOnly,
                                onClick = { savedOnly = false },
                                label = { Text("همه مطالب") },
                                shape = RoundedCornerShape(13.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilterChip(
                                selected = savedOnly,
                                onClick = { savedOnly = true },
                                label = { Text("نشان‌شده‌ها") },
                                shape = RoundedCornerShape(13.dp)
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { importLauncher.launch(arrayOf("text/*")) }) {
                                Text("＋ فایل جدید", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { backupExportLauncher.launch("PARS-Search-backup.json") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
                            ) { Text("پشتیبان‌گیری", style = MaterialTheme.typography.labelMedium) }
                            OutlinedButton(
                                onClick = { transferImportLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
                            ) { Text("بازیابی / بسته دانش", style = MaterialTheme.typography.labelMedium) }
                            OutlinedButton(
                                onClick = {
                                    nodeTemplateDraft = nodeTemplate
                                    showNodeSettings = true
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
                            ) { Text("تنظیمات", style = MaterialTheme.typography.labelMedium) }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    if (query.isBlank()) "آرشیو و مطالب تو" else "نتایج آرشیو آفلاین",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("جست‌وجوی سریع در محتوای ذخیره‌شده روی دستگاه",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary)
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF1A2B41)) {
                                Text("${results.size} مطلب",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    color = MaterialTheme.colorScheme.secondary,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (results.isEmpty() && remoteResults.isEmpty()) {
                                EmptyState(
                                    savedOnly = savedOnly,
                                    query = query,
                                    onShowAll = { savedOnly = false; query = "" }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                    if (results.isNotEmpty()) {
                                        item {
                                            Text("داخل آرشیو آفلاین",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(top = 4.dp))
                                        }
                                    }
                                    items(results, key = { it.id }) { doc ->
                                        DocumentCard(
                                            document = doc,
                                            onOpen = { selected = doc },
                                            onBookmark = {
                                                scope.launch(Dispatchers.IO) {
                                                    repository.toggleBookmark(doc.id)
                                                }
                                                refreshKey++
                                            }
                                        )
                                    }
                                    if (remoteResults.isNotEmpty()) {
                                        item {
                                            Text(
                                                "نتایج وب برای «$remoteQuery»",
                                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        items(remoteResults, key = { "web-${it.url}" }) { remote ->
                                            RemoteResultCard(
                                                result = remote,
                                                onOpen = {
                                                    if (remote.external) {
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(Intent.ACTION_VIEW, Uri.parse(remote.url))
                                                            )
                                                        }.onFailure {
                                                            scope.launch {
                                                                snackbar.showSnackbar("بازکردن پیوند ناموفق بود.")
                                                            }
                                                        }
                                                    } else {
                                                        scope.launch {
                                                            remoteLoading = true
                                                            val outcome = runCatching {
                                                                withContext(Dispatchers.IO) {
                                                                    RemoteSearchClient.fetchDocument(remote.url)
                                                                }
                                                            }
                                                            remoteLoading = false
                                                            outcome.onSuccess { selectedRemote = it }
                                                                .onFailure {
                                                                    snackbar.showSnackbar(
                                                                        it.message ?: "بازکردن مطلب شبکه ناموفق بود."
                                                                    )
                                                                }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            "PARS SEARCH  •  نسخه ۰٫۶",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }

    if (showWebSettings) {
        AlertDialog(
            onDismissRequest = { showWebSettings = false },
            title = { Text("تنظیم موتور جست‌وجوی وب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("نشانی باید شامل {query} باشد؛ عبارت جست‌وجو هنگام بازکردن وب جایگزین می‌شود.")
                    OutlinedTextField(
                        value = templateDraft,
                        onValueChange = { templateDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        label = { Text("الگوی نشانی") }
                    )
                    Text("نمونه: https://example.com/search?q={query}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = Uri.parse(templateDraft.trim())
                    val valid = templateDraft.contains("{query}") &&
                        (parsed.scheme == "https" || parsed.scheme == "http") &&
                        parsed.host != null
                    if (valid) {
                        webTemplate = templateDraft.trim()
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString("web_template", webTemplate).apply()
                        showWebSettings = false
                    } else {
                        scope.launch { snackbar.showSnackbar("نشانی معتبر نیست یا جای {query} در آن خالی است.") }
                    }
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { showWebSettings = false }) { Text("انصراف") }
            }
        )
    }

    if (showNodeSettings) {
        AlertDialog(
            onDismissRequest = { showNodeSettings = false },
            title = { Text("تنظیم جست‌وجوی آنلاین PARS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("نشانی درگاه ابری PARS باید مسیر /search و پارامتر q را با {query} دریافت کند.")
                    OutlinedTextField(
                        value = nodeTemplateDraft,
                        onValueChange = { nodeTemplateDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        label = { Text("درگاه جست‌وجوی ابری PARS") },
                        placeholder = { Text("https://YOUR-WORKER.workers.dev/search?q={query}") }
                    )
                    Text(
                        "از نشانی HTTPS مربوط به Cloudflare Worker استفاده کن. عبارت جست‌وجو برای ارائه‌دهنده عمومی SearXNG ارسال می‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val validation = runCatching {
                        RemoteSearchClient.validateTemplate(nodeTemplateDraft.trim())
                    }
                    validation.onSuccess {
                        nodeTemplate = nodeTemplateDraft.trim()
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString("node_template", nodeTemplate).apply()
                        showNodeSettings = false
                    }.onFailure {
                        scope.launch {
                            snackbar.showSnackbar(it.message ?: "نشانی درگاه جست‌وجو معتبر نیست.")
                        }
                    }
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { showNodeSettings = false }) { Text("انصراف") }
            }
        )
    }

    if (pendingRestore != null) {
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("بازیابی نسخه پشتیبان؟") },
            text = {
                Text(
                    "این فایل شامل ${pendingRestore!!.size} مطلب است. " +
                        "بازیابی، آرشیو فعلی این دستگاه را با محتوای نسخه پشتیبان جایگزین می‌کند. " +
                        "پیش از ادامه، از داده‌های فعلی پشتیبان بگیر."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val entries = pendingRestore ?: return@TextButton
                    scope.launch {
                        val result = runCatching {
                            withContext(Dispatchers.IO) { repository.restoreBackup(entries) }
                        }
                        pendingRestore = null
                        result.onSuccess {
                            refreshKey++
                            savedOnly = false
                            query = ""
                            snackbar.showSnackbar("بازیابی نسخه پشتیبان کامل شد.")
                        }.onFailure {
                            snackbar.showSnackbar(it.message ?: "بازیابی ناموفق بود.")
                        }
                    }
                }) { Text("جایگزینی و بازیابی") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun DocumentCard(
    document: SearchDocument,
    onOpen: () -> Unit,
    onBookmark: () -> Unit
) {
    val cardShape = RoundedCornerShape(19.dp)
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF273B53), cardShape)
            .clickable(onClick = onOpen),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E30))
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF173E46)) {
                    Text(document.category,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        color = Color(0xFFBDF7EA),
                        style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onBookmark,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text(if (document.bookmarked) "★ ذخیره‌شده" else "☆ ذخیره",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (document.bookmarked) Color(0xFFEAC477)
                        else MaterialTheme.colorScheme.secondary)
                }
            }
            Text(document.title, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium, color = Color(0xFFF1F5FA))
            Text(
                document.body.replace('\n', ' ').take(180) +
                    if (document.body.length > 180) "…" else "",
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFA8B9CC)
            )
            Text(
                if (document.origin == "builtin") "● دانشنامه داخلی" else "● فایل واردشده",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF7890A8)
            )
        }
    }
}

@Composable
private fun RemoteResultCard(result: RemoteSearchResult, onOpen: () -> Unit) {
    val cardShape = RoundedCornerShape(19.dp)
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF2B4560), cardShape)
            .clickable(onClick = onOpen),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14243A))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (result.category.isNotBlank()) {
                    Text(result.category.uppercase(), style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF78DCCB))
                }
                Text(result.title, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium, color = Color(0xFFF1F5FA))
                if (result.snippet.isNotBlank()) {
                    Text(result.snippet, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = Color(0xFFB1C1D2))
                }
                if (result.source.isNotBlank()) {
                    Text(result.source, style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF7890A8))
                }
            }
            Surface(shape = CircleShape, color = Color(0xFF1B4147)) {
                Box(Modifier.size(35.dp), contentAlignment = Alignment.Center) {
                    Text("↗", color = Color(0xFFBDF7EA),
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun RemoteDocumentDetail(
    document: RemoteDocument,
    onBack: () -> Unit,
    onSave: (RemoteDocument) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        TextButton(onClick = onBack) { Text("← بازگشت به نتایج") }
        Spacer(Modifier.height(12.dp))
        Text(document.category, color = MaterialTheme.colorScheme.primary)
        Text(document.title, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        if (document.source.isNotBlank()) {
            Text(document.source, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onSave(document) }, shape = RoundedCornerShape(14.dp)) {
            Text("ذخیره برای مطالعه آفلاین")
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(document.body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun DocumentDetail(
    document: SearchDocument,
    onBack: () -> Unit,
    onBookmark: (SearchDocument) -> Unit,
    onDelete: (SearchDocument) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        TextButton(onClick = onBack) { Text("← بازگشت به جست‌وجو") }
        Spacer(Modifier.height(12.dp))
        Text(document.category, color = MaterialTheme.colorScheme.primary)
        Text(document.title, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onBookmark(document) }) {
                Text(if (document.bookmarked) "حذف از نشان‌شده‌ها" else "ذخیره مطلب")
            }
            OutlinedButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, document.title)
                    putExtra(Intent.EXTRA_TEXT, document.title + "\n\n" + document.body)
                }
                context.startActivity(Intent.createChooser(send, "اشتراک‌گذاری مطلب"))
            }) { Text("اشتراک‌گذاری") }
            if (document.origin != "builtin") {
                TextButton(onClick = { onDelete(document) }) { Text("حذف") }
            }
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(document.body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun EmptyState(savedOnly: Boolean, query: String, onShowAll: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Surface(shape = CircleShape, color = Color(0xFF172E42),
            border = BorderStroke(1.dp, Color(0xFF2B5362))) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                Text(if (savedOnly) "☆" else "⌕", color = Color(0xFF78DCCB),
                    style = MaterialTheme.typography.displaySmall)
            }
        }
        Text(
            when {
                savedOnly -> "هنوز مطلبی نشان نشده"
                query.isBlank() -> "جست‌وجو را از اینجا شروع کن"
                else -> "نتیجه‌ای در آرشیو پیدا نشد"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFEAF1F8)
        )
        Text(
            when {
                savedOnly -> "با علامت ستاره مطالب دلخواهت را اینجا نگه دار."
                query.isBlank() -> "عبارتت را بنویس تا هم وب و هم آرشیو آفلاین بررسی شوند."
                else -> "می‌توانی جست‌وجوی آنلاین را انجام بدهی یا فایل تازه‌ای به آرشیو اضافه کنی."
            },
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        if (savedOnly || query.isNotBlank()) {
            TextButton(onClick = onShowAll) { Text("نمایش همه مطالب") }
        }
    }
}

private fun getDisplayName(context: Context, uri: Uri): String {
    var name = "مطلب واردشده"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        }
    return name
}


private fun readUriText(context: Context, uri: Uri, maxBytes: Int): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("خواندن فایل ممکن نیست.")
    return input.use { stream -> readLimited(stream, maxBytes) }
}

private fun readLimited(input: InputStream, maxBytes: Int): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "حجم فایل از حد مجاز بیشتر است." }
        output.write(buffer, 0, count)
    }
    return String(output.toByteArray(), StandardCharsets.UTF_8)
}
