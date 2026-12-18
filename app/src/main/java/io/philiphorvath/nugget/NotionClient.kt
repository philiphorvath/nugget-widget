package io.philiphorvath.nugget

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Notion REST client. Call from a background thread. */
class NotionClient(private val token: String) {

    /** Returns the option names of the database's "Theme" multi-select. */
    fun fetchThemes(databaseId: String): List<String> {
        val json = request("GET", "databases/$databaseId", null)
        val theme = json.getJSONObject("properties").optJSONObject(THEME) ?: return emptyList()
        val options = theme.optJSONObject("multi_select")?.optJSONArray("options") ?: return emptyList()
        return (0 until options.length()).map { options.getJSONObject(it).getString("name") }
    }

    /** Newest nuggets first, as (title, url) pairs. */
    fun fetchRecent(databaseId: String, count: Int = 3): List<Pair<String, String>> {
        val body = JSONObject()
            .put("page_size", count)
            .put("sorts", JSONArray().put(
                JSONObject().put("timestamp", "created_time").put("direction", "descending")
            ))
        val results = request("POST", "databases/$databaseId/query", body).getJSONArray("results")
        return (0 until results.length()).map { i ->
            val page = results.getJSONObject(i)
            val parts = page.getJSONObject("properties").optJSONObject(TITLE)?.optJSONArray("title")
            val title = if (parts == null) "" else
                (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("plain_text") }
            Pair(title.ifBlank { "(untitled)" }, page.optString("url"))
        }
    }

    /** Creates a nugget page. Returns the URL of the new page. */
    fun createNugget(databaseId: String, text: String, themes: List<String>): String {
        val clean = text.trim()
        val firstLine = clean.lineSequence().first().trim()
        val title = if (firstLine.length > TITLE_MAX) firstLine.take(TITLE_MAX - 1) + "…" else firstLine

        val props = JSONObject()
            .put(TITLE, JSONObject().put("title", richText(title)))
            .put(STATUS, JSONObject().put("select", JSONObject().put("name", "Raw")))
        if (clean != title) {
            // Full text goes to Raw Text whenever the title had to be shortened.
            props.put(RAW_TEXT, JSONObject().put("rich_text", richText(clean)))
        }
        if (themes.isNotEmpty()) {
            val arr = JSONArray()
            themes.forEach { arr.put(JSONObject().put("name", it)) }
            props.put(THEME, JSONObject().put("multi_select", arr))
        }

        val body = JSONObject()
            .put("parent", JSONObject().put("database_id", databaseId))
            .put("properties", props)
        return request("POST", "pages", body).optString("url")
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
        const val TITLE = "Nugget"
        const val RAW_TEXT = "Raw Text"
        const val THEME = "Theme"
        const val STATUS = "Status"
        const val TITLE_MAX = 200
    }
}
