package io.philiphorvath.nugget

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("nugget", Context.MODE_PRIVATE)

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v.trim()).apply()

    var databaseId: String
        get() = sp.getString("db", DEFAULT_DB) ?: DEFAULT_DB
        set(v) = sp.edit().putString("db", normalizeId(v)).apply()

    var themes: List<String>
        get() = (sp.getString("themes", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("themes", v.joinToString("\n")).apply()

    var draft: String
        get() = sp.getString("draft", "") ?: ""
        set(v) = sp.edit().putString("draft", v).apply()

    val isConfigured: Boolean get() = token.isNotBlank() && databaseId.isNotBlank()

    companion object {
        /** 💡 Nuggets database in philipOS. */
        const val DEFAULT_DB = "f1f49f4a51364a5188b4be7d23868249"

        /** Accepts a raw ID or a full Notion URL and returns the 32-char ID. */
        fun normalizeId(input: String): String {
            val segment = input.trim().substringBefore('?').substringBefore('#')
                .trimEnd('/').substringAfterLast('/').replace("-", "")
            val id = segment.takeLast(32)
            return if (id.length == 32 && id.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                id.lowercase()
            } else {
                input.trim()
            }
        }
    }
}
