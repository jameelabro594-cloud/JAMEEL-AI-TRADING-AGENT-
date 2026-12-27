package com.agent.trader.ai

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.agent.trader.capture.ScreenCaptureService
import com.agent.trader.model.*
import com.agent.trader.voice.VoiceAssistantManager
import kotlinx.coroutines.*

/** Repository/service layer shared by the activity and overlay. */
object Agent {
    private const val COOLDOWN_MS = 10_000L
    private val scope = MainScope()
    private var last = -COOLDOWN_MS
    private var busy = false
    val history = mutableStateListOf<TradingSignal>()
    var status by mutableStateOf("Start capture, then open your chart.")
    lateinit var voice: VoiceAssistantManager
        private set

    fun init(c: Context) {
        if (!::voice.isInitialized) voice = VoiceAssistantManager(c.applicationContext)
    }

    fun prefs(c: Context) = EncryptedSharedPreferences.create(
        c, "secure", MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun analyze(c: Context, delayMs: Long, question: String = "", done: () -> Unit = {}) {
        val app = c.applicationContext
        val wait = COOLDOWN_MS - (SystemClock.elapsedRealtime() - last)
        if (busy || wait > 0) {
            report(if (busy) "Still analyzing" else "Wait ${wait / 1000 + 1} seconds")
            done()
            return
        }
        busy = true
        scope.launch {
            try {
                status = "Capturing in ${delayMs / 1000.0} s"
                delay(delayMs)
                val frame = ScreenCaptureService.instance?.grab() ?: error("No frame. Start capture first.")
                done()
                last = SystemClock.elapsedRealtime()
                status = "Analyzing"
                val p = prefs(app)
                val key = p.getString("key", "").orEmpty()
                val model = p.getString("model", "").orEmpty()
                val result = if (key.isBlank() || model.isBlank()) {
                    TradingSignal(Signal.NEUTRAL, 0, "unknown", emptyList(),
                        "Mock mode. Add an API key and model in Settings.", true)
                } else withContext(Dispatchers.IO) {
                    TradingVisionClient(p.getString("url", DEFAULT_URL)!!, key, model).analyze(frame, question)
                }
                history.add(0, result)
                report("${if (result.isMock) "Mock. " else ""}${result.signal.spoken}, confidence ${result.confidence}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report("Analysis failed: ${e.message}")
            } finally {
                busy = false
                done()
            }
        }
    }

    private fun report(text: String) {
        status = text
        voice.speak(text)
    }

    const val DEFAULT_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
}
