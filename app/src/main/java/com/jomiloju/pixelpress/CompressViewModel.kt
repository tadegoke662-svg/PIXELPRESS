package com.jomiloju.pixelpress

import android.app.Application
import android.content.ContentValues
import android.media.MediaCodecInfo
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class CompressViewModel(app: Application) : AndroidViewModel(app) {
    var videoUri by mutableStateOf<Uri?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set
    var status by mutableStateOf("No video selected")
        private set

    private var job: Job? = null

    private val dao = HistoryDatabase.get(app).dao()
    val history = dao.all()

    fun clearHistory() {
        viewModelScope.launch { dao.clear() }
    }

    private class Info(val width: Int, val height: Int, val bitrate: Int)

    fun select(uri: Uri) {
        videoUri = uri
        status = "Video selected"
    }

    fun showError(message: String) {
        status = message
    }

    fun cancel() {
        job?.cancel()
    }

    fun compress() {
        val uri = videoUri ?: return
        if (busy) return
        busy = true
        progress = null
        status = "Compressing..."

        job = viewModelScope.launch {
            val temp = File(getApplication<Application>().cacheDir, "compressed.mp4")
            try {
                temp.delete()
                val info = withContext(Dispatchers.IO) { readInfo(uri) }
                transform(uri, info, temp)
                progress = null

                val size = temp.length()
                val original = withContext(Dispatchers.IO) { originalSize(uri) }
                if (original > 0 && size >= original) {
                    status = "Already well compressed, kept the original"
                    return@launch
                }

                status = "Saving..."
                val saved = save(temp)
                // A history failure must not turn a saved video into an error.
                if (original > 0) runCatching {
                    dao.insert(
                        HistoryItem(
                            name = withContext(Dispatchers.IO) { displayName(uri) },
                            outputUri = saved.toString(),
                            originalBytes = original,
                            compressedBytes = size,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                status = if (original > 0) {
                    "Saved: %.2f MB → %.2f MB".format(
                        original / 1_048_576.0,
                        size / 1_048_576.0
                    )
                } else {
                    "Saved to gallery (%.2f MB)".format(size / 1_048_576.0)
                }
            } catch (e: CancellationException) {
                status = "Cancelled"
                throw e
            } catch (e: Exception) {
                status = "Failed: ${e.message}"
            } finally {
                temp.delete()
                busy = false
                progress = null
            }
        }
    }

    private fun displayName(uri: Uri): String =
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: "Video"

    private fun originalSize(uri: Uri): Long =
        getApplication<Application>().contentResolver
            .openAssetFileDescriptor(uri, "r")
            ?.use { it.length } ?: -1L

    private fun readInfo(uri: Uri): Info {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(getApplication<Application>(), uri)
            fun num(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
            val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotation = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            val bitrate = num(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            return if (rotation == 90 || rotation == 270) Info(h, w, bitrate)
            else Info(w, h, bitrate)
        } finally {
            r.release()
        }
    }

    private suspend fun transform(uri: Uri, info: Info, output: File) {
        val context = getApplication<Application>()
        val target = if (info.bitrate > 0)
            minOf(info.bitrate / 2, maxOf(600_000, info.bitrate / 6), 2_000_000)
        else 800_000

        val settings = VideoEncoderSettings.Builder()
            .setBitrate(target)
            .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            .build()

        val encoder = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(settings)
            .build()

        // Shrink so the shorter side is at most 720p
        val shortSide = minOf(info.width, info.height)
        val videoEffects = if (shortSide > 720)
            listOf(Presentation.createForHeight(info.height * 720 / shortSide / 2 * 2))
        else emptyList()

        val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H265)
            .setEncoderFactory(encoder)
            .build()

        val poller = viewModelScope.launch {
            val holder = ProgressHolder()
            while (true) {
                delay(500)
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    progress = holder.progress
                }
            }
        }

        try {
            suspendCancellableCoroutine<Unit> { cont ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        result: ExportResult,
                        exception: ExportException
                    ) {
                        cont.resumeWithException(exception)
                    }
                })
                cont.invokeOnCancellation { transformer.cancel() }
                transformer.start(item, output.absolutePath)
            }
        } finally {
            poller.cancel()
        }
    }

    private suspend fun save(file: File) = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "PIXELPRESS_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/PIXELPRESS")
            }
        }
        val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Couldn't create the output file")
        try {
            val out = resolver.openOutputStream(target) ?: error("Couldn't save the video")
            out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
            ensureActive()
            target
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
    }
}
