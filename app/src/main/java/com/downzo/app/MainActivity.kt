package com.downzo.app

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                        Button(onClick = { download(link) }) {
                            Text("Download")
                        }
                    }
                }
            }
        }
    }

    private fun download(link: String) {
        val uri = Uri.parse(link.trim())
        val name = uri.lastPathSegment ?: ""
        val isVideo = name.endsWith(".mp4", true) || name.endsWith(".webm", true)

        if (uri.scheme != "https" || !isVideo) {
            toast("Paste a direct MP4 or WebM link")
            return
        }

        val request = DownloadManager.Request(uri)
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)

        getSystemService(DownloadManager::class.java).enqueue(request)
        toast("Downloading")
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
