package com.example.livedubber

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.sin

private val BgDark = Color(0xFF070A12)
private val CardDark = Color(0xFF101726)
private val CardBorder = Color(0xFF1E2A42)
private val AccentPurple = Color(0xFF5A3DF0)
private val AccentCyan = Color(0xFF22D3EE)
private val TextPrimary = Color(0xFFF3F6FF)
private val TextSecondary = Color(0xFF94A3B8)

private data class VoiceOption(
    val id: String,
    val titleFa: String,
    val badge: String? = null
)

private val voiceOptions = listOf(
    VoiceOption("Puck", "پاک (Puck - پرانرژی و دوستانه)", "ENERGETIC"),
    VoiceOption("Charon", "کارون (Charon - بم و عمیق)"),
    VoiceOption("Aoede", "آنوده (Aoede - آرام و ملایم)"),
    VoiceOption("Fenrir", "فنریر (Fenrir - رسمی و رسا)"),
    VoiceOption("Kore", "کوره (Kore - لطیف و دلنشین)")
)

private fun languageBadgeCode(language: String): String {
    return when (language) {
        "Persian" -> "FA"
        "English" -> "EN"
        "Arabic" -> "AR"
        "Spanish" -> "ES"
        "French" -> "FR"
        else -> language.take(2).uppercase()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentPurple,
                    onPrimary = Color.White,
                    background = BgDark,
                    surface = CardDark,
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgDark
                ) {
                    AladDubberApp()
                }
            }
        }
    }
}

@Composable
fun AladDubberApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("alad_prefs", Context.MODE_PRIVATE)
    }
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    var currentScreen by remember { mutableStateOf("HOME") }
    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var selectedVoice by remember { mutableStateOf(prefs.getString("voice", "Puck") ?: "Puck") }
    var bilingualSubtitles by remember { mutableStateOf(prefs.getBoolean("bilingual", true)) }
    var dubbingMode by remember {
        mutableStateOf(prefs.getString("dubbing_mode", "AUDIO_AND_SUBTITLES") ?: "AUDIO_AND_SUBTITLES")
    }

    var targetLanguage by remember { mutableStateOf(prefs.getString("target_lang", "Persian") ?: "Persian") }
    var accent by remember { mutableStateOf(prefs.getString("accent", "معیار / پیش‌فرض") ?: "معیار / پیش‌فرض") }
    var dubVolumePercent by remember { mutableIntStateOf(prefs.getInt("dub_volume", 100)) }

    var statusText by remember { mutableStateOf("آماده به کار (قطع)") }
    var isSessionActive by remember { mutableStateOf(false) }
    var waveAmplitude by remember { mutableFloatStateOf(0.15f) }
    var liveSubtitle by remember { mutableStateOf("") }
    var infoBanner by remember { mutableStateOf("") }

    var liveClient by remember { mutableStateOf<GeminiLiveClient?>(null) }
    var focusRequest by remember { mutableStateOf<AudioFocusRequest?>(null) }

    fun requestDuckingFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(true)
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Exception) {
        }
    }

    fun releaseDuckingFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun pushOverlayUpdate(st: String, sub: String, vol: Int = dubVolumePercent) {
        if (!Settings.canDrawOverlays(context)) return
        try {
            val intent = Intent(context, FloatingDubberService::class.java).apply {
                action = FloatingDubberService.ACTION_UPDATE
                putExtra(FloatingDubberService.EXTRA_STATUS, st)
                putExtra(FloatingDubberService.EXTRA_SUBTITLE, sub)
                putExtra(FloatingDubberService.EXTRA_VOLUME, vol)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {
        }
    }

    fun showOverlay(st: String, sub: String, vol: Int = dubVolumePercent) {
        if (!Settings.canDrawOverlays(context)) return
        try {
            val intent = Intent(context, FloatingDubberService::class.java).apply {
                putExtra(FloatingDubberService.EXTRA_STATUS, st)
                putExtra(FloatingDubberService.EXTRA_SUBTITLE, sub)
                putExtra(FloatingDubberService.EXTRA_VOLUME, vol)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            statusText = "خطای سرویس شناور: ${e.message ?: "نامشخص"}"
        }
    }

    fun hideOverlay() {
        releaseDuckingFocus()
        try {
            context.stopService(Intent(context, FloatingDubberService::class.java))
        } catch (_: Exception) {
        }
    }

    val audioEngine = remember {
        AudioEngine { chunk, amp ->
            waveAmplitude = (amp * 2.5f).coerceIn(0.12f, 1.0f)
            liveClient?.sendAudioPcm(chunk)
        }
    }

    fun stopDubbingSession() {
        try {
            audioEngine.stopRecording()
        } catch (_: Exception) {
        }
        try {
            liveClient?.disconnect()
        } catch (_: Exception) {
        }
        liveClient = null
        isSessionActive = false
        waveAmplitude = 0.12f
        statusText = "آماده به کار (قطع)"
        hideOverlay()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                audioEngine.setDubVolumePercent(dubVolumePercent)
                audioEngine.startRecording()
                isSessionActive = true
                statusText = "در حال دوبله زنده..."
                showOverlay(statusText, liveSubtitle, dubVolumePercent)
            } catch (e: Exception) {
                statusText = "خطای شروع میکروفون: ${e.message ?: "نامشخص"}"
            }
        } else {
            statusText = "مجوز میکروفون داده نشد"
        }
    }

    fun startDubbingSession() {
        try {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                statusText = "ابتدا کلید API را در تنظیمات وارد کنید"
                currentScreen = "SETTINGS"
                return
            }

            if (!Settings.canDrawOverlays(context)) {
                statusText = "دسترسی نمایش روی سایر برنامه‌ها را فعال کنید"
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
                return
            }

            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasMic) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }

            try {
                audioEngine.stopRecording()
            } catch (_: Exception) {
            }
            try {
                liveClient?.disconnect()
            } catch (_: Exception) {
            }
            liveSubtitle = ""

            val effectiveMode = if (bilingualSubtitles && dubbingMode == "AUDIO_ONLY") {
                "AUDIO_AND_SUBTITLES"
            } else {
                dubbingMode
            }

            val client = GeminiLiveClient(
                config = LiveSessionConfig(
                    apiKey = cleanKey,
                    voiceName = selectedVoice,
                    targetLanguage = targetLanguage,
                    accent = accent,
                    dubbingMode = effectiveMode
                ),
                onStatus = { newStatus ->
                    statusText = newStatus
                    pushOverlayUpdate(newStatus, liveSubtitle, dubVolumePercent)
                },
                onTextReceived = { chunkText ->
                    liveSubtitle = if (liveSubtitle.length > 260) {
                        chunkText
                    } else {
                        (liveSubtitle + " " + chunkText).trim()
                    }
                    pushOverlayUpdate(statusText, liveSubtitle, dubVolumePercent)
                },
                onAudioReceived = { pcm24k ->
                    if (dubbingMode != "SUBTITLES_ONLY") {
                        requestDuckingFocus()
                        audioEngine.playPcm24k(pcm24k)
                    }
                },
                onSessionEnded = { endMsg ->
                    try {
                        audioEngine.stopRecording()
                    } catch (_: Exception) {
                    }
                    releaseDuckingFocus()
                    isSessionActive = false
                    waveAmplitude = 0.12f
                    pushOverlayUpdate(endMsg, liveSubtitle, dubVolumePercent)
                }
            )

            liveClient = client
            client.connect()

            audioEngine.setDubVolumePercent(dubVolumePercent)
            audioEngine.startRecording()
            isSessionActive = true
            showOverlay(statusText, "منتظر دریافت صدا...", dubVolumePercent)
        } catch (e: Exception) {
            isSessionActive = false
            statusText = "خطای شروع جلسه: ${e.javaClass.simpleName} - ${e.message ?: ""}"
        }
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    FloatingDubberService.ACTION_REQUEST_STOP -> stopDubbingSession()
                    FloatingDubberService.ACTION_REQUEST_VOLUME -> {
                        val newVol = intent.getIntExtra(FloatingDubberService.EXTRA_VOLUME, dubVolumePercent)
                        dubVolumePercent = newVol
                        prefs.edit().putInt("dub_volume", newVol).apply()
                        try {
                            audioEngine.setDubVolumePercent(newVol)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(FloatingDubberService.ACTION_REQUEST_STOP)
            addAction(FloatingDubberService.ACTION_REQUEST_VOLUME)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }

        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
            try {
                audioEngine.release()
            } catch (_: Exception) {
            }
            try {
                liveClient?.disconnect()
            } catch (_: Exception) {
            }
            hideOverlay()
        }
    }

    if (currentScreen == "SETTINGS") {
        SettingsScreen(
            apiKey = apiKey,
            onApiKeyChange = { newKey ->
                val trimmed = newKey.trim()
                apiKey = trimmed
                prefs.edit().putString("api_key", trimmed).apply()
            },
            selectedVoice = selectedVoice,
            onSelectVoice = { voice ->
                selectedVoice = voice
                prefs.edit().putString("voice", voice).apply()
            },
            bilingualSubtitles = bilingualSubtitles,
            onBilingualChange = { enabled ->
                bilingualSubtitles = enabled
                prefs.edit().putBoolean("bilingual", enabled).apply()
            },
            dubbingMode = dubbingMode,
            onDubbingModeChange = { mode ->
                dubbingMode = mode
                prefs.edit().putString("dubbing_mode", mode).apply()
            },
            onOpenAiStudio = {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://aistudio.google.com/api-keys")
                )
                context.startActivity(intent)
            },
            onBack = { currentScreen = "HOME" },
            onSave = {
                if (isSessionActive) {
                    stopDubbingSession()
                    startDubbingSession()
                }
                currentScreen = "HOME"
            }
        )
    } else {
        HomeDubberScreen(
            isSessionActive = isSessionActive,
            statusText = statusText,
            waveAmplitude = waveAmplitude,
            targetLanguage = targetLanguage,
            onLanguageChange = { lang ->
                targetLanguage = lang
                prefs.edit().putString("target_lang", lang).apply()
            },
            accent = accent,
            onAccentChange = { acc ->
                accent = acc
                prefs.edit().putString("accent", acc).apply()
            },
            dubVolumePercent = dubVolumePercent,
            onVolumeChange = { percent ->
                dubVolumePercent = percent
                prefs.edit().putInt("dub_volume", percent).apply()
                try {
                    audioEngine.setDubVolumePercent(percent)
                } catch (_: Exception) {
                }
                pushOverlayUpdate(statusText, liveSubtitle, percent)
            },
            liveSubtitle = liveSubtitle,
            showSubtitles = dubbingMode != "AUDIO_ONLY" || bilingualSubtitles,
            infoBanner = infoBanner,
            onToggleInfo = {
                infoBanner = if (infoBanner.isBlank()) {
                    "سرویس پیش‌زمینه + پنجره شناور + هماهنگی صدای سیستم (Audio Ducking) فعال است. برای پخش ویدیو در مرورگر، صدای اسپیکر را بلند کنید."
                } else {
                    ""
                }
            },
            onOpenSettings = { currentScreen = "SETTINGS" },
            onToggleSession = {
                if (isSessionActive) {
                    stopDubbingSession()
                } else {
                    startDubbingSession()
                }
            }
        )
    }
}

@Composable
private fun HomeDubberScreen(
    isSessionActive: Boolean,
    statusText: String,
    waveAmplitude: Float,
    targetLanguage: String,
    onLanguageChange: (String) -> Unit,
    accent: String,
    onAccentChange: (String) -> Unit,
    dubVolumePercent: Int,
    onVolumeChange: (Int) -> Unit,
    liveSubtitle: String,
    showSubtitles: Boolean,
    infoBanner: String,
    onToggleInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSession: () -> Unit
) {
    var langExpanded by remember { mutableStateOf(false) }
    var accentExpanded by remember { mutableStateOf(false) }

    val languages = listOf("Persian", "English", "Arabic", "Spanish", "French")
    val accents = listOf("معیار / پیش‌فرض", "محاوره‌ای و روان", "رسمی و خبری")

    Scaffold(
        containerColor = BgDark,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CardDark)
                            .border(1.dp, CardBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "تنظیمات",
                            tint = TextPrimary
                        )
                    }

                    IconButton(
                        onClick = onToggleInfo,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CardDark)
                            .border(1.dp, CardBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "اطلاعات",
                            tint = AccentCyan
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "ALAD",
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "AI Live Audio Dubbing",
                        color = AccentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (infoBanner.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AccentCyan.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                ) {
                    Text(
                        text = infoBanner,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A2234))
                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isSessionActive) "ACTIVE" else "IDLE",
                            color = if (isSessionActive) AccentCyan else TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "وضعیت سیستم",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = statusText,
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isSessionActive) AccentCyan else Color(0xFF64748B))
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp)
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    val width = size.width
                    val height = size.height
                    val midY = height * 0.52f
                    val ampPx = height * 0.28f * waveAmplitude

                    val fillPath = Path().apply {
                        moveTo(0f, height)
                        val steps = 80
                        for (i in 0..steps) {
                            val x = (i / steps.toFloat()) * width
                            val wave = sin((i / 8.0) + if (isSessionActive) 1.2 else 0.0).toFloat()
                            val y = midY + wave * ampPx
                            lineTo(x, y)
                        }
                        lineTo(width, height)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        color = Color(0xFF1E293B).copy(alpha = 0.7f)
                    )

                    val strokePath = Path().apply {
                        val steps = 80
                        for (i in 0..steps) {
                            val x = (i / steps.toFloat()) * width
                            val wave = sin((i / 8.0) + if (isSessionActive) 1.2 else 0.0).toFloat()
                            val y = midY + wave * ampPx
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }

                    drawPath(
                        path = strokePath,
                        color = if (isSessionActive) AccentCyan else Color(0xFF94A3B8),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )

                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(0f, midY),
                        end = Offset(width, midY),
                        strokeWidth = 1f
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF17253B))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = languageBadgeCode(targetLanguage),
                                color = AccentCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = "زبان دوبله مقصد",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }

                    Text("انتخاب زبان", color = TextSecondary, fontSize = 12.sp)

                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF162033))
                                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                .clickable { langExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = TextSecondary)
                            Text(text = targetLanguage, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }

                        DropdownMenu(
                            expanded = langExpanded,
                            onDismissRequest = { langExpanded = false }
                        ) {
                            languages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang) },
                                    onClick = {
                                        onLanguageChange(lang)
                                        langExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Text("لهجه و گویش محلی", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("انتخاب لهجه (اختیاری)", color = TextSecondary, fontSize = 12.sp)

                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF162033))
                                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                .clickable { accentExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = TextSecondary)
                            Text(text = accent, color = TextPrimary)
                        }

                        DropdownMenu(
                            expanded = accentExpanded,
                            onDismissRequest = { accentExpanded = false }
                        ) {
                            accents.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc) },
                                    onClick = {
                                        onAccentChange(acc)
                                        accentExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "میکسر دوگانه صدا",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = AccentCyan)
                            Text(
                                text = "$dubVolumePercent%",
                                color = AccentCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Text(
                            text = "صدای دوبله هوش مصنوعی",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }

                    Slider(
                        value = dubVolumePercent / 100f,
                        onValueChange = { v -> onVolumeChange((v * 100).toInt()) },
                        colors = SliderDefaults.colors(
                            thumbColor = AccentCyan,
                            activeTrackColor = AccentCyan,
                            inactiveTrackColor = Color(0xFF1E293B)
                        )
                    )
                }
            }

            if (showSubtitles && liveSubtitle.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AccentPurple.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "زیرنویس زنده",
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = liveSubtitle,
                            color = TextPrimary,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            Button(
                onClick = onToggleSession,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSessionActive) Color(0xFFDC2626) else AccentPurple,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isSessionActive) "توقف دوبله زنده" else "شروع دوبله زنده",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsScreen(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    selectedVoice: String,
    onSelectVoice: (String) -> Unit,
    bilingualSubtitles: Boolean,
    onBilingualChange: (Boolean) -> Unit,
    dubbingMode: String,
    onDubbingModeChange: (String) -> Unit,
    onOpenAiStudio: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    var localKey by remember(apiKey) { mutableStateOf(apiKey) }
    var keyVisible by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(Modifier.width(40.dp))
                Text(
                    text = "تنظیمات",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = TextPrimary
                    )
                }
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgDark)
                    .padding(16.dp)
            ) {
                Button(
                    onClick = {
                        onApiKeyChange(localKey.trim())
                        onSave()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4F46E5),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = "ذخیره تنظیمات",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "کلید API جمینای",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Google AI Studio Live API",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    OutlinedTextField(
                        value = localKey,
                        onValueChange = { localKey = it },
                        singleLine = true,
                        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            IconButton(onClick = { keyVisible = !keyVisible }) {
                                Icon(
                                    imageVector = if (keyVisible) Icons.Default.Edit else Icons.Default.Lock,
                                    contentDescription = "نمایش کلید",
                                    tint = TextSecondary
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPurple,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "برای استفاده از برنامه، باید یک کلید API رایگان از Google AI Studio دریافت کنید.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    OutlinedButton(
                        onClick = onOpenAiStudio,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "دریافت کلید API جمینای",
                            color = AccentCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "صدای گوینده هوش مصنوعی",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "لحن و کاراکتر صدای گوینده جمینای را انتخاب کنید",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    voiceOptions.forEach { voice ->
                        val isSelected = selectedVoice == voice.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) AccentPurple else Color(0xFF151E30))
                                .border(
                                    1.dp,
                                    if (isSelected) Color(0xFF818CF8) else CardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectVoice(voice.id) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (voice.badge != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF4338CA))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = voice.badge,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(4.dp))
                            }

                            Text(
                                text = voice.titleFa,
                                color = TextPrimary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Switch(
                        checked = bilingualSubtitles,
                        onCheckedChange = onBilingualChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AccentCyan
                        )
                    )

                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            text = "زیرنویس دوزبانه زنده",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "نمایش متن گفتار اصلی به همراه ترجمه همزمان",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "حالت ترجمه و دوبله",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Choose audio, subtitles, or both",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    val modes = listOf(
                        Triple("AUDIO_AND_SUBTITLES", "صدا + زیرنویس زنده", "🔊"),
                        Triple("AUDIO_ONLY", "فقط دوبله صوتی", "🎧"),
                        Triple("SUBTITLES_ONLY", "فقط زیرنویس زنده (بی‌صدا)", "💬")
                    )

                    modes.forEach { (id, title, iconEmoji) ->
                        val selected = dubbingMode == id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(0xFF17253B) else Color(0xFF151E30))
                                .border(
                                    1.dp,
                                    if (selected) AccentCyan else CardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onDubbingModeChange(id) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(AccentCyan),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = BgDark,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(22.dp))
                            }

                            Text(
                                text = "$iconEmoji  $title",
                                color = TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
