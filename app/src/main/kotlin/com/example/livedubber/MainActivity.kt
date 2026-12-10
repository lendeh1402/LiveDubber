package com.example.livedubber

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp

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
    var apiKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("آماده به کار") }
    var liveClient by remember { mutableStateOf<GeminiLiveClient?>(null) }

    DisposableEffect(Unit) {
        onDispose {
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
                    liveClient?.disconnect()
                    val client = GeminiLiveClient(
                        apiKey = apiKey,
                        onStatus = { status = it },
                        onTextReceived = { }
                    )
                    liveClient = client
                    client.connect()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("اتصال زنده")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "وضعیت: $status",
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
