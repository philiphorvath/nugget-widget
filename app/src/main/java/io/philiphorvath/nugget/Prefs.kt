package io.philiphorvath.nugget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("nugget", Context.MODE_PRIVATE)

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v.trim()).apply()

    var databaseId: String
        get() = sp.getString("db", DEFAULT_DB) ?: DEFAULT_DB
        set(v) = sp.edit().putString("db", normalizeId(v)).apply()

    var tasksDbId: String
        get() = sp.getString("tasks_db", DEFAULT_TASKS_DB) ?: DEFAULT_TASKS_DB
        set(v) = sp.edit().putString("tasks_db", normalizeId(v)).apply()

    var projectsDbId: String
        get() = sp.getString("projects_db", DEFAULT_PROJECTS_DB) ?: DEFAULT_PROJECTS_DB
        set(v) = sp.edit().putString("projects_db", normalizeId(v)).apply()

    /** "nugget" or "task": the last mode used, so the dialog opens where you left it. */
    var mode: String
        get() = sp.getString("mode", MODE_NUGGET) ?: MODE_NUGGET
        set(v) = sp.edit().putString("mode", v).apply()

    var themes: List<String>
        get() = getLines("themes")
        set(v) = putLines("themes", v)

    var priorities: List<String>
        get() = getLines("priorities")
        set(v) = putLines("priorities", v)

    /** Cached open projects as (name, id). */
    var projects: List<Pair<String, String>>
        get() = getPairs("projects")
        set(v) = putPairs("projects", v)

    var draft: String
        get() = sp.getString("draft", "") ?: ""
        set(v) = sp.edit().putString("draft", v).apply()

    /** Cached last items per mode as (title, url). */
    fun recent(mode: String): List<Pair<String, String>> =
        getPairs(if (mode == MODE_TASK) "recent_tasks" else "recent")

    fun setRecent(mode: String, items: List<Pair<String, String>>) =
        putPairs(if (mode == MODE_TASK) "recent_tasks" else "recent", items)

    val isConfigured: Boolean get() = token.isNotBlank() && databaseId.isNotBlank()

    private fun getLines(key: String) =
        (sp.getString(key, "") ?: "").split('\n').filter { it.isNotBlank() }

    private fun putLines(key: String, v: List<String>) =
        sp.edit().putString(key, v.joinToString("\n")).apply()

    private fun getPairs(key: String): List<Pair<String, String>> {
        val raw = sp.getString(key, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Pair(o.getString("t"), o.getString("u"))
            }
        }.getOrDefault(emptyList())
    }

    private fun putPairs(key: String, v: List<Pair<String, String>>) {
        val arr = JSONArray()
        v.forEach { arr.put(JSONObject().put("t", it.first).put("u", it.second)) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        const val MODE_NUGGET = "nugget"
        const val MODE_TASK = "task"

        /** 💡 Nuggets database in philipOS. */
        const val DEFAULT_DB = "f1f49f4a51364a5188b4be7d23868249"
        /** Projects & Tasks → Tasks. */
        const val DEFAULT_TASKS_DB = "11ada3366c46815bbb88c14b5407ea4b"
        /** Projects & Tasks → Projects. */
        const val DEFAULT_PROJECTS_DB = "11ada3366c4681cab76dd0b7835d2b35"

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
