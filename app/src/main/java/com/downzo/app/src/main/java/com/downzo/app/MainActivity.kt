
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
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.Executors

data class MediaResult(
    val url: String,
    val mime: String
)

class MainActivity : ComponentActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""

        setContent {
            DownzoApp(sharedText) { link, update ->
                executor.execute {
                    try {
                        update("Checking your link...")

                        val media = resolveMedia(link)

                        runOnUiThread {
                            update("Video found! Starting download...")
                            downloadVideo(media)
                            update("Download started. Check your notifications.")
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            update(e.message ?: "Could not find a downloadable video.")
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun resolveMedia(input: String): MediaResult {
        val raw = input.trim()

        val link = if (raw.startsWith("http://") ||
            raw.startsWith("https://")) {
            raw
        } else {
            "https://$raw"
        }

        val uri = Uri.parse(link)

        require(uri.scheme in listOf("http", "https")) {
            "Please enter a valid website link."
        }

        // First, check whether the supplied link is already a video file.
        val directMime = checkMime(link)

        if (directMime?.startsWith("video/") == true) {
            return MediaResult(link, directMime)
        }

        // Otherwise, inspect the publicly accessible webpage.
        val html = fetchPage(link)

        val candidates = mutableListOf<String>()

        val metaTags = Regex(
            """(?is)<meta\b[^>]*>"""
        ).findAll(html)

        for (match in metaTags) {
            val tag = match.value

            if (tag.contains("og:video", true) ||
                tag.contains("twitter:player:stream", true)) {

                val content = Regex(
                    """(?is)content\s*=\s*["']([^"']+)["']"""
                ).find(tag)?.groupValues?.get(1)

                if (!content.isNullOrBlank()) {
                    candidates.add(content)
                }
            }
        }

        // Look for ordinary HTML video and source elements.
        val videoTags = Regex(
            """(?is)<(?:video|source)\b[^>]*src\s*=\s*["']([^"']+)["']"""
        ).findAll(html)

        videoTags.forEach {
            candidates.add(it.groupValues[1])
        }

        // Look for public video URLs in structured page metadata.
        val jsonVideos = Regex(
            """"contentUrl"\s*:\s*"([^"]+)""""
        ).findAll(html)

        jsonVideos.forEach {
            candidates.add(it.groupValues[1])
        }

        for (candidate in candidates.distinct()) {
            try {
                val absolute = URI(link).resolve(
                    candidate.replace("&amp;", "&")
                ).toString()

                val candidateMime = checkMime(absolute)

                if (candidateMime?.startsWith("video/") == true) {
                    return MediaResult(absolute, candidateMime)
                }
            } catch (_: Exception) {
                // Ignore invalid or unsupported candidates.
            }
        }

        throw Exception(
            "No publicly downloadable video was found. " +
            "This website may restrict external downloads."
        )
    }

    private fun checkMime(link: String): String? {
        val connection = URL(link).openConnection()
            as HttpURLConnection

        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 12000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Range", "bytes=0-0")
            connection.setRequestProperty(
                "User-Agent",
                "DOWNZO Android App"
            )

            val code = connection.responseCode

            if (code !in 200..299) {
                return null
            }

            connection.inputStream.use {
                it.read()
            }

            connection.contentType
                ?.substringBefore(";")
                ?.trim()
                ?.lowercase()
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchPage(link: String): String {
        val connection = URL(link).openConnection()
            as HttpURLConnection

        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 DOWNZO Android"
            )

            val mime = connection.contentType ?: ""

            if (!mime.contains("text/html", true)) {
                throw Exception("This link does not contain a readable webpage.")
            }

            val output = StringBuilder()

            connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(8192)
                var total = 0
                var count: Int

                while (reader.read(buffer).also {
                    count = it
                } > 0 && total < 1_000_000) {
                    val allowed = minOf(
                        count,
                        1_000_000 - total
                    )

                    output.append(buffer, 0, allowed)
                    total += allowed
                }
            }

            output.toString()
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadVideo(media: MediaResult) {
        try {
            val uri = Uri.parse(media.url)

            val extension = when (media.mime.lowercase()) {
                "video/webm" -> "webm"
                "video/quicktime" -> "mov"
                "video/3gpp" -> "3gp"
                "video/x-matroska" -> "mkv"
                else -> "mp4"
            }

            val request = DownloadManager.Request(uri)
                .setTitle("DOWNZO Video")
                .setDescription("Downloading your video")
                .setMimeType(media.mime)
                .setNotificationVisibility(
                    DownloadManager.Request
                        .VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "DOWNZO_${System.currentTimeMillis()}.$extension"
                )
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)

            val manager = getSystemService(
                Context.DOWNLOAD_SERVICE
            ) as DownloadManager

            manager.enqueue(request)

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Download could not start",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}

@Composable
fun DownzoApp(
    sharedText: String,
    onDownload: (String, (String) -> Unit) -> Unit
) {
    var url by remember { mutableStateOf(sharedText) }
    var status by remember { mutableStateOf("Ready to download") }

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
                    "DOWNZO",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )

                Text(
                    "YOUR VIDEO. YOUR DOWNLOAD.",
                    fontSize = 11.sp,
                    color = purple,
                    letterSpacing = 2.sp
                )

                Spacer(Modifier.height(45.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = card
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            "Universal downloader",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            "Paste a video or website link.",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )

                        Spacer(Modifier.height(18.dp))

                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("Paste any video link")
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
                            onClick = {
                                if (url.isBlank()) {
                                    status = "Please paste a link first."
                                } else {
                                    onDownload(url) { message ->
                                        status = message
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = purple
                            )
                        ) {
                            Text(
                                "FIND & DOWNLOAD",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(Modifier.height(15.dp))

                        Text(
                            status,
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(25.dp))

                Text(
                    "SMART  •  SIMPLE  •  DIRECT",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )

                Spacer(Modifier.weight(1f))

                Text(
                    "DOWNZO  •  VERSION 2.0",
                    color = Color.DarkGray,
                    fontSize = 11.sp
                )

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
