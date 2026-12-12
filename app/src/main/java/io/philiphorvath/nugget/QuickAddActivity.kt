package io.philiphorvath.nugget

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class QuickAddActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var input: EditText
    private lateinit var themeButton: Button
    private lateinit var saveButton: Button
    private lateinit var progress: ProgressBar
    private lateinit var error: TextView

    private val selectedThemes = linkedSetOf<String>()
    private var saved = false
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        if (!prefs.isConfigured) {
            Toast.makeText(this, R.string.setup_first, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SettingsActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_quick_add)
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )

        input = findViewById(R.id.input)
        themeButton = findViewById(R.id.themes)
        saveButton = findViewById(R.id.save)
        progress = findViewById(R.id.progress)
        error = findViewById(R.id.error)

        findViewById<Button>(R.id.cancel).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.mic).setOnClickListener { startVoice() }
        themeButton.setOnClickListener { pickThemes() }
        saveButton.setOnClickListener { save() }

        input.setText(prefs.draft)
        input.setSelection(input.text.length)
        handleIntent(intent)
        refreshThemesInBackground()
        input.requestFocus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val shared = listOfNotNull(
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
                intent.getStringExtra(Intent.EXTRA_TEXT)
            ).filter { it.isNotBlank() }.distinct().joinToString("\n")
            if (shared.isNotBlank()) appendText(shared)
        }
        if (intent.getBooleanExtra(EXTRA_VOICE, false)) {
            intent.removeExtra(EXTRA_VOICE)
            startVoice()
        }
    }

    private fun appendText(text: String) {
        val current = input.text.toString()
        val joined = if (current.isBlank()) text else current.trimEnd() + "\n" + text
        input.setText(joined)
        input.setSelection(input.text.length)
    }

    // ---- Voice ----

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.speak_prompt))
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, REQ_VOICE)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_voice, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) appendText(text)
        }
    }

    // ---- Themes ----

    private fun refreshThemesInBackground() {
        val token = prefs.token
        val db = prefs.databaseId
        Thread {
            runCatching { NotionClient(token).fetchThemes(db) }
                .onSuccess { if (it.isNotEmpty()) prefs.themes = it }
        }.start()
    }

    private fun pickThemes() {
        val options = prefs.themes
        if (options.isEmpty()) {
            Toast.makeText(this, R.string.themes_loading, Toast.LENGTH_SHORT).show()
            refreshThemesInBackground()
            return
        }
        val checked = BooleanArray(options.size) { options[it] in selectedThemes }
        AlertDialog.Builder(this)
            .setTitle(R.string.themes)
            .setMultiChoiceItems(options.toTypedArray(), checked) { _, which, isChecked ->
                if (isChecked) selectedThemes.add(options[which]) else selectedThemes.remove(options[which])
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> updateThemeLabel() }
            .show()
    }

    private fun updateThemeLabel() {
        themeButton.text = if (selectedThemes.isEmpty()) {
            getString(R.string.themes)
        } else {
            selectedThemes.joinToString(", ")
        }
    }

    // ---- Save ----

    private fun save() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            input.error = getString(R.string.empty)
            return
        }
        if (saving) return
        setSaving(true)
        val token = prefs.token
        val db = prefs.databaseId
        val themes = selectedThemes.toList()
        Thread {
            val result = runCatching { NotionClient(token).createNugget(db, text, themes) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess {
                    saved = true
                    prefs.draft = ""
                    Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
                    finish()
                }.onFailure {
                    setSaving(false)
                    error.text = it.message ?: it.javaClass.simpleName
                    error.visibility = View.VISIBLE
                }
            }
        }.start()
    }

    private fun setSaving(on: Boolean) {
        saving = on
        saveButton.isEnabled = !on
        progress.visibility = if (on) View.VISIBLE else View.GONE
        if (on) error.visibility = View.GONE
    }

    override fun onStop() {
        super.onStop()
        // Keep unsaved text so an accidental tap outside the dialog loses nothing.
        if (!saved && ::input.isInitialized) prefs.draft = input.text.toString()
    }

    companion object {
        const val EXTRA_VOICE = "voice"
        private const val REQ_VOICE = 1
    }
}
