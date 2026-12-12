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
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)

        tokenField = findViewById(R.id.token)
        dbField = findViewById(R.id.database)
        status = findViewById(R.id.status)

        tokenField.setText(prefs.token)
        dbField.setText(prefs.databaseId)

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
        dbField.setText(prefs.databaseId)
        if (!prefs.isConfigured) {
            status.setText(R.string.missing_fields)
            return
        }
        status.setText(R.string.testing)
        val token = prefs.token
        val db = prefs.databaseId
        Thread {
            val result = runCatching { NotionClient(token).fetchThemes(db) }
            runOnUiThread {
                result.onSuccess {
                    if (it.isNotEmpty()) prefs.themes = it
                    status.text = getString(R.string.connected, it.size)
                }.onFailure {
                    status.text = getString(R.string.failed, it.message ?: "unknown error")
                }
            }
        }.start()
    }
}
