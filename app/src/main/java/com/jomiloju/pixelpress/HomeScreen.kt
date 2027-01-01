package com.jomiloju.pixelpress

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.text.format.Formatter
import android.util.Size
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Corner = RoundedCornerShape(8.dp)

@Composable
fun HomeScreen(
    history: List<HistoryItem>,
    onSelect: () -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)
    ) {
        item { TopBar(history.isNotEmpty(), onClearHistory) }
        if (history.isNotEmpty()) item { Overview(history) }
        item { SelectButton(onSelect) }
        item {
            Text(
                "Recent",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 32.dp, bottom = 8.dp)
            )
        }
        if (history.isEmpty()) item {
            Text(
                "No compressed videos yet. Select one to start.",
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.TextSecondary
            )
        }
        items(history.take(5), key = { it.id }) { RecentRow(it) }
    }
}

@Composable
private fun TopBar(canClear: Boolean, onClear: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("PIXELPRESS", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (canClear) Box {
            TextButton(
                onClick = { menu = true },
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Menu" },
                contentPadding = PaddingValues(0.dp)
            ) { Text("⋮", style = MaterialTheme.typography.titleLarge, color = Palette.Text) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Clear history") },
                    onClick = { menu = false; confirm = true }
                )
            }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear history?") },
        text = { Text("Your saved videos stay in the gallery.") },
        confirmButton = { TextButton({ confirm = false; onClear() }) { Text("Clear history") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Keep") } }
    )
}

@Composable
private fun Overview(history: List<HistoryItem>) {
    val context = LocalContext.current
    val before = history.sumOf { it.originalBytes }
    val after = history.sumOf { it.compressedBytes }
    val fraction = if (before > 0) (after.toFloat() / before).coerceIn(0f, 1f) else 0f

    Column(Modifier.padding(top = 16.dp, bottom = 32.dp)) {
        Text("Space saved", style = MaterialTheme.typography.bodyLarge, color = Palette.TextSecondary)
        Text(context.size(before - after), style = MaterialTheme.typography.displayMedium)
        Box(
            Modifier.padding(vertical = 12.dp).fillMaxWidth().height(8.dp)
                .background(Palette.SurfaceRaised)
        ) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Palette.Accent))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Now ${context.size(after)}", style = MaterialTheme.typography.bodySmall)
            Text("Was ${context.size(before)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
        }
    }
}

@Composable
private fun SelectButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = Corner,
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Paper, contentColor = Palette.Background),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 64.dp)
    ) {
        Text("Select video", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text("+", style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun RecentRow(item: HistoryItem) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(null, item.outputUri) {
        value = withContext(Dispatchers.IO) { loadThumbnail(context, Uri.parse(item.outputUri)) }
    }

    Column(Modifier.clickable(onClickLabel = "Open video") { context.open(item.outputUri) }) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(Corner).background(Palette.Surface)) {
                thumbnail?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${context.size(item.originalBytes)} to ${context.size(item.compressedBytes)}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary
                )
                Text(
                    DateFormat.getMediumDateFormat(context).format(Date(item.createdAt)),
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary
                )
            }
        }
        HorizontalDivider(color = Palette.Border)
    }
}

private fun Context.size(bytes: Long) = Formatter.formatShortFileSize(this, bytes)

private fun Context.open(uri: String) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(uri), "video/mp4")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No app can open this video", Toast.LENGTH_SHORT).show()
    }
}

// Returns null if the video was deleted or can't be decoded.
private fun loadThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 29) {
        context.contentResolver.loadThumbnail(uri, Size(192, 192), null)
    } else {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            r.frameAtTime?.let { Bitmap.createScaledBitmap(it, 192, 192 * it.height / it.width, true) }
        } finally {
            r.release()
        }
    }
}.getOrNull()
