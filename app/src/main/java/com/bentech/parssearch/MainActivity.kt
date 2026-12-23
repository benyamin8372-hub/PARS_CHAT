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
import com.bentech.parssearch.data.SearchDocument
import com.bentech.parssearch.data.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

private const val DEFAULT_WEB_TEMPLATE = "https://www.google.com/search?q={query}"
private const val PREFS_NAME = "pars_search_settings"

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
        connected.value = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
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
    var showWebSettings by remember { mutableStateOf(false) }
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

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.IO) {
                        val originalName = getDisplayName(context, uri)
                        val title = originalName.substringBeforeLast('.', originalName)
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("خواندن فایل ممکن نشد.")
                        require(bytes.size <= 1_500_000) { "حجم فایل باید کمتر از ۱٫۵ مگابایت باشد." }
                        val body = String(bytes, StandardCharsets.UTF_8)
                        repository.addDocument(title, "فایل‌های من", body)
                    }
                }
                outcome.onSuccess {
                    refreshKey++
                    snackbar.showSnackbar("فایل با موفقیت به جست‌وجوی آفلاین اضافه شد.")
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "واردکردن فایل ناموفق بود.")
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFE2B95F),
            onPrimary = androidx.compose.ui.graphics.Color(0xFF211A0B),
            background = androidx.compose.ui.graphics.Color(0xFF0D1320),
            surface = androidx.compose.ui.graphics.Color(0xFF172235),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFF243148),
            secondary = androidx.compose.ui.graphics.Color(0xFF9FB5D5)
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
                                    if (connected) "● شبکه در دسترس" else "● حالت آفلاین",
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
                            TextButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/json")) }) {
                                Text("＋ افزودن فایل")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (query.isBlank()) {
                                        scope.launch { snackbar.showSnackbar("ابتدا عبارت جست‌وجو را وارد کن.") }
                                    } else if (!connected) {
                                        scope.launch {
                                            snackbar.showSnackbar("اتصال شبکه در دسترس نیست؛ نتایج محلی همچنان فعال‌اند.")
                                        }
                                    } else {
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

                        if (results.isEmpty()) {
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
                            }
                        }

                        Text(
                            "نسخه ۰٫۲ • داده‌های محلی روی دستگاه می‌مانند",
                            modifier = Modifier.fillMaxWidth(),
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
}

@Composable
private fun DocumentCard(
    document: SearchDocument,
    onOpen: () -> Unit,
    onBookmark: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(document.title, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Text(document.category, color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onBookmark) {
                    Text(if (document.bookmarked) "★ ذخیره‌شده" else "☆ ذخیره")
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                document.body.replace('\n', ' ').take(180) +
                    if (document.body.length > 180) "…" else "",
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                if (document.origin == "builtin") "دانشنامه داخلی" else "فایل واردشده",
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (savedOnly) "هنوز مطلبی نشان نشده است" else "نتیجه‌ای پیدا نشد",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            if (query.isBlank()) "با افزودن فایل‌های متنی، آرشیو آفلاین خودت را بساز."
            else "املای عبارت را بررسی کن یا مطلب موردنظر را به آرشیو اضافه کن.",
            color = MaterialTheme.colorScheme.secondary
        )
        TextButton(onClick = onShowAll) { Text("نمایش همه مطالب") }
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
