package com.downzo.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""

        setContent {
            DownzoApp(sharedText) { url ->
                downloadVideo(url)
            }
        }
    }

    private fun downloadVideo(url: String) {
        try {
            val uri = Uri.parse(url.trim())
            val scheme = uri.scheme?.lowercase()
            val extension = uri.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.lowercase()

            val allowedExtensions = listOf(
                "mp4", "m4v", "webm", "mov",
                "3gp", "ogv", "ogg"
            )

            if (scheme !in listOf("http", "https")) {
                Toast.makeText(this, "Enter a valid video link", Toast.LENGTH_LONG).show()
                return
            }

            if (extension !in allowedExtensions) {
                Toast.makeText(
                    this,
                    "Use a direct video-file link (MP4, WebM, MOV, etc.)",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            val request = DownloadManager.Request(uri)
                .setTitle("DOWNZO Video")
                .setDescription("Downloading your video")
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "DOWNZO_${System.currentTimeMillis()}.$extension"
                )
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)

            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)

            Toast.makeText(this, "Download started!", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Toast.makeText(this, "Could not start download", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun DownzoApp(
    sharedText: String,
    onDownload: (String) -> Unit
) {
    var url by remember { mutableStateOf(sharedText) }

    val background = Color(0xFF09090F)
    val purple = Color(0xFF8957FF)
    val card = Color(0xFF171722)

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(45.dp))

                Text(
                    text = "DOWNZO",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )

                Text(
                    text = "YOUR VIDEO. YOUR DOWNLOAD.",
                    fontSize = 11.sp,
                    color = purple,
                    letterSpacing = 2.sp
                )

                Spacer(Modifier.height(45.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = card),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            "Download video",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            "Paste a direct video-file link below.",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )

                        Spacer(Modifier.height(18.dp))

                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("Paste video URL")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri
                            ),
                            minLines = 2,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = purple,
                                unfocusedBorderColor = Color.DarkGray,
                                cursorColor = purple
                            )
                        )

                        Spacer(Modifier.height(18.dp))

                        Button(
                            onClick = { onDownload(url) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = purple
                            )
                        ) {
                            Text(
                                "DOWNLOAD VIDEO",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(25.dp))

                Text(
                    "SIMPLE  •  FAST  •  DIRECT",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )

                Spacer(Modifier.weight(1f))

                Text(
                    "DOWNZO  •  VERSION 1.0",
                    color = Color.DarkGray,
                    fontSize = 11.sp
                )

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
