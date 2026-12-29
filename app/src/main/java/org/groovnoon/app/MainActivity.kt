package org.groovnoon.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

private val Ink = Color(0xFF17151F)
private val Violet = Color(0xFFB7A2FF)
private val Muted = Color(0xFFAAA5B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val now by MediaSessionBridge.state.collectAsStateWithLifecycle()
            var themes by remember { mutableStateOf(ThemeStore.themes(this@MainActivity)) }
            var selectedId by remember { mutableStateOf(ThemeStore.selectedId(this@MainActivity)) }
            var showLibrary by remember { mutableStateOf(false) }

            val importZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    val result = runCatching {
                        contentResolver.openInputStream(uri)?.use { ThemeStore.importZip(this@MainActivity, it) }
                            ?: error("Could not open the selected ZIP.")
                    }
                    result.onSuccess { count ->
                        themes = ThemeStore.themes(this@MainActivity)
                        Toast.makeText(this@MainActivity, "Imported $count theme(s)", Toast.LENGTH_LONG).show()
                    }.onFailure {
                        Toast.makeText(this@MainActivity, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            val selectedTheme = themes.firstOrNull { it.id == selectedId }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Color(0xFF252230), primary = Violet,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Surface(Modifier.fillMaxSize(), color = Ink) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("GROOVE-NOON", color = Violet, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                Text("Your music, your space.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            }
                            Icon(Icons.Default.GraphicEq, null, tint = Violet, modifier = Modifier.size(38.dp))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("THEME STUDIO", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                                Text(selectedTheme?.name ?: "Groove-noon Default", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(onClick = { showLibrary = true }) {
                                Icon(Icons.Default.Palette, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Themes (${themes.size})")
                            }
                        }

                        if (selectedTheme != null) {
                            LegacyThemeRenderer(selectedTheme, now, Modifier.fillMaxWidth())
                        } else {
                            DefaultPlayerCard(now)
                        }

                        Column(
                            Modifier.fillMaxWidth().background(Color(0xFF252230), RoundedCornerShape(22.dp)).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("YOUR THEME LIBRARY", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            Text("Import Platter theme packs", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("Choose a ZIP containing one or more Platter themes. Themes stay on this device; the default player is always available.", color = Muted, fontSize = 13.sp)
                            Button(onClick = { importZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.FolderZip, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Import theme ZIP")
                            }
                            Text("Supports the upstream platter-theme/0 format. Imported themes are not redistributed by this app.", color = Muted, fontSize = 11.sp)
                        }

                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Ink)
                        ) {
                            Icon(Icons.Default.Headphones, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect music apps", fontWeight = FontWeight.Bold)
                        }
                        Text("Groove-noon • Early access 0.2.0", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                }

                if (showLibrary) {
                    AlertDialog(
                        onDismissRequest = { showLibrary = false },
                        title = { Text("Your themes") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().clipIfNeeded().clickable {
                                        selectedId = ""
                                        ThemeStore.select(this@MainActivity, "")
                                        showLibrary = false
                                    }.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.MusicNote, null, tint = Violet)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Groove-noon Default", Modifier.weight(1f))
                                    if (selectedId.isBlank()) Icon(Icons.Default.Check, null, tint = Violet)
                                }
                                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                                    items(themes, key = { it.id }) { theme ->
                                        Row(
                                            Modifier.fillMaxWidth().clickable {
                                                selectedId = theme.id
                                                ThemeStore.select(this@MainActivity, theme.id)
                                                showLibrary = false
                                            }.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Palette, null, tint = Violet)
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(theme.name, fontWeight = FontWeight.SemiBold)
                                                Text(theme.author, color = Muted, fontSize = 11.sp, maxLines = 1)
                                            }
                                            if (selectedId == theme.id) Icon(Icons.Default.Check, null, tint = Violet)
                                        }
                                    }
                                }
                                if (themes.isEmpty()) Text("No imported themes yet.", color = Muted)
                            }
                        },
                        confirmButton = { TextButton(onClick = { showLibrary = false }) { Text("Close") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun DefaultPlayerCard(now: NowPlaying) {
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xFF383047), Color(0xFF24212E))),
            RoundedCornerShape(28.dp)
        ).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("NOW PLAYING", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Box(
            Modifier.fillMaxWidth().height(150.dp).background(
                Brush.linearGradient(listOf(Color(0xFF51466C), Color(0xFF292538))),
                RoundedCornerShape(20.dp)
            ), contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Album, null, tint = Violet, modifier = Modifier.size(82.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(now.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(now.artist, color = Muted, fontSize = 14.sp, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { MediaSessionBridge.previous() }) { Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(32.dp)) }
            FilledIconButton(onClick = { MediaSessionBridge.playPause() }, modifier = Modifier.size(62.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Violet, contentColor = Ink)) {
                Icon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = { MediaSessionBridge.next() }) { Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp)) }
        }
        Text(if (now.connected) "Connected to device media session" else "Enable notification access to connect to music apps", color = Muted, fontSize = 12.sp)
    }
}

private fun Modifier.clipIfNeeded(): Modifier = this
