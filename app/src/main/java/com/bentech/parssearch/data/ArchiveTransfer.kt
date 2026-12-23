package com.bentech.parssearch.data

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class ArchiveEntry(
    val title: String,
    val category: String,
    val body: String,
    val bookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val origin: String = "import"
)

data class ArchiveTransfer(val format: String, val entries: List<ArchiveEntry>) {
    val isBackup: Boolean get() = format == ArchiveTransferCodec.BACKUP_FORMAT
    val isKnowledgePack: Boolean get() = format == ArchiveTransferCodec.PACK_FORMAT
}

object ArchiveTransferCodec {
    const val BACKUP_FORMAT = "pars-search-backup"
    const val PACK_FORMAT = "pars-search-pack"
    const val VERSION = 1
    const val MAX_FILE_BYTES = 20 * 1024 * 1024
    private const val MAX_DOCUMENTS = 5_000
    private const val MAX_DOCUMENT_BYTES = 1_500_000
    private const val MAX_TOTAL_BODY_CHARS = 18_000_000

    fun encodeBackup(entries: List<ArchiveEntry>): String = encode(BACKUP_FORMAT, entries)

    fun encodeKnowledgePack(title: String, entries: List<ArchiveEntry>): String =
        encode(PACK_FORMAT, entries, title)

    private fun encode(format: String, entries: List<ArchiveEntry>, title: String? = null): String {
        validateEntries(entries)
        val root = JSONObject()
            .put("format", format)
            .put("version", VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("documents", JSONArray().apply {
                entries.forEach { entry ->
                    put(JSONObject()
                        .put("title", entry.title)
                        .put("category", entry.category)
                        .put("body", entry.body)
                        .put("bookmarked", entry.bookmarked)
                        .put("createdAt", entry.createdAt)
                        .put("origin", entry.origin))
                }
            })
        if (title != null) root.put("title", title)
        val result = root.toString(2)
        require(result.toByteArray(StandardCharsets.UTF_8).size <= MAX_FILE_BYTES) {
            "حجم بسته از حد مجاز بیشتر است."
        }
        return result
    }

    fun decode(encoded: String): ArchiveTransfer {
        require(encoded.toByteArray(StandardCharsets.UTF_8).size <= MAX_FILE_BYTES) {
            "حجم فایل پشتیبان یا بسته دانش بیش از حد مجاز است."
        }
        val root = runCatching { JSONObject(encoded) }
            .getOrElse { throw IllegalArgumentException("ساختار فایل JSON معتبر نیست.") }
        val format = root.optString("format")
        require(format == BACKUP_FORMAT || format == PACK_FORMAT) {
            "این فایل، پشتیبان یا بسته دانش PARS Search نیست."
        }
        require(root.optInt("version", -1) == VERSION) {
            "نسخه قالب فایل پشتیبانی نمی‌شود."
        }
        val array = root.optJSONArray("documents")
            ?: throw IllegalArgumentException("فهرست مطالب در فایل وجود ندارد.")
        require(array.length() in 1..MAX_DOCUMENTS) {
            "تعداد مطالب فایل خارج از محدوده مجاز است."
        }

        val entries = ArrayList<ArchiveEntry>(array.length())
        var totalBodyChars = 0L
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw IllegalArgumentException("ساختار مطلب شماره ${index + 1} معتبر نیست.")
            val title = item.optString("title").trim()
            val category = item.optString("category", "عمومی").trim().ifBlank { "عمومی" }
            val body = item.optString("body").trim()
            require(title.isNotBlank() && title.length <= 180) {
                "عنوان مطلب شماره ${index + 1} خالی یا بیش از حد طولانی است."
            }
            require(category.length <= 80) {
                "دسته‌بندی مطلب شماره ${index + 1} بیش از حد طولانی است."
            }
            require(body.isNotBlank() && body.length <= MAX_DOCUMENT_BYTES) {
                "متن مطلب شماره ${index + 1} خالی یا بیش از حد بزرگ است."
            }
            totalBodyChars += body.length
            require(totalBodyChars <= MAX_TOTAL_BODY_CHARS) {
                "حجم مجموع مطالب از حد مجاز بیشتر است."
            }
            val origin = if (format == PACK_FORMAT) "pack" else {
                when (item.optString("origin")) {
                    "builtin" -> "builtin"
                    "pack" -> "pack"
                    else -> "import"
                }
            }
            entries += ArchiveEntry(
                title = title,
                category = category,
                body = body,
                bookmarked = format == BACKUP_FORMAT && item.optBoolean("bookmarked", false),
                createdAt = item.optLong("createdAt", System.currentTimeMillis()).coerceAtLeast(1L),
                origin = origin
            )
        }
        return ArchiveTransfer(format, entries)
    }

    private fun validateEntries(entries: List<ArchiveEntry>) {
        require(entries.isNotEmpty() && entries.size <= MAX_DOCUMENTS) {
            "تعداد مطالب برای خروجی گرفتن خارج از محدوده مجاز است."
        }
        var totalBodyChars = 0L
        entries.forEachIndexed { index, entry ->
            require(entry.title.isNotBlank() && entry.title.length <= 180) {
                "عنوان مطلب شماره ${index + 1} معتبر نیست."
            }
            require(entry.category.length <= 80) {
                "دسته‌بندی مطلب شماره ${index + 1} معتبر نیست."
            }
            require(entry.body.isNotBlank() && entry.body.length <= MAX_DOCUMENT_BYTES) {
                "متن مطلب شماره ${index + 1} معتبر نیست."
            }
            totalBodyChars += entry.body.length
        }
        require(totalBodyChars <= MAX_TOTAL_BODY_CHARS) {
            "حجم مجموع مطالب از حد مجاز بیشتر است."
        }
    }
}
