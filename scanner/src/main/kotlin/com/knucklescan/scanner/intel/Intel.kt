package com.knucklescan.scanner.intel

/** Heuristic document intelligence over OCR text. Fully on-device, no models. */

/** A plausible receipt/vendor extraction from raw OCR words. */
data class ReceiptInfo(
    val vendor: String?,
    val total: String?,
    val date: String?,
)

/** True when the text looks like a receipt or invoice. */
fun isReceiptLike(text: String): Boolean {
    val lower = text.lowercase()
    val keywords = listOf("total", "amount due", "balance", "receipt", "change", "cash", "visa", "mastercard")
    if (keywords.any { it in lower }) return true
    return currencyAmounts(text).isNotEmpty() && dateLike(text) != null
}

/** Extracts vendor (first strong line), total, and date from OCR text. */
fun parseReceipt(text: String): ReceiptInfo {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val vendor = lines.firstOrNull { it.length in 3..48 && it.any(Char::isLetter) }
    val total = totalAmount(text) ?: currencyAmounts(text).lastOrNull()
    return ReceiptInfo(vendor = vendor, total = total, date = dateLike(text))
}

private val TOTAL_LABEL = Regex(
    """(?i)(?:grand\s+total|amount\s+due|balance\s+due|total)\s*[:\-]?\s*\$?\s*([\d,]+\.\d{2})""",
)

private val MONEY = Regex("""\$?\s*([\d,]+\.\d{2})""")

private val DATE = Regex("""\b(\d{1,2}[/\-.]\d{1,2}[/\-.]\d{2,4})\b""")

private fun totalAmount(text: String): String? =
    TOTAL_LABEL.find(text)?.groupValues?.getOrNull(1)

private fun currencyAmounts(text: String): List<String> =
    MONEY.findAll(text).map { it.groupValues[1] }.toList()

private fun dateLike(text: String): String? =
    DATE.find(text)?.groupValues?.getOrNull(1)

/** Document kinds the on-device classifier tells apart. */
enum class DocType { RECEIPT, INVOICE, ID_CARD, LETTER, NOTE, PHOTO, OTHER }

/**
 * Heuristic document classification over OCR text and page aspect ratio.
 * Receipts/invoices come from money patterns and keywords, ID cards from
 * their credit-card aspect, letters from salutations and A4-ish shape.
 */
fun classifyDocument(ocrText: String, aspectRatio: Float): DocType {
    val lower = ocrText.lowercase()
    val words = ocrText.split(Regex("\\s+")).count { it.isNotBlank() }
    if (isReceiptLike(ocrText)) return DocType.RECEIPT
    if ("invoice" in lower || "bill to" in lower || "amount due" in lower) return DocType.INVOICE
    if (aspectRatio in 1.50f..1.66f && words in 10..120) return DocType.ID_CARD
    if ("dear " in lower || "sincerely" in lower || "regards" in lower) return DocType.LETTER
    if (words == 0) return DocType.PHOTO
    if (words < 60) return DocType.NOTE
    return DocType.OTHER
}

/**
 * Extractive summary: scores sentences by word frequency (minus stopwords)
 * and returns the top ones in reading order. No model needed.
 */
fun summarize(text: String, maxSentences: Int = 5): List<String> {
    val sentences = text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 20 }
    if (sentences.size <= maxSentences) return sentences
    val freq = mutableMapOf<String, Int>()
    for (s in sentences) {
        for (w in s.lowercase().split(Regex("[^a-z]+")).filter { it.length > 3 && it !in STOPWORDS }) {
            freq[w] = (freq[w] ?: 0) + 1
        }
    }
    if (freq.isEmpty()) return sentences.take(maxSentences)
    return sentences.mapIndexed { i, s ->
        val words = s.lowercase().split(Regex("[^a-z]+")).filter { it.length > 3 && it !in STOPWORDS }
        val score = if (words.isEmpty()) 0.0 else words.sumOf { (freq[it] ?: 0).toDouble() } / words.size
        Triple(i, s, score)
    }.sortedByDescending { it.third }.take(maxSentences).sortedBy { it.first }.map { it.second }
}

private val STOPWORDS = setOf(
    "that", "this", "with", "from", "have", "will", "would", "there", "their",
    "which", "were", "been", "about", "into", "your", "they", "them", "then",
    "than", "also", "more", "most", "such", "only", "over", "under", "while",
)

/** Tag applied automatically for a classified type, or null to skip. */
fun DocType.autoTag(): String? = when (this) {
    DocType.RECEIPT -> "receipt"
    DocType.INVOICE -> "invoice"
    DocType.ID_CARD -> "id"
    else -> null
}

/**
 * Renders a user template into a scan name. Tokens (all optional):
 * {type} scan type, {year} {month} {day} {hours} {minutes} numbers,
 * {DDMMYYYY} {MMDDYYYY} compact dates, {longdate} like "16th December
 * 2026", {time} file-safe HHmm. Unknown braces are left untouched.
 * Pure Kotlin with explicit fields, so JVM tests and any platform can use it.
 */
fun renderName(
    template: String,
    scanType: String,
    year: Int,
    month: Int,
    day: Int,
    hours: Int,
    minutes: Int,
): String {
    fun two(n: Int) = n.toString().padStart(2, '0')
    val ordinal = when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
    val monthName = MONTH_NAMES.getOrElse(month - 1) { "" }
    return template
        .replace("{type}", scanType)
        .replace("{year}", year.toString())
        .replace("{month}", two(month))
        .replace("{day}", two(day))
        .replace("{hours}", two(hours))
        .replace("{minutes}", two(minutes))
        .replace("{DDMMYYYY}", "${two(day)}${two(month)}$year")
        .replace("{MMDDYYYY}", "${two(month)}${two(day)}$year")
        .replace("{longdate}", "$day$ordinal $monthName $year".trim())
        .replace("{time}", "${two(hours)}${two(minutes)}")
}

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

/** Default template used until the user writes their own. */
const val DEFAULT_NAME_TEMPLATE = "KnuckleScan {DDMMYYYY} {time}"

/**
 * Suggests a file name from OCR text: first letter-bearing line, cleaned,
 * plus the date stamp. Falls back to "scan-<date>".
 */
fun suggestName(ocrText: String, dateStamp: String): String {
    val line = ocrText.lines()
        .map { it.trim() }
        .firstOrNull { it.length >= 3 && it.count(Char::isLetter) >= 3 }
        ?.take(48) ?: return "scan-$dateStamp"
    val clean = line.replace(Regex("[^A-Za-z0-9 ]+"), " ")
        .trim().replace(Regex("\\s+"), "-").trim('-')
        .take(40)
    return if (clean.length >= 3) "$clean-$dateStamp" else "scan-$dateStamp"
}

/** One word-level change between two documents. */
sealed interface WordChange {
    data class Same(val word: String) : WordChange
    data class Added(val word: String) : WordChange
    data class Removed(val word: String) : WordChange
}

/**
 * Word diff via longest-common-subsequence. Capped inputs keep it phone-fast;
 * oversized texts degrade to a whole-text replace.
 */
fun diffWords(before: String, after: String, cap: Int = 4000): List<WordChange> {
    val a = before.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val b = after.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (a.size > cap || b.size > cap) {
        return a.map { WordChange.Removed(it) } + b.map { WordChange.Added(it) }
    }
    val n = a.size
    val m = b.size
    val lcs = Array(n + 1) { IntArray(m + 1) }
    for (i in n - 1 downTo 0) {
        for (j in m - 1 downTo 0) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
    }
    val out = mutableListOf<WordChange>()
    var i = 0
    var j = 0
    while (i < n && j < m) {
        when {
            a[i] == b[j] -> { out.add(WordChange.Same(a[i])); i++; j++ }
            lcs[i + 1][j] >= lcs[i][j + 1] -> { out.add(WordChange.Removed(a[i])); i++ }
            else -> { out.add(WordChange.Added(b[j])); j++ }
        }
    }
    while (i < n) out.add(WordChange.Removed(a[i++]))
    while (j < m) out.add(WordChange.Added(b[j++]))
    return out
}
