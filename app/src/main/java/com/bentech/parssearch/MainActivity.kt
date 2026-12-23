package com.bentech.parssearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class LocalArticle(val title: String, val category: String, val summary: String)

private val sampleArticles = listOf(
    LocalArticle("دانشنامه: منظومه شمسی", "دانشنامه", "منظومه شمسی شامل خورشید و اجرامی است که تحت گرانش آن حرکت می‌کنند."),
    LocalArticle("راهنمای کار در حالت آفلاین", "راهنما", "مطالبی که قبلاً در برنامه ذخیره شده‌اند، بدون اتصال اینترنت قابل جست‌وجو هستند."),
    LocalArticle("فناوری موتورهای جست‌وجو", "فناوری", "موتور جست‌وجو با گردآوری، نمایه‌سازی و رتبه‌بندی اطلاعات کار می‌کند."),
    LocalArticle("ایران: جغرافیا", "دانشنامه", "ایران کشوری در غرب آسیاست و از تنوع اقلیمی و جغرافیایی برخوردار است.")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ParsSearchApp() }
    }
}

@Composable
private fun ParsSearchApp() {
    var query by remember { mutableStateOf("") }
    val results = remember(query) {
        if (query.isBlank()) emptyList()
        else sampleArticles.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.summary.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFE0B65A),
            background = androidx.compose.ui.graphics.Color(0xFF101522),
            surface = androidx.compose.ui.graphics.Color(0xFF1A2232)
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(52.dp))
                Text("PARS", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("جست‌وجو، حتی بدون اینترنت", color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(28.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("دنبال چه چیزی می‌گردی؟") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (query.isBlank()) "برای جست‌وجو، یک عبارت وارد کن"
                    else "نتایج آفلاین: ${results.size}",
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(results) { article ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(article.title, fontWeight = FontWeight.Bold)
                                Text(article.category, color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(6.dp))
                                Text(article.summary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("نسخه آزمایشی ۰.۱.۰ • جست‌وجوی محلی", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
