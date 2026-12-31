
package com.jomiloju.pixelpress

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val compressor: CompressViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PixelPressApp(compressor)
        }
    }
}

@Composable
fun PixelPressApp(vm: CompressViewModel) {
    val context = LocalContext.current
    val view = LocalView.current

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.select(uri)
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.compress()
        else vm.showError("Storage permission is needed to save")
    }

    DisposableEffect(vm.busy) {
        view.keepScreenOn = vm.busy
        onDispose { view.keepScreenOn = false }
    }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "PIXELPRESS",
                    style = MaterialTheme.typography.headlineLarge
                )

                Text(
                    "Your videos. Your quality. Your control.",
                    modifier = Modifier.padding(top = 12.dp)
                )

                Button(
                    onClick = {
                        picker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.VideoOnly
                            )
                        )
                    },
                    enabled = !vm.busy,
                    modifier = Modifier.padding(top = 24.dp)
                ) {
                    Text("Select Video")
                }

                if (vm.videoUri != null && !vm.busy) {
                    Button(
                        onClick = {
                            val write =
                                Manifest.permission.WRITE_EXTERNAL_STORAGE

                            if (
                                Build.VERSION.SDK_INT in 23..28 &&
                                context.checkSelfPermission(write) !=
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                permission.launch(write)
                            } else {
                                vm.compress()
                            }
                        }
                    ) {
                        Text("Compress")
                    }
                }

                Text(
                    vm.status,
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                if (vm.busy) {
                    val percent = vm.progress

                    if (percent != null) {
                        LinearProgressIndicator(
                            progress = { percent / 100f }
                        )
                        Text("$percent%")
                    } else {
                        LinearProgressIndicator()
                    }

                    OutlinedButton(onClick = { vm.cancel() }) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}
