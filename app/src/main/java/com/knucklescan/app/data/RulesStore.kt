package com.knucklescan.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** One automation rule: when a new document matches, tag and/or file it. */
@Serializable
data class Rule(
    val id: Long,
    val name: String,
    val keyword: String = "",
    val autoTag: String = "",
    val folderId: Long? = null,
    /** Only fire on receipt-like documents (totals, dates, vendors). */
    val receiptsOnly: Boolean = false,
)

/** Persists automation rules as JSON in internal storage. */
class RulesStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(context.filesDir, "rules.json").apply {
        if (!exists()) writeText("[]")
    }

    @Synchronized
    fun list(): List<Rule> = try {
        json.decodeFromString(ListSerializer(Rule.serializer()), file.readText())
    } catch (_: Exception) {
        emptyList()
    }

    @Synchronized
    fun add(rule: Rule): Rule {
        val entry = rule.copy(id = System.currentTimeMillis())
        save(list() + entry)
        return entry
    }

    @Synchronized
    fun remove(id: Long) {
        save(list().filterNot { it.id == id })
    }

    @Synchronized
    private fun save(rules: List<Rule>) {
        file.writeText(json.encodeToString(ListSerializer(Rule.serializer()), rules))
    }
}
