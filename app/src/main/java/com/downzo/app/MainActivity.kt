package com.downzo.app

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var status by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var updated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""

        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    var link by remember { mutableStateOf(shared) }
                    Column(Modifier.statusBarsPadding().padding(24.dp)) {
                        Text("Downzo", style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = link,
                            onValueChange = { link = it },
                            label = { Text("Video link") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { download(link) }, enabled = !busy) {
                            Text("Download")
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(status)
                    }
                }
            }
        }
    }

    private fun download(text: String) {
        val url = Regex("https?://\\S+").find(text)?.value
        if (url == null) {
            status = "Paste a video link"
            return
        }
        busy = true
        status = "Preparing..."

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    YoutubeDL.init(applicationContext)
                    FFmpeg.init(applicationContext)
                    if (!updated) {
                        runCatching { YoutubeDL.updateYoutubeDL(applicationContext) }
                        updated = true
                    }
                    val folder = File(
                        Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                        ), "Downzo"
                    )
                    folder.mkdirs()
                    val request = YoutubeDLRequest(url)
                    request.addOption("-o", "${folder.absolutePath}/%(title).80B [%(id)s].%(ext)s")
                    request.addOption("-S", "ext:mp4:m4a")
                    request.addOption("--no-playlist")
                    request.addOption("--no-mtime")
                    YoutubeDL.execute(
                        request,
                        processId = "downzo",
                        redirectErrorStream = false,
                        callback = { progress, _, _ ->
                            if (progress >= 0) status = "Downloading ${progress.toInt()}%"
                        }
                    )
                }
                status = "Saved in Downloads/Downzo"
            } catch (e: Exception) {
                status = "Failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }
}
