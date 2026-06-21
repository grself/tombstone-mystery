package com.tombstone.mystery

import android.content.Context
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var storyText: TextView
    private lateinit var storyScrollView: ScrollView
    private lateinit var choiceButtons: List<Button>
    private lateinit var freeTextInput: EditText
    private lateinit var sendButton: Button
    private lateinit var loadingBar: ProgressBar

    private val gameState = GameState()
    private lateinit var apiService: ClaudeApiService
    private val gson = Gson()
    private var isGameOver = false
    private var currentBackdrop: Backdrop = Backdrop.NEWSPAPER_WAR

    companion object {
        private const val PREFS_NAME = "tombstone_save"
        private const val KEY_MESSAGES = "messages"
        private const val KEY_STORY = "story_text"
        private const val KEY_BACKDROP = "backdrop"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.title = getString(R.string.app_name)

        storyText = findViewById(R.id.storyText)
        storyScrollView = findViewById(R.id.storyScrollView)
        freeTextInput = findViewById(R.id.freeTextInput)
        sendButton = findViewById(R.id.sendButton)
        loadingBar = findViewById(R.id.loadingBar)

        choiceButtons = listOf(
            findViewById(R.id.choice1),
            findViewById(R.id.choice2),
            findViewById(R.id.choice3),
            findViewById(R.id.choice4)
        )

        apiService = ClaudeApiService(BuildConfig.ANTHROPIC_API_KEY)

        sendButton.setOnClickListener { submitFreeText() }

        freeTextInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitFreeText()
                true
            } else false
        }

        if (hasSavedGame()) {
            AlertDialog.Builder(this)
                .setTitle(R.string.resume_title)
                .setMessage(R.string.resume_message)
                .setPositiveButton(R.string.resume_confirm) { _, _ -> resumeGame() }
                .setNegativeButton(R.string.new_game_confirm) { _, _ ->
                    clearSavedGame()
                    showBackdropDialog(cancelable = false) { startNewGame(it) }
                }
                .setCancelable(false)
                .show()
        } else {
            showBackdropDialog(cancelable = false) { startNewGame(it) }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_new_game -> { confirmNewGame(); true }
            R.id.action_quit -> { confirmQuit(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    // ── Save / Load ─────────────────────────────────────────────────────────

    private fun hasSavedGame(): Boolean {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains(KEY_MESSAGES)
    }

    private fun saveGame() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_MESSAGES, gson.toJson(gameState.toList()))
            .putString(KEY_STORY, storyText.text.toString())
            .putString(KEY_BACKDROP, currentBackdrop.name)
            .apply()
    }

    private fun clearSavedGame() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun resumeGame() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val messagesJson = prefs.getString(KEY_MESSAGES, null) ?: run {
            showBackdropDialog(cancelable = false) { startNewGame(it) }
            return
        }
        val savedStory = prefs.getString(KEY_STORY, "") ?: ""
        val backdropName = prefs.getString(KEY_BACKDROP, Backdrop.NEWSPAPER_WAR.name) ?: Backdrop.NEWSPAPER_WAR.name
        currentBackdrop = try { Backdrop.valueOf(backdropName) } catch (e: Exception) { Backdrop.NEWSPAPER_WAR }

        val type = object : TypeToken<List<Message>>() {}.type
        val messages: List<Message> = gson.fromJson(messagesJson, type)

        gameState.reset()
        messages.forEach { gameState.messages.add(it) }

        storyText.text = savedStory
        appendText("\n\n${"─".repeat(32)}\n")
        appendText("\n${getString(R.string.resuming)}")

        hideChoices()
        freeTextInput.isEnabled = false
        sendButton.isEnabled = false

        sendAction(
            "[Resuming after a break] In 1-2 sentences, remind me where the investigation " +
            "stands. Then give me my options to continue."
        )
    }

    // ── Game flow ────────────────────────────────────────────────────────────

    private fun confirmNewGame() {
        if (gameState.toList().isEmpty()) {
            showBackdropDialog(cancelable = false) { startNewGame(it) }
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.new_game_title)
            .setMessage(R.string.new_game_message)
            .setPositiveButton(R.string.new_game_confirm) { _, _ ->
                clearSavedGame()
                showBackdropDialog(cancelable = true) { startNewGame(it) }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showBackdropDialog(cancelable: Boolean, onSelected: (Backdrop) -> Unit) {
        val backdrops = Backdrop.values()
        val items = backdrops.map { b -> "${b.displayName}  ·  ${b.era}\n${b.tagline}" }.toTypedArray()
        var selected = 0
        val builder = AlertDialog.Builder(this)
            .setTitle(getString(R.string.backdrop_dialog_title))
            .setSingleChoiceItems(items, 0) { _, which -> selected = which }
            .setPositiveButton(getString(R.string.begin_investigation)) { _, _ -> onSelected(backdrops[selected]) }
            .setCancelable(cancelable)
        if (cancelable) {
            builder.setNegativeButton(R.string.cancel, null)
        }
        builder.show()
    }

    private fun confirmQuit() {
        if (isGameOver) {
            AlertDialog.Builder(this)
                .setTitle("Game Complete")
                .setMessage("This mystery is solved. Start a new game?")
                .setPositiveButton(R.string.new_game_confirm) { _, _ ->
                    clearSavedGame()
                    showBackdropDialog(cancelable = true) { startNewGame(it) }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        if (gameState.toList().isEmpty()) {
            moveTaskToBack(true)
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.quit_title)
            .setMessage(R.string.quit_message)
            .setPositiveButton(R.string.quit_confirm) { _, _ ->
                saveGame()
                moveTaskToBack(true)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun startNewGame(backdrop: Backdrop) {
        currentBackdrop = backdrop
        isGameOver = false
        gameState.reset()
        storyText.text = getString(R.string.starting)
        hideChoices()
        freeTextInput.isEnabled = false
        sendButton.isEnabled = false

        sendAction(
            "Begin a new game. First, silently generate the mystery. Then open with Parsons " +
            "writing a brief morning journal entry that hints at the unease in town, then " +
            "transition to the moment he learns something is wrong."
        )
    }

    private fun submitFreeText() {
        val text = freeTextInput.text.toString().trim()
        if (text.isNotEmpty()) {
            freeTextInput.text.clear()
            sendAction(text)
        }
    }

    private fun sendAction(action: String) {
        setLoading(true)
        gameState.addUserMessage(action)

        lifecycleScope.launch {
            try {
                val response = apiService.sendMessage(
                    systemPrompt = SystemPrompt.build(currentBackdrop),
                    messages = gameState.toList()
                )
                gameState.addAssistantMessage(response.rawContent)
                displayResponse(response)
            } catch (e: Exception) {
                appendText("\n\n[${getString(R.string.error_prefix)}${e.message}]")
            } finally {
                setLoading(false)
            }
        }
    }

    // ── Display ──────────────────────────────────────────────────────────────

    private fun displayResponse(response: ClaudeResponse) {
        if (gameState.messages.size <= 2) {
            storyText.text = response.narrative
        } else {
            appendText("\n\n${response.narrative}")
        }

        if (!response.journalNote.isNullOrBlank()) {
            appendText("\n\n— ${response.journalNote}")
        }

        appendText("\n\n${"─".repeat(32)}\n")

        if (response.gameOver) {
            isGameOver = true
            clearSavedGame()
            if (!response.resolution.isNullOrBlank()) {
                appendText("\n\n${response.resolution}")
            }
            appendText("\n\n★  THE END  ★")
            hideChoices()
            freeTextInput.isEnabled = false
            sendButton.isEnabled = false
        } else {
            showChoices(response.choices)
            freeTextInput.isEnabled = true
            sendButton.isEnabled = true
        }

        scrollToBottom()
    }

    private fun appendText(text: String) {
        storyText.append(text)
    }

    private fun showChoices(choices: List<String>) {
        choiceButtons.forEachIndexed { index, button ->
            if (index < choices.size && choices[index].isNotBlank()) {
                button.text = choices[index]
                button.visibility = View.VISIBLE
                button.isEnabled = true
                button.setOnClickListener { sendAction(choices[index]) }
            } else {
                button.visibility = View.GONE
            }
        }
    }

    private fun hideChoices() {
        choiceButtons.forEach { it.visibility = View.GONE }
    }

    private fun setLoading(loading: Boolean) {
        loadingBar.visibility = if (loading) View.VISIBLE else View.GONE
        choiceButtons.forEach { it.isEnabled = !loading }
        freeTextInput.isEnabled = !loading
        sendButton.isEnabled = !loading
    }

    private fun scrollToBottom() {
        storyScrollView.post { storyScrollView.fullScroll(View.FOCUS_DOWN) }
    }
}
