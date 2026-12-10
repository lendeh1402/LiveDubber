package com.example.livedubber

import android.os.Bundle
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("دوبله زنده جمینای", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it.trim() },
            label = { Text("کلید API") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = {
                if (apiKey.isBlank()) {
                    status = "کلید را وارد کنید"
                } else {
                    liveClient?.disconnect()
                    val c = GeminiLiveClient(apiKey) { status = it }
                    liveClient = c
                    c.connect()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("اتصال")
        }
        Spacer(Modifier.height(12.dp))

        Text("وضعیت: $status")
    }
}
