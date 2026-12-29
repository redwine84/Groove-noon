package org.groovnoon.app

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File

private val Ink = Color(0xFF17151F)
private val Violet = Color(0xFFB7A2FF)
private val Muted = Color(0xFFAAA5B8)

class MainActivity : ComponentActivity() {
    private val importTheme = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }?.let { json ->
                File(filesDir, "imported-theme.json").writeText(json)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val now by MediaSessionBridge.state.collectAsStateWithLifecycle()
            var imported by remember { mutableStateOf(false) }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Color(0xFF252230), primary = Violet,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Surface(Modifier.fillMaxSize(), color = Ink) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("GROOVE-NOON", color = Violet, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                Text("Your music,\nyour space.", color = Color.White, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold)
                            }
                            Icon(Icons.Default.GraphicEq, null, tint = Violet, modifier = Modifier.size(42.dp))
                        }
                        Column(
                            Modifier.fillMaxWidth().background(
                                Brush.linearGradient(listOf(Color(0xFF383047), Color(0xFF24212E))),
                                RoundedCornerShape(28.dp)
                            ).padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("NOW PLAYING", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                                if (now.playing) Icon(Icons.Default.Equalizer, null, tint = Violet)
                            }
                            Box(
                                Modifier.fillMaxWidth().height(150.dp).background(
                                    Brush.linearGradient(listOf(Color(0xFF51466C), Color(0xFF292538))),
                                    RoundedCornerShape(20.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Album, null, tint = Violet.copy(alpha = .9f), modifier = Modifier.size(82.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(now.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(now.artist, color = Muted, fontSize = 14.sp, maxLines = 1)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { MediaSessionBridge.previous() }) { Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(32.dp)) }
                                FilledIconButton(
                                    onClick = { MediaSessionBridge.playPause() },
                                    modifier = Modifier.size(62.dp),
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Violet, contentColor = Ink)
                                ) { Icon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", modifier = Modifier.size(32.dp)) }
                                IconButton(onClick = { MediaSessionBridge.next() }) { Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp)) }
                            }
                            Text(
                                if (now.connected) "Connected to your device media session" else "Enable notification access to connect to music apps",
                                color = Muted, fontSize = 12.sp
                            )
                        }
                        Column(Modifier.fillMaxWidth().background(Color(0xFF252230), RoundedCornerShape(22.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("PERSONALIZE", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Text("Bring your own look.", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("Import a theme JSON file. The built-in Groove-noon look always remains available.", color = Muted, fontSize = 13.sp)
                            OutlinedButton(onClick = { importTheme.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.FileOpen, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (imported) "Import another theme" else "Import theme file")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Ink)
                        ) {
                            Icon(Icons.Default.Headphones, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect music apps", fontWeight = FontWeight.Bold)
                        }
                        Text("Groove-noon • Early access 0.1.0", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                }
            }
        }
    }
}
