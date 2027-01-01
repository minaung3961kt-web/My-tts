package com.myanmar.aistudio

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.setPadding
import androidx.core.view.updatePadding
import dev.amkyaw.nara.core.NaraEngine
import dev.amkyaw.nara.core.NaraRules
import dev.amkyaw.nara.core.Phonemizer
import dev.amkyaw.nara.core.VoiceStore
import dev.amkyaw.nara.core.WavWriter
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var textInput: EditText
    private lateinit var voicePicker: Spinner
    private lateinit var speedBar: SeekBar
    private lateinit var download: Button
    private lateinit var generate: Button
    private lateinit var play: Button
    private lateinit var save: Button
    private var player: MediaPlayer? = null
    private val store by lazy { VoiceStore(File(filesDir, "nara/voices")) }
    private val voice: String get() = VoiceStore.VOICES[voicePicker.selectedItemPosition]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24))
        }
        page.addView(TextView(this).apply { text = "MyanmarAIStudio"; textSize = 26f })
        page.addView(TextView(this).apply { text = "Offline Myanmar + English TTS"; textSize = 15f })

        voicePicker = Spinner(this)
        voicePicker.id = R.id.voice_picker
        voicePicker.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            VoiceStore.VOICES.map { VoiceStore.LABELS[it] ?: it }
        )
        page.addView(label("Voice"))
        page.addView(voicePicker, matchWidth())

        download = button("Download voice (about 181 MB)") { downloadVoice() }
        page.addView(download)

        page.addView(label("Text"))
        textInput = EditText(this).apply {
            id = R.id.text_input
            hint = "ဒီနေရာမှာ စာသားရိုက်ထည့်ပါ..."
            minLines = 4
            gravity = Gravity.TOP
        }
        page.addView(textInput, matchWidth())

        val speedLabel = label("Speed 1.0x")
        speedBar = SeekBar(this).apply {
            id = R.id.speed_bar
            max = 10 // 0.5x to 1.5x
            progress = 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    speedLabel.text = "Speed ${speed()}x"
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        page.addView(speedLabel)
        page.addView(speedBar, matchWidth())

        generate = button("Generate speech") { generateSpeech() }
        play = button("Play / Stop") { togglePlayback() }
        save = button("Save WAV") { chooseSaveLocation() }
        page.addView(generate)
        page.addView(play)
        page.addView(save)

        status = TextView(this).apply { textSize = 14f }
        page.addView(status)

        val scroll = ScrollView(this).apply { addView(page) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(scroll)

        voicePicker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                refresh()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        refresh()
    }

    private fun speed(): Float = (speedBar.progress + 5) / 10f

    private fun refresh() {
        val ready = store.isReady(voice)
        download.isEnabled = !busy && !ready
        generate.isEnabled = !busy && ready
        play.isEnabled = !busy && lastAudio?.exists() == true
        save.isEnabled = play.isEnabled
        if (!busy) {
            status.text = if (ready) "အသံ အသင့်ဖြစ်ပါပြီ။" else "အသံကို အရင် Download လုပ်ပါ။"
        }
    }

    /** Runs [work] off the main thread; [done] runs back on it if this screen still exists. */
    private fun runTask(message: String, work: () -> Unit, done: () -> Unit) {
        busy = true
        refresh()
        status.text = message
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        worker.execute {
            // Throwable, so that native library or memory errors are shown instead of crashing
            val error = try { work(); null } catch (e: Throwable) { e }
            runOnUiThread {
                busy = false
                if (isDestroyed) return@runOnUiThread
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                refresh()
                if (error == null) done() else status.text = "Error: ${error.message ?: error.toString()}"
            }
        }
    }

    private fun downloadVoice() {
        val id = voice
        var shown = ""
        runTask("Downloading...", {
            store.ensure(id) { file, bytes, total ->
                val text = if (total > 0) "$file ${bytes * 100 / total}%" else "$file ${bytes shr 20} MB"
                if (text != shown) {
                    shown = text
                    runOnUiThread { status.text = "Downloading $text" }
                }
            }
        }) { status.text = "Download ပြီးပါပြီ။" }
    }

    private fun generateSpeech() {
        val text = textInput.text.toString()
        if (text.isBlank()) {
            status.text = "စာသား အရင်ရိုက်ထည့်ပါ။"
            return
        }
        stopPlayback()
        val id = voice
        val rate = speed()
        val assetManager = applicationContext.assets
        val output = File(cacheDir, "speech.wav")
        runTask("အသံ ထုတ်နေပါသည်...", {
            val rules = phonemizer ?: NaraRules.load { name ->
                assetManager.open("nara/$name").use { it.readBytes() }
            }.also { phonemizer = it }
            var active = engine
            if (active == null || active.voiceId != id) {
                active?.close()
                engine = null
                active = NaraEngine(store.dir(id), id, rules)
                engine = active
            }
            lastAudio = null
            WavWriter.write(active.synthesize(text, rate), active.sampleRate, output)
            lastAudio = output
        }) { togglePlayback() }
    }

    private fun togglePlayback() {
        if (player != null) {
            stopPlayback()
            return
        }
        val file = lastAudio ?: return
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopPlayback() }
                prepare()
                start()
            }
        } catch (e: Exception) {
            stopPlayback()
            status.text = "Error: ${e.message}"
        }
    }

    private fun stopPlayback() {
        player?.release()
        player = null
    }

    private fun chooseSaveLocation() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/wav"
            putExtra(Intent.EXTRA_TITLE, "speech_${System.currentTimeMillis()}.wav")
        }
        try {
            startActivityForResult(intent, REQUEST_SAVE)
        } catch (e: android.content.ActivityNotFoundException) {
            status.text = "No file manager found."
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SAVE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val source = lastAudio ?: return
        val resolver = applicationContext.contentResolver
        runTask("Saving...", {
            val target = resolver.openOutputStream(uri) ?: error("cannot open the file")
            target.use { out -> source.inputStream().use { it.copyTo(out) } }
        }) { status.text = "သိမ်းပြီးပါပြီ။" }
    }

    override fun onStop() {
        stopPlayback()
        super.onStop()
    }

    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setPadding(0, dp(20), 0, dp(6))
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    // Process-wide, so a recreated screen never loads a second model or runs a second download
    private companion object {
        const val REQUEST_SAVE = 1
        val worker = Executors.newSingleThreadExecutor()
        var engine: NaraEngine? = null
        var phonemizer: Phonemizer? = null
        var lastAudio: File? = null
        var busy = false
    }
}
