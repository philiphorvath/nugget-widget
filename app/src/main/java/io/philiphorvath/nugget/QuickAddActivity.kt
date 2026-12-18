package io.philiphorvath.nugget

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.TextUtils
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class QuickAddActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var input: EditText
    private lateinit var modeGroup: RadioGroup
    private lateinit var themeButton: Button
    private lateinit var taskFields: View
    private lateinit var projectButton: Button
    private lateinit var priorityButton: Button
    private lateinit var dueButton: Button
    private lateinit var saveButton: Button
    private lateinit var progress: ProgressBar
    private lateinit var error: TextView

    private var mode = Prefs.MODE_NUGGET
    private val selectedThemes = linkedSetOf<String>()
    private var project: Pair<String, String>? = null // (name, id)
    private var priority: String? = null
    private var due: LocalDate? = null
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
        modeGroup = findViewById(R.id.mode)
        themeButton = findViewById(R.id.themes)
        taskFields = findViewById(R.id.task_fields)
        projectButton = findViewById(R.id.project)
        priorityButton = findViewById(R.id.priority)
        dueButton = findViewById(R.id.due)
        saveButton = findViewById(R.id.save)
        progress = findViewById(R.id.progress)
        error = findViewById(R.id.error)

        findViewById<Button>(R.id.cancel).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.mic).setOnClickListener { startVoice() }
        themeButton.setOnClickListener { pickThemes() }
        projectButton.setOnClickListener { pickProject() }
        priorityButton.setOnClickListener { pickPriority() }
        dueButton.setOnClickListener { pickDue() }
        saveButton.setOnClickListener { save() }

        input.setText(prefs.draft)
        input.setSelection(input.text.length)

        mode = prefs.mode
        modeGroup.check(if (mode == Prefs.MODE_TASK) R.id.mode_task else R.id.mode_nugget)
        applyMode()
        modeGroup.setOnCheckedChangeListener { _, id ->
            mode = if (id == R.id.mode_task) Prefs.MODE_TASK else Prefs.MODE_NUGGET
            prefs.mode = mode
            applyMode()
        }

        handleIntent(intent)
        refreshOptionsInBackground()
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

    // ---- Mode ----

    private fun applyMode() {
        val isTask = mode == Prefs.MODE_TASK
        themeButton.visibility = if (isTask) View.GONE else View.VISIBLE
        taskFields.visibility = if (isTask) View.VISIBLE else View.GONE
        input.setHint(if (isTask) R.string.hint_task else R.string.hint)
        error.visibility = View.GONE
        showRecent(prefs.recent(mode))
        refreshRecentInBackground(mode)
    }

    private fun dbFor(m: String) = if (m == Prefs.MODE_TASK) prefs.tasksDbId else prefs.databaseId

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

    // ---- Recent items ----

    private fun refreshRecentInBackground(m: String) {
        val token = prefs.token
        val db = dbFor(m)
        Thread {
            runCatching { NotionClient(token).fetchRecent(db, 3) }.onSuccess { items ->
                prefs.setRecent(m, items)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && mode == m) showRecent(items)
                }
            }
        }.start()
    }

    private fun showRecent(items: List<Pair<String, String>>) {
        val list = findViewById<LinearLayout>(R.id.recent_list)
        list.removeAllViews()
        if (items.isEmpty()) {
            list.visibility = View.GONE
            return
        }
        list.visibility = View.VISIBLE
        val pad = (6 * resources.displayMetrics.density).toInt()
        items.forEach { (title, url) ->
            val row = TextView(this)
            row.text = "↗  $title"
            row.maxLines = 1
            row.ellipsize = TextUtils.TruncateAt.END
            row.textSize = 14f
            row.alpha = 0.75f
            row.setPadding(0, pad, 0, pad)
            row.setOnClickListener { openUrl(url) }
            list.addView(row)
        }
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, url, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- Options (themes, priorities, projects) ----

    private fun refreshOptionsInBackground() {
        val token = prefs.token
        val nuggetDb = prefs.databaseId
        val tasksDb = prefs.tasksDbId
        val projectsDb = prefs.projectsDbId
        Thread {
            val client = NotionClient(token)
            runCatching { client.fetchOptions(nuggetDb, "Theme") }
                .onSuccess { if (it.isNotEmpty()) prefs.themes = it }
            runCatching { client.fetchOptions(tasksDb, "Priority") }
                .onSuccess { if (it.isNotEmpty()) prefs.priorities = it }
            runCatching { client.fetchProjects(projectsDb) }
                .onSuccess { if (it.isNotEmpty()) prefs.projects = it }
        }.start()
    }

    private fun notLoaded() {
        Toast.makeText(this, R.string.options_loading, Toast.LENGTH_SHORT).show()
        refreshOptionsInBackground()
    }

    private fun pickThemes() {
        val options = prefs.themes
        if (options.isEmpty()) return notLoaded()
        val checked = BooleanArray(options.size) { options[it] in selectedThemes }
        AlertDialog.Builder(this)
            .setTitle(R.string.themes)
            .setMultiChoiceItems(options.toTypedArray(), checked) { _, which, isChecked ->
                if (isChecked) selectedThemes.add(options[which]) else selectedThemes.remove(options[which])
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                themeButton.text = if (selectedThemes.isEmpty()) getString(R.string.themes)
                else selectedThemes.joinToString(", ")
            }
            .show()
    }

    private fun pickProject() {
        val projects = prefs.projects
        if (projects.isEmpty()) return notLoaded()
        val labels = arrayOf(getString(R.string.no_project)) + projects.map { it.first }
        AlertDialog.Builder(this)
            .setTitle(R.string.project)
            .setItems(labels) { _, which ->
                project = if (which == 0) null else projects[which - 1]
                projectButton.text = project?.let { "📁  ${it.first}" } ?: getString(R.string.project_none)
            }
            .show()
    }

    private fun pickPriority() {
        val options = prefs.priorities
        if (options.isEmpty()) return notLoaded()
        val labels = arrayOf(getString(R.string.no_priority)) + options
        AlertDialog.Builder(this)
            .setTitle(R.string.priority)
            .setItems(labels) { _, which ->
                priority = if (which == 0) null else options[which - 1]
                priorityButton.text = priority?.let { "⚑  $it" } ?: getString(R.string.priority_none)
            }
            .show()
    }

    private fun pickDue() {
        val labels = arrayOf(
            getString(R.string.no_date), getString(R.string.today),
            getString(R.string.tomorrow), getString(R.string.pick_date)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.due)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> setDue(null)
                    1 -> setDue(LocalDate.now())
                    2 -> setDue(LocalDate.now().plusDays(1))
                    else -> {
                        val d = due ?: LocalDate.now()
                        DatePickerDialog(this, { _, y, m, day ->
                            setDue(LocalDate.of(y, m + 1, day))
                        }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }
                }
            }
            .show()
    }

    private fun setDue(date: LocalDate?) {
        due = date
        dueButton.text = date?.let {
            "📅  " + it.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
        } ?: getString(R.string.due_none)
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
        val m = mode
        val db = dbFor(m)
        val themes = selectedThemes.toList()
        val projectId = project?.second
        val prio = priority
        val dueIso = due?.toString()
        Thread {
            val result = runCatching {
                val client = NotionClient(token)
                if (m == Prefs.MODE_TASK) client.createTask(db, text, projectId, prio, dueIso)
                else client.createNugget(db, text, themes)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess {
                    saved = true
                    prefs.draft = ""
                    val msg = if (m == Prefs.MODE_TASK) R.string.saved_task else R.string.saved
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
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
