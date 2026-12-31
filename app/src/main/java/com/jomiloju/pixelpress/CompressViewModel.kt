package com.jomiloju.pixelpress

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class CompressViewModel : ViewModel() {
    var videoUri by mutableStateOf<Uri?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set
    var status by mutableStateOf("No video selected")
        private set

    fun select(uri: Uri) {
        videoUri = uri
        status = "Video selected"
    }

    fun compress() {
        status = "Compression isn't implemented yet"
    }

    fun cancel() {
        busy = false
        progress = null
        status = "Cancelled"
    }

    fun showError(message: String) {
        status = message
    }
}
