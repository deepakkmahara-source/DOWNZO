package com.downzo.app

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Lime = Color(0xFFAEF23A)
private val Card = Color(0xFF131315)
private val Line = Color(0xFF29292D)
private val Grey = Color(0xFF96969C)

data class Quality(val p: Int, val bytes: Long)
data class Item(val title: String, val detail: String, val thumb: String, val path: String)

private fun mb(b: Long) = if (b > 0) "%.1f MB".format(b / 1048576.0) else "Size unknown"
private fun tag(p: Int) = when {
    p >= 2160 -> "4K"; p >= 1440 -> "QHD"; p >= 1080 -> "Full HD"
    p >= 720 -> "HD"; p >= 480 -> "SD"; p > 0 -> "Low Quality"; else -> "Auto"
}
private fun name(p: Int) = if (p > 0) "${p}p" else "Best"

class MainActivity : ComponentActivity() {
    private var link by mutableStateOf("")
    private var status by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var progress by mutableStateOf(-1f)
    private var info by mutableStateOf<VideoInfo?>(null)
    private var infoUrl = ""
    private var qualities by mutableStateOf(listOf<Quality>())
    private var selected by mutableStateOf<Quality?>(null)
    private var history by mutableStateOf(listOf<Item>())
    private var tab by mutableStateOf(0)
    private var updated = false
    private var folderUri by mutableStateOf<String?>(null)

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            setFolder(uri.toString())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        link = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        history = load()
        folderUri = getPreferences(MODE_PRIVATE).getString("folder", null)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Color.Black)) {
                App()
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun App() {
        var settings by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Header { settings = true }
                when (tab) {
                    0 -> Home()
                    1 -> {
                        Heading("History")
                        if (history.isEmpty()) Text("No downloads yet", color = Grey)
                        history.forEach { ItemRow(it) }
                        if (history.isNotEmpty()) {
                            var confirm by remember { mutableStateOf(false) }
                            TextButton({ confirm = true }) { Text("Clear all history") }
                            if (confirm) Confirm("Clear all history? Video files are kept.", { confirm = false }) {
                                history = emptyList()
                                save()
                            }
                        }
                    }
                    2 -> { Heading("Premium"); Text("Coming soon.", color = Grey) }
                    else -> {
                        Heading("About")
                        Text("Downzo by AAGYA Records.\nOnly save videos you have permission to keep.", color = Grey)
                    }
                }
                if (status.isNotEmpty()) Text(status, color = Color.White)
                if (busy) {
                    if (progress >= 0) LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton({ YoutubeDL.destroyProcessById("downzo") }) { Text("Cancel") }
                }
                Spacer(Modifier.height(8.dp))
            }
            Nav()
        }
        val video = info
        if (video != null) {
            ModalBottomSheet(
                onDismissRequest = { info = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Card
            ) { Picker(video) }
        }
        if (settings) AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Settings") },
            text = {
                Column {
                    Text("Save folder: ${folderName()}")
                    TextButton({ pickFolder.launch(null) }, enabled = !busy) { Text("Change folder") }
                    if (folderUri != null) TextButton({ setFolder(null) }, enabled = !busy) {
                        Text("Use default folder")
                    }
                }
            },
            confirmButton = { TextButton({ settings = false }) { Text("OK") } }
        )
    }

    @Composable
    private fun Logo(modifier: Modifier, color: Color) = Canvas(modifier) {
        val path = Path().apply {
            moveTo(size.width * .1f, size.height * .1f)
            lineTo(size.width * .9f, size.height * .5f)
            lineTo(size.width * .1f, size.height * .9f)
            close()
        }
        drawPath(path, color, style = Stroke(size.width * .18f, join = StrokeJoin.Round))
    }

    @Composable
    private fun Header(onSettings: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(Modifier.size(44.dp), Lime)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row {
                    Text("DOWN", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text("ZO", color = Lime, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Text("VIDEO DOWNLOADER", color = Grey, fontSize = 10.sp, letterSpacing = 3.sp)
            }
            IconButton(onSettings, Modifier.clip(CircleShape).background(Card)) {
                Icon(Icons.Filled.Settings, "Settings", tint = Color.White)
            }
        }
    }

    @Composable
    private fun Home() {
        Box(Modifier.fillMaxWidth()) {
            Logo(Modifier.size(130.dp).align(Alignment.CenterEnd), Lime.copy(alpha = .25f))
            Column {
                Text("Download", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text("Any Video.", color = Lime, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text("Fast  •  Simple  •  Powerful", color = Grey)
            }
        }
        Row(
            Modifier.fillMaxWidth().border(1.dp, Line, RoundedCornerShape(18.dp))
                .background(Card, RoundedCornerShape(18.dp)).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton({
                val clip = getSystemService(ClipboardManager::class.java).primaryClip
                link = clip?.getItemAt(0)?.text?.toString() ?: link
            }) { Icon(Icons.Filled.Link, "Paste", tint = Grey) }
            Box(Modifier.weight(1f).padding(vertical = 18.dp)) {
                if (link.isEmpty()) Text("Paste video URL here...", color = Grey)
                BasicTextField(
                    link, { link = it }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Lime)
                )
            }
            IconButton({ link = "" }) { Icon(Icons.Filled.Close, "Clear", tint = Grey) }
        }
        BigButton("Analyze Video", Icons.Filled.PlayArrow, !busy) { analyze() }
        if (history.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Heading("Recent Downloads") }
                Text("See All →", color = Lime, modifier = Modifier.clickable { tab = 1 })
            }
            history.take(3).forEach { ItemRow(it) }
        }
    }

    @Composable
    private fun Heading(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 22.dp).background(Lime, CircleShape))
        Text("  $text", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }

    @Composable
    private fun BigButton(text: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
        Button(
            onClick, Modifier.fillMaxWidth().height(60.dp), enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black)
        ) {
            Icon(icon, null)
            Text("  $text", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun Thumb(url: String) {
        val image by produceState<ImageBitmap?>(null, url) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openStream().use {
                        BitmapFactory.decodeStream(it)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
        Box(
            Modifier.size(112.dp, 66.dp).clip(RoundedCornerShape(10.dp)).background(Line),
            contentAlignment = Alignment.Center
        ) {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
        }
    }

    @Composable
    private fun ItemRow(item: Item) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card)
                .clickable { open(item.path) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Thumb(item.thumb)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.detail, color = Grey, fontSize = 13.sp)
            }
            var menu by remember { mutableStateOf(false) }
            var confirm by remember { mutableStateOf(false) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Options", tint = Grey) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Remove from history") }, {
                        menu = false
                        history = history.filter { it !== item }
                        save()
                    })
                    DropdownMenuItem({ Text("Delete video file") }, {
                        menu = false
                        confirm = true
                    })
                }
            }
            if (confirm) Confirm("Permanently delete this video?", { confirm = false }) { deleteFile(item) }
        }
    }

    @Composable
    private fun Confirm(message: String, close: () -> Unit, yes: () -> Unit) {
        AlertDialog(
            onDismissRequest = close,
            text = { Text(message) },
            confirmButton = { TextButton({ close(); yes() }) { Text("Yes") } },
            dismissButton = { TextButton(close) { Text("Cancel") } }
        )
    }

    @Composable
    private fun Picker(video: VideoInfo) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumb(video.thumbnail ?: "")
                Text(
                    video.title ?: "Video", Modifier.padding(start = 12.dp), color = Color.White,
                    fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
            Heading("Select Resolution")
            qualities.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { q -> Option(q, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            selected?.let { BigButton("Download ${name(it.p)}", Icons.Filled.Download, !busy) { download(it) } }
        }
    }

    @Composable
    private fun Option(q: Quality, modifier: Modifier) {
        val on = q == selected
        val shape = RoundedCornerShape(14.dp)
        Row(
            modifier.clip(shape).background(if (on) Lime.copy(alpha = .12f) else Color.Black)
                .border(if (on) 2.dp else 1.dp, if (on) Lime else Line, shape)
                .clickable { selected = q }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(name(q.p), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(tag(q.p), color = if (on) Lime else Grey, fontSize = 12.sp)
                Text(if (q.bytes > 0) "≈ ${mb(q.bytes)}" else mb(0), color = Grey, fontSize = 12.sp)
            }
            Icon(
                if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                null, tint = if (on) Lime else Grey
            )
        }
    }

    @Composable
    private fun Nav() {
        val items = listOf(
            "Home" to Icons.Filled.Home, "History" to Icons.Filled.History,
            "Premium" to Icons.Filled.WorkspacePremium, "About" to Icons.Filled.Info
        )
        Row(Modifier.fillMaxWidth().background(Card).padding(vertical = 8.dp)) {
            items.forEachIndexed { i, (label, icon) ->
                val color = if (tab == i) Lime else Grey
                Column(Modifier.weight(1f).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = color)
                    Text(label, color = color, fontSize = 12.sp)
                }
            }
        }
    }

    private fun engine() {
        YoutubeDL.init(applicationContext)
        FFmpeg.init(applicationContext)
        if (!updated) {
            runCatching { YoutubeDL.updateYoutubeDL(applicationContext) }
            updated = true
        }
    }

    private fun analyze() {
        val url = Regex("https?://\\S+").find(link)?.value
        if (url == null) {
            status = "Paste a video link"
            return
        }
        busy = true
        progress = -1f
        status = "Analyzing..."
        lifecycleScope.launch {
            try {
                val video = withContext(Dispatchers.IO) {
                    engine()
                    val request = YoutubeDLRequest(url)
                    request.addOption("--no-playlist")
                    YoutubeDL.getInfo(request)
                }
                qualities = qualitiesOf(video)
                selected = qualities.first()
                infoUrl = url
                info = video
                status = ""
            } catch (e: Exception) {
                status = "Failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    private fun qualitiesOf(video: VideoInfo): List<Quality> {
        val all = video.formats.orEmpty()
        val audio = all.filter { it.vcodec == "none" }
            .maxOfOrNull { maxOf(it.fileSize, it.fileSizeApproximate) } ?: 0L
        val list = all.filter { it.vcodec != "none" && it.height > 0 && it.ext != "mhtml" }
            .groupBy { if (it.width > 0) minOf(it.width, it.height) else it.height }
            .map { (p, formats) ->
                val best = formats.maxByOrNull { maxOf(it.fileSize, it.fileSizeApproximate) }!!
                var bytes = maxOf(best.fileSize, best.fileSizeApproximate)
                if (bytes > 0 && best.acodec == "none") bytes += audio
                Quality(p, bytes)
            }
            .sortedByDescending { it.p }
        return list.ifEmpty { listOf(Quality(0, 0)) }
    }

    private fun download(q: Quality) {
        val video = info ?: return
        info = null
        tab = 0
        busy = true
        progress = -1f
        status = "Preparing..."
        lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    engine()
                    val custom = folderUri
                    val folder = if (custom == null) File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "Downzo"
                    ) else File(cacheDir, "download").apply { deleteRecursively() }
                    folder.mkdirs()
                    val start = System.currentTimeMillis()
                    val request = YoutubeDLRequest(infoUrl)
                    request.addOption("-o", "${folder.absolutePath}/%(title).80B [%(id)s] ${name(q.p)}.%(ext)s")
                    request.addOption("-f", "bv*+ba/b")
                    request.addOption("-S", if (q.p > 0) "res:${q.p},ext:mp4:m4a" else "ext:mp4:m4a")
                    request.addOption("--no-playlist")
                    request.addOption("--no-mtime")
                    YoutubeDL.execute(
                        request, processId = "downzo", redirectErrorStream = false,
                        callback = { p, _, _ ->
                            progress = p
                            if (p >= 0) status = "Downloading ${p.toInt()}%"
                        }
                    )
                    folder.listFiles()
                        ?.filter { it.lastModified() >= start - 2000 && !it.name.endsWith(".part") }
                        ?.maxByOrNull { it.length() }
                        ?.let { done ->
                            val size = done.length()
                            val path = if (custom == null) done.absolutePath else moveTo(custom, done)
                            Triple(done.name, size, path)
                        }
                }
                if (file != null) {
                    val detail = "${name(q.p)}  •  ${mb(file.second)}"
                    history = listOf(Item(file.first, detail, video.thumbnail ?: "", file.third)) + history
                    save()
                    status = "Saved in ${folderName()}"
                } else {
                    status = "Already in ${folderName()}"
                }
            } catch (e: YoutubeDL.CanceledException) {
                status = "Cancelled"
            } catch (e: Exception) {
                status = "Failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    private fun setFolder(uri: String?) {
        folderUri = uri
        getPreferences(MODE_PRIVATE).edit().putString("folder", uri).apply()
    }

    private fun folderName(): String {
        val uri = folderUri ?: return "Downloads/Downzo"
        return DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfter(':').ifEmpty { "chosen folder" }
    }

    private fun moveTo(tree: String, file: File): String {
        val uri = Uri.parse(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "video/mp4"
        val target = DocumentsContract.createDocument(contentResolver, parent, mime, file.name)!!
        contentResolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        file.delete()
        return target.toString()
    }

    private fun deleteFile(item: Item) {
        val deleted = runCatching {
            if (item.path.startsWith("content://")) {
                DocumentsContract.deleteDocument(contentResolver, Uri.parse(item.path))
            } else {
                File(item.path).delete().also {
                    MediaScannerConnection.scanFile(this, arrayOf(item.path), null, null)
                }
            }
        }.getOrDefault(false)
        if (deleted) {
            history = history.filter { it.path != item.path }
            save()
        }
        Toast.makeText(this, if (deleted) "Video deleted" else "Couldn't delete the file", Toast.LENGTH_SHORT).show()
    }

    private fun open(path: String) {
        if (path.startsWith("content://")) {
            play(Uri.parse(path))
            return
        }
        MediaScannerConnection.scanFile(this, arrayOf(path), null) { _, uri ->
            runOnUiThread { play(uri) }
        }
    }

    private fun play(uri: Uri?) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uri == null || runCatching { startActivity(view) }.isFailure) {
            Toast.makeText(this, "Can't open this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun save() {
        val array = JSONArray()
        history.take(50).forEach {
            array.put(JSONObject().put("t", it.title).put("d", it.detail).put("i", it.thumb).put("p", it.path))
        }
        getPreferences(MODE_PRIVATE).edit().putString("history", array.toString()).apply()
    }

    private fun load(): List<Item> = runCatching {
        val array = JSONArray(getPreferences(MODE_PRIVATE).getString("history", "[]"))
        List(array.length()) {
            val o = array.getJSONObject(it)
            Item(o.getString("t"), o.getString("d"), o.getString("i"), o.getString("p"))
        }
    }.getOrDefault(emptyList())
}
