package io.philiphorvath.nugget

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var tokenField: EditText
    private lateinit var dbField: EditText
    private lateinit var tasksField: EditText
    private lateinit var projectsField: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)

        tokenField = findViewById(R.id.token)
        dbField = findViewById(R.id.database)
        tasksField = findViewById(R.id.tasks_database)
        projectsField = findViewById(R.id.projects_database)
        status = findViewById(R.id.status)

        tokenField.setText(prefs.token)
        dbField.setText(prefs.databaseId)
        tasksField.setText(prefs.tasksDbId)
        projectsField.setText(prefs.projectsDbId)

        findViewById<Button>(R.id.open_integrations).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.notion.so/profile/integrations")))
        }
        findViewById<Button>(R.id.save_test).setOnClickListener { saveAndTest() }
        findViewById<Button>(R.id.try_it).setOnClickListener {
            startActivity(Intent(this, QuickAddActivity::class.java))
        }
    }

    private fun saveAndTest() {
        prefs.token = tokenField.text.toString()
        prefs.databaseId = dbField.text.toString()
        prefs.tasksDbId = tasksField.text.toString()
        prefs.projectsDbId = projectsField.text.toString()
        dbField.setText(prefs.databaseId)
        tasksField.setText(prefs.tasksDbId)
        projectsField.setText(prefs.projectsDbId)
        if (!prefs.isConfigured) {
            status.setText(R.string.missing_fields)
            return
        }
        status.setText(R.string.testing)
        val token = prefs.token
        val nuggetDb = prefs.databaseId
        val tasksDb = prefs.tasksDbId
        val projectsDb = prefs.projectsDbId
        Thread {
            val client = NotionClient(token)
            val ok = getString(R.string.ok)
            val nuggets = runCatching { client.fetchOptions(nuggetDb, "Theme") }
                .onSuccess { if (it.isNotEmpty()) prefs.themes = it }
                .fold({ ok }, { it.message ?: "error" })
            val tasks = runCatching { client.fetchOptions(tasksDb, "Priority") }
                .onSuccess { if (it.isNotEmpty()) prefs.priorities = it }
                .fold({ ok }, { it.message ?: "error" })
            val projects = runCatching { client.fetchProjects(projectsDb) }
                .onSuccess { if (it.isNotEmpty()) prefs.projects = it }
                .fold({ "$ok (${it.size} open)" }, { e -> e.message ?: "error" })
            runOnUiThread {
                status.text = getString(R.string.test_result, nuggets, tasks, projects)
            }
        }.start()
    }
}
