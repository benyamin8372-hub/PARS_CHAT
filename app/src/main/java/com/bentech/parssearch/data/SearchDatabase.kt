package com.bentech.parssearch.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SearchDocument(
    val id: Long,
    val title: String,
    val category: String,
    val body: String,
    val bookmarked: Boolean,
    val createdAt: Long,
    val origin: String,
    val score: Int = 0
)

class SearchDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "pars_search.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE documents (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL,
                body TEXT NOT NULL,
                searchable TEXT NOT NULL,
                bookmarked INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                origin TEXT NOT NULL DEFAULT 'builtin'
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_documents_created ON documents(created_at DESC)")
        createSearchIndex(db)
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createSearchIndex(db)
            indexExistingDocuments(db)
        }
    }

    private fun createSearchIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS documents_fts " +
                "USING fts4(doc_id, title, category, body, notindexed=doc_id)"
        )
    }

    private fun indexExistingDocuments(db: SQLiteDatabase) {
        db.delete("documents_fts", null, null)
        db.query(
            "documents",
            arrayOf("id", "title", "category", "body"),
            null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                insertSearchIndex(
                    db,
                    cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    cursor.getString(cursor.getColumnIndexOrThrow("title")),
                    cursor.getString(cursor.getColumnIndexOrThrow("category")),
                    cursor.getString(cursor.getColumnIndexOrThrow("body"))
                )
            }
        }
    }

    private fun seed(db: SQLiteDatabase) {
        val samples = listOf(
            Seed("موتور جست‌وجو چگونه کار می‌کند", "فناوری",
                "یک موتور جست‌وجو معمولاً سه بخش دارد: گردآوری صفحه‌ها، ساخت نمایه از متن‌ها و رتبه‌بندی نتایج. در پروژه‌های کوچک می‌توان به جای خزیدن در کل وب، مجموعه‌ای محدود از منابع را نمایه‌سازی کرد. کیفیت نتایج به تازگی داده، پوشش منابع و روش رتبه‌بندی وابسته است."),
            Seed("اینترنت و شبکه داخلی", "شبکه",
                "اینترنت شبکه‌ای از شبکه‌هاست. یک شبکه داخلی می‌تواند سرویس‌ها و وب‌سایت‌هایی داشته باشد که فقط از مسیر همان شبکه در دسترس‌اند. قطع دسترسی بین‌الملل الزاماً به معنی قطع همه ارتباطات داخلی نیست، اما برنامه برای نمایش اطلاعات زنده باید به یک منبع در دسترس متصل باشد."),
            Seed("حالت آفلاین در برنامه‌ها", "راهنما",
                "برنامه آفلاین باید داده‌های موردنیاز را پیش از قطع ارتباط روی دستگاه ذخیره کند. پایگاه داده محلی، فایل‌های ذخیره‌شده و نمایه متنی کمک می‌کنند کاربر بدون اینترنت هم جست‌وجو کند. اطلاعاتی که قبلاً دریافت نشده‌اند، هنگام قطع کامل شبکه قابل بازیابی نیستند."),
            Seed("پایگاه داده SQLite", "فناوری",
                "SQLite یک پایگاه داده رابطه‌ای سبک است که اطلاعات را در یک فایل محلی نگه می‌دارد. این فناوری برای برنامه‌های موبایل مناسب است؛ زیرا به سرور جداگانه نیاز ندارد و عملیات جست‌وجو، درج، ویرایش و حذف را پشتیبانی می‌کند."),
            Seed("برنامه‌نویسی اندروید با Kotlin", "برنامه‌نویسی",
                "Kotlin زبان اصلی پیشنهادی برای توسعه بسیاری از برنامه‌های جدید اندروید است. Jetpack Compose ابزار ساخت رابط کاربری اعلانی است. برای برنامه آفلاین می‌توان رابط را با Compose و ذخیره‌سازی را با SQLite یا Room پیاده‌سازی کرد."),
            Seed("منظومه شمسی", "دانشنامه",
                "منظومه شمسی شامل خورشید و اجرامی است که تحت تأثیر گرانش آن حرکت می‌کنند؛ از جمله سیاره‌ها، قمرها، سیارک‌ها و دنباله‌دارها. زمین سومین سیاره از خورشید است."),
            Seed("جغرافیای ایران", "دانشنامه",
                "ایران در غرب آسیا قرار دارد و از شمال به دریای خزر و از جنوب به خلیج فارس و دریای عمان دسترسی دارد. رشته‌کوه‌های البرز و زاگرس و نواحی مرکزی، تنوع جغرافیایی و اقلیمی کشور را شکل می‌دهند."),
            Seed("امنیت اطلاعات شخصی", "امنیت",
                "برای حفاظت از اطلاعات، از گذرواژه‌های یکتا و طولانی استفاده کنید، تأیید دومرحله‌ای را فعال نگه دارید و فایل‌های پشتیبان را در محل امن نگهداری کنید. اطلاعات حساس را در دستگاه یا سرویس ناشناس وارد نکنید."),
            Seed("پشتیبان‌گیری از اطلاعات", "راهنما",
                "پشتیبان‌گیری یعنی تهیه نسخه‌ای جداگانه از داده‌های مهم تا در صورت خرابی یا حذف ناخواسته بتوان آن‌ها را بازیابی کرد. نسخه پشتیبان باید در محل دیگری نگهداری شود و روند بازیابی آن نیز گاهی آزمایش شود."),
            Seed("هوش مصنوعی چیست", "فناوری",
                "هوش مصنوعی به روش‌هایی گفته می‌شود که به رایانه امکان انجام کارهایی مانند تشخیص الگو، دسته‌بندی، ترجمه و تولید متن را می‌دهند. کیفیت خروجی به داده، طراحی مدل و ارزیابی درست وابسته است.")
        )
        samples.forEach { insertDocument(db, it.title, it.category, it.body, "builtin") }
    }

    private data class Seed(val title: String, val category: String, val body: String)

    private fun insertSearchIndex(
        db: SQLiteDatabase,
        id: Long,
        title: String,
        category: String,
        body: String
    ) {
        val values = ContentValues().apply {
            put("doc_id", id)
            put("title", SearchNormalizer.normalize(title))
            put("category", SearchNormalizer.normalize(category))
            put("body", SearchNormalizer.normalize(body))
        }
        db.insertOrThrow("documents_fts", null, values)
    }

    private fun insertDocument(
        db: SQLiteDatabase,
        title: String,
        category: String,
        body: String,
        origin: String,
        bookmarked: Boolean = false,
        createdAt: Long = System.currentTimeMillis()
    ): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("category", category)
            put("body", body)
            put("searchable", SearchNormalizer.normalize(title + " " + category + " " + body))
            put("bookmarked", if (bookmarked) 1 else 0)
            put("created_at", createdAt)
            put("origin", origin)
        }
        val id = db.insertOrThrow("documents", null, values)
        insertSearchIndex(db, id, title, category, body)
        return id
    }

    fun addDocument(title: String, category: String, body: String, origin: String = "import"): Long {
        val cleanTitle = title.trim().ifBlank { "مطلب بدون عنوان" }.take(180)
        val cleanBody = body.trim().take(1_500_000)
        require(cleanBody.isNotBlank()) { "متن فایل خالی است." }
        return insertDocument(writableDatabase, cleanTitle, category.take(80), cleanBody, origin)
    }

    fun search(query: String, onlyBookmarked: Boolean = false): List<SearchDocument> {
        val db = readableDatabase
        val tokens = SearchNormalizer.tokens(query).take(8)
        val docs = mutableListOf<SearchDocument>()

        if (tokens.isEmpty()) {
            db.query(
                "documents",
                arrayOf("id", "title", "category", "body", "bookmarked", "created_at", "origin"),
                if (onlyBookmarked) "bookmarked = 1" else null,
                null, null, null, "created_at DESC", "2000"
            ).use { cursor ->
                while (cursor.moveToNext()) docs += cursor.toDocument()
            }
            return docs
        }

        // Search terms are generated from letters and digits only by SearchNormalizer.
        val matchExpression = tokens.joinToString(" OR ") { "\"$it\"" }
        val favoriteClause = if (onlyBookmarked) " AND d.bookmarked = 1" else ""
        val sql = """
            SELECT d.id, d.title, d.category, d.body, d.bookmarked, d.created_at, d.origin
            FROM documents_fts
            INNER JOIN documents d ON d.id = CAST(documents_fts.doc_id AS INTEGER)
            WHERE documents_fts MATCH ?$favoriteClause
            ORDER BY d.created_at DESC
            LIMIT 2000
        """.trimIndent()
        db.rawQuery(sql, arrayOf(matchExpression)).use { cursor ->
            while (cursor.moveToNext()) docs += cursor.toDocument()
        }

        return docs.mapNotNull { doc ->
            val title = SearchNormalizer.normalize(doc.title)
            val category = SearchNormalizer.normalize(doc.category)
            val body = SearchNormalizer.normalize(doc.body)
            var score = 0
            var matches = 0
            tokens.forEach { token ->
                val inTitle = title.contains(token)
                val inCategory = category.contains(token)
                val inBody = body.contains(token)
                if (inTitle || inCategory || inBody) matches++
                if (inTitle) score += 10 + if (title.startsWith(token)) 4 else 0
                if (inCategory) score += 5
                if (inBody) score += 1
            }
            if (matches == tokens.size) score += 8
            if (score > 0) doc.copy(score = score) else null
        }.sortedWith(
            compareByDescending<SearchDocument> { it.score }
                .thenByDescending { it.createdAt }
        )
    }

    fun exportEntries(): List<ArchiveEntry> {
        val entries = mutableListOf<ArchiveEntry>()
        readableDatabase.query(
            "documents",
            arrayOf("title", "category", "body", "bookmarked", "created_at", "origin"),
            null, null, null, null, "created_at ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries += ArchiveEntry(
                    title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                    category = cursor.getString(cursor.getColumnIndexOrThrow("category")),
                    body = cursor.getString(cursor.getColumnIndexOrThrow("body")),
                    bookmarked = cursor.getInt(cursor.getColumnIndexOrThrow("bookmarked")) == 1,
                    createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                    origin = cursor.getString(cursor.getColumnIndexOrThrow("origin"))
                )
            }
        }
        return entries
    }

    fun restoreBackup(entries: List<ArchiveEntry>) {
        require(entries.isNotEmpty()) { "فایل پشتیبان خالی است." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("documents_fts", null, null)
            db.delete("documents", null, null)
            entries.forEach { entry ->
                insertDocument(
                    db = db,
                    title = entry.title,
                    category = entry.category,
                    body = entry.body,
                    origin = entry.origin,
                    bookmarked = entry.bookmarked,
                    createdAt = entry.createdAt
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun importKnowledgePack(entries: List<ArchiveEntry>): Int {
        val db = writableDatabase
        var inserted = 0
        db.beginTransaction()
        try {
            entries.forEach { entry ->
                val exists = db.query(
                    "documents",
                    arrayOf("id"),
                    "title = ? AND category = ?",
                    arrayOf(entry.title, entry.category),
                    null, null, null, "1"
                ).use { it.moveToFirst() }
                if (!exists) {
                    insertDocument(
                        db = db,
                        title = entry.title,
                        category = entry.category,
                        body = entry.body,
                        origin = "pack",
                        bookmarked = false,
                        createdAt = entry.createdAt
                    )
                    inserted++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    fun toggleBookmark(id: Long) {
        writableDatabase.execSQL(
            "UPDATE documents SET bookmarked = CASE bookmarked WHEN 1 THEN 0 ELSE 1 END WHERE id = ?",
            arrayOf(id)
        )
    }

    fun deleteDocument(id: Long): Int {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val deleted = db.delete("documents", "id = ? AND origin != 'builtin'", arrayOf(id.toString()))
            if (deleted > 0) {
                db.delete("documents_fts", "doc_id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    private fun Cursor.toDocument(): SearchDocument = SearchDocument(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        category = getString(getColumnIndexOrThrow("category")),
        body = getString(getColumnIndexOrThrow("body")),
        bookmarked = getInt(getColumnIndexOrThrow("bookmarked")) == 1,
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        origin = getString(getColumnIndexOrThrow("origin"))
    )
}

class SearchRepository(context: Context) {
    private val database = SearchDatabase(context)
    fun search(query: String, savedOnly: Boolean = false) = database.search(query, savedOnly)
    fun addDocument(title: String, category: String, body: String) =
        database.addDocument(title, category, body)
    fun toggleBookmark(id: Long) = database.toggleBookmark(id)
    fun deleteDocument(id: Long) = database.deleteDocument(id)
    fun exportEntries() = database.exportEntries()
    fun restoreBackup(entries: List<ArchiveEntry>) = database.restoreBackup(entries)
    fun importKnowledgePack(entries: List<ArchiveEntry>) = database.importKnowledgePack(entries)
}
