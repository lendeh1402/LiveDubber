package com.example.livedubber

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    HomeScreen()
                }
            }
        }
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var apiKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("آماده به کار") }
    var isMicOn by remember { mutableStateOf(false) }

    var liveClient by remember { mutableStateOf<GeminiLiveClient?>(null) }
    val audioEngine = remember {
        AudioEngine { chunk ->
            liveClient?.sendAudioPcm(chunk)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            audioEngine.startRecording()
            isMicOn = true
            status = "میکروفون روشن — در حال ارسال صدا"
        } else {
            status = "مجوز میکروفون داده نشد"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioEngine.release()
            liveClient?.disconnect()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "دوبله زنده صوتی با جمینای",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it.trim() },
            label = { Text("کلید API جمینای") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (apiKey.isBlank()) {
                    status = "لطفاً کلید API را وارد کنید"
                } else {
                    audioEngine.stopRecording()
                    isMicOn = false
                    liveClient?.disconnect()

                    val client = GeminiLiveClient(
                        apiKey = apiKey,
                        onStatus = { status = it },
                        onTextReceived = { },
                        onAudioReceived = { pcm24k ->
                            audioEngine.playPcm24k(pcm24k)
                        }
                    )
                    liveClient = client
                    client.connect()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("اتصال زنده")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    if (isMicOn) {
                        audioEngine.stopRecording()
                        isMicOn = false
                        status = "میکروفون قطع شد"
                    } else {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        if (hasPermission) {
                            audioEngine.startRecording()
                            isMicOn = true
                            status = "میکروفون روشن — در حال ارسال صدا"
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isMicOn) "قطع میکروفون" else "شروع ارسال صدا")
            }

            Spacer(modifier = Modifier.width(12.dp))

            OutlinedButton(
                onClick = {
                    audioEngine.stopRecording()
                    isMicOn = false
                    liveClient?.disconnect()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("قطع اتصال")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "وضعیت: $status",
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
