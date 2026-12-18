package io.philiphorvath.nugget

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Notion REST client. Call from a background thread. */
class NotionClient(private val token: String) {

    /** Option names of a select or multi-select property in a database. */
    fun fetchOptions(databaseId: String, property: String): List<String> {
        val json = request("GET", "databases/$databaseId", null)
        val prop = json.getJSONObject("properties").optJSONObject(property) ?: return emptyList()
        val holder = prop.optJSONObject("multi_select") ?: prop.optJSONObject("select") ?: return emptyList()
        val options = holder.optJSONArray("options") ?: return emptyList()
        return (0 until options.length()).map { options.getJSONObject(it).getString("name") }
    }

    /** Newest pages first, as (title, url) pairs. */
    fun fetchRecent(databaseId: String, count: Int = 3): List<Pair<String, String>> {
        val body = JSONObject()
            .put("page_size", count)
            .put("sorts", JSONArray().put(
                JSONObject().put("timestamp", "created_time").put("direction", "descending")
            ))
        val results = request("POST", "databases/$databaseId/query", body).getJSONArray("results")
        return (0 until results.length()).map { i ->
            val page = results.getJSONObject(i)
            Pair(titleOf(page).ifBlank { "(untitled)" }, page.optString("url"))
        }
    }

    /** Open projects (not Done / Canceled), most recently edited first, as (name, id). */
    fun fetchProjects(projectsDbId: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var cursor: String? = null
        val filter = JSONObject().put("and", JSONArray()
            .put(JSONObject().put("property", "Status").put("status", JSONObject().put("does_not_equal", "Done")))
            .put(JSONObject().put("property", "Status").put("status", JSONObject().put("does_not_equal", "Canceled"))))
        do {
            val body = JSONObject()
                .put("page_size", 100)
                .put("filter", filter)
                .put("sorts", JSONArray().put(
                    JSONObject().put("timestamp", "last_edited_time").put("direction", "descending")
                ))
            if (cursor != null) body.put("start_cursor", cursor)
            val json = request("POST", "databases/$projectsDbId/query", body)
            val results = json.getJSONArray("results")
            for (i in 0 until results.length()) {
                val page = results.getJSONObject(i)
                val name = titleOf(page)
                if (name.isNotBlank()) out.add(Pair(name, page.getString("id")))
            }
            cursor = if (json.optBoolean("has_more")) json.optString("next_cursor") else null
        } while (cursor != null && out.size < 500)
        return out
    }

    /** Creates a nugget page. Returns the URL of the new page. */
    fun createNugget(databaseId: String, text: String, themes: List<String>): String {
        val (title, full) = split(text)
        val props = JSONObject()
            .put(NUGGET_TITLE, JSONObject().put("title", richText(title)))
            .put("Status", JSONObject().put("select", JSONObject().put("name", "Raw")))
        if (full != title) props.put("Raw Text", JSONObject().put("rich_text", richText(full)))
        if (themes.isNotEmpty()) {
            val arr = JSONArray()
            themes.forEach { arr.put(JSONObject().put("name", it)) }
            props.put("Theme", JSONObject().put("multi_select", arr))
        }
        return create(databaseId, props)
    }

    /** Creates a task. projectId, priority and due (yyyy-MM-dd) are optional. */
    fun createTask(
        databaseId: String,
        text: String,
        projectId: String?,
        priority: String?,
        due: String?
    ): String {
        val (title, full) = split(text)
        val props = JSONObject()
            .put(TASK_TITLE, JSONObject().put("title", richText(title)))
            .put("ARO", JSONObject().put("select", JSONObject().put("name", "Aware")))
        if (full != title) props.put("Summary", JSONObject().put("rich_text", richText(full)))
        if (projectId != null) {
            props.put("Project", JSONObject().put("relation", JSONArray().put(JSONObject().put("id", projectId))))
        }
        if (priority != null) props.put("Priority", JSONObject().put("select", JSONObject().put("name", priority)))
        if (due != null) props.put("Due", JSONObject().put("date", JSONObject().put("start", due)))
        return create(databaseId, props)
    }

    private fun create(databaseId: String, props: JSONObject): String {
        val body = JSONObject()
            .put("parent", JSONObject().put("database_id", databaseId))
            .put("properties", props)
        return request("POST", "pages", body).optString("url")
    }

    /** Title = first line (max 200 chars); full = whole trimmed text. */
    private fun split(text: String): Pair<String, String> {
        val clean = text.trim()
        val firstLine = clean.lineSequence().first().trim()
        val title = if (firstLine.length > TITLE_MAX) firstLine.take(TITLE_MAX - 1) + "…" else firstLine
        return Pair(title, clean)
    }

    /** Plain text of whichever property is the page's title. */
    private fun titleOf(page: JSONObject): String {
        val props = page.optJSONObject("properties") ?: return ""
        val keys = props.keys()
        while (keys.hasNext()) {
            val p = props.getJSONObject(keys.next())
            if (p.optString("type") == "title") {
                val parts = p.optJSONArray("title") ?: return ""
                return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("plain_text") }
            }
        }
        return ""
    }

    /** Notion caps each rich-text item at 2000 characters, so split long text. */
    private fun richText(text: String): JSONArray {
        val arr = JSONArray()
        text.chunked(2000).take(100).forEach {
            arr.put(JSONObject().put("type", "text").put("text", JSONObject().put("content", it)))
        }
        return arr
    }

    private fun request(method: String, path: String, body: JSONObject?): JSONObject {
        val conn = URL("https://api.notion.com/v1/$path").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Notion-Version", "2022-06-28")
            conn.setRequestProperty("Content-Type", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(response).optString("message") }.getOrNull()
                throw IOException("Notion $code: ${msg?.ifBlank { null } ?: response.take(200)}")
            }
            return JSONObject(response)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val NUGGET_TITLE = "Nugget"
        const val TASK_TITLE = "Task name"
        const val TITLE_MAX = 200
    }
}
