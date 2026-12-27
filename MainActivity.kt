package com.agent.trader

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import com.agent.trader.ai.Agent
import com.agent.trader.capture.ScreenCaptureService
import com.agent.trader.model.Signal
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Agent.init(this)
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFFFFC43D), background = Color(0xFF101A2B))) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    var settings by remember { mutableStateOf(false) }
    val projection = rememberLauncherForActivityResult(StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == ComponentActivity.RESULT_OK && data != null)
            ContextCompat.startForegroundService(ctx, Intent(ctx, ScreenCaptureService::class.java)
                .putExtra("code", r.resultCode).putExtra("data", data))
    }
    val notify = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun listen() = Agent.voice.listen({ said ->
        Agent.analyze(ctx, 5000, said)
    }, { Agent.status = it })
    val mic = rememberLauncherForActivityResult(RequestPermission()) { if (it) listen() }

    Column(Modifier.safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Trading Agent", style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodySmall)
        Text(Agent.status, color = MaterialTheme.colorScheme.primary)
        Button({
            if (!Settings.canDrawOverlays(ctx)) ctx.startActivity(Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            else projection.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        }, Modifier.fillMaxWidth()) { Text("Start capture") }
        Button({ Agent.analyze(ctx, 5000) }, Modifier.fillMaxWidth()) { Text("Analyze now (5 s to open chart)") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ ctx.stopService(Intent(ctx, ScreenCaptureService::class.java)) }) { Text("Stop") }
            OutlinedButton({ mic.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Speak") }
            OutlinedButton({ settings = true }) { Text("Settings") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Agent.history.isEmpty()) item { Text("No signals yet.") }
            items(Agent.history) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        val color = when (s.signal) {
                            Signal.UP, Signal.STRONG_UP -> Color(0xFF4CD6A0)
                            Signal.DOWN, Signal.STRONG_DOWN -> Color(0xFFFF7A7A)
                            Signal.NEUTRAL -> Color.LightGray
                        }
                        Text("${s.signal.spoken}  ${s.confidence}%${if (s.isMock) " (mock)" else ""}",
                            color = color, style = MaterialTheme.typography.titleLarge)
                        Text("${DateFormat.getTimeInstance().format(Date(s.time))}, timeframe ${s.timeframeGuess}")
                        if (s.keyLevels.isNotEmpty()) Text("Levels: ${s.keyLevels.joinToString()}")
                        Text(s.rationale)
                    }
                }
            }
        }
    }
    if (settings) KeyDialog { settings = false }
}

@Composable
private fun KeyDialog(close: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { Agent.prefs(ctx) }
    var key by remember { mutableStateOf(p.getString("key", "").orEmpty()) }
    var model by remember { mutableStateOf(p.getString("model", "").orEmpty()) }
    var url by remember { mutableStateOf(p.getString("url", Agent.DEFAULT_URL).orEmpty()) }
    AlertDialog(onDismissRequest = close,
        title = { Text("AI settings") },
        text = {
            Column {
                OutlinedTextField(key, { key = it }, label = { Text("API key") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(model, { model = it }, label = { Text("Vision model name") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("Chat completions URL") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton({
                p.edit().putString("key", key.trim()).putString("model", model.trim())
                    .putString("url", url.trim()).apply()
                close()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
