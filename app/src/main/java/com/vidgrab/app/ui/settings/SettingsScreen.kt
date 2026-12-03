package com.vidgrab.app.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vidgrab.app.data.Account
import com.vidgrab.app.data.CookieStore
import com.vidgrab.app.data.Prefs
import com.vidgrab.app.engine.Engine
import com.vidgrab.app.engine.ErrorText
import com.vidgrab.app.ui.components.AppCard
import com.vidgrab.app.ui.components.IconBubble
import com.vidgrab.app.ui.components.SectionTitle
import com.vidgrab.app.ui.login.LoginActivity
import com.vidgrab.app.ui.theme.Success
import com.vidgrab.app.util.Platform
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Engine.version.collectAsStateWithLifecycle()
    val updating by Engine.updating.collectAsStateWithLifecycle()

    var connections by remember { mutableFloatStateOf(Prefs.connections.toFloat()) }
    var parallel by remember { mutableFloatStateOf(Prefs.maxParallel.toFloat()) }
    var h264 by remember { mutableStateOf(Prefs.preferH264) }
    var metadata by remember { mutableStateOf(Prefs.embedMetadata) }
    var autoUpdate by remember { mutableStateOf(Prefs.autoUpdate) }
    var nightly by remember { mutableStateOf(Prefs.nightly) }
    var accountsVersion by remember { mutableIntStateOf(0) }

    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        accountsVersion++
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium) }

        // ---------------------------------------------------------- speed
        item { SectionTitle("Speed") }
        item {
            AppCard {
                SliderRow(
                    Icons.Rounded.Bolt, MaterialTheme.colorScheme.primary, "Connections per file",
                    connections.roundToInt().let { n ->
                        when {
                            n <= 1 -> "1 — one connection. Use only if downloads fail."
                            n >= 16 -> "16 — each file downloads in 16 parts at once (fastest)"
                            else -> "$n — each file downloads in $n parts at once. 16 is fastest."
                        }
                    },
                    connections, 1f..16f, 0,
                ) { connections = it; Prefs.connections = it.roundToInt() }
                Divider()
                SliderRow(
                    Icons.Rounded.ViewStream, MaterialTheme.colorScheme.primary, "Simultaneous downloads",
                    "${parallel.roundToInt()} at a time",
                    parallel, 1f..5f, 0,
                ) { parallel = it; Prefs.maxParallel = it.roundToInt() }
            }
        }

        // ---------------------------------------------------------- quality
        item { SectionTitle("Quality") }
        item {
            AppCard {
                ToggleRow(
                    Icons.Rounded.HighQuality, MaterialTheme.colorScheme.primary, "Prefer H.264 / MP4",
                    "Plays everywhere (gallery, WhatsApp, old phones). 4K and above still use VP9/AV1 when that's all there is.",
                    h264,
                ) { h264 = it; Prefs.preferH264 = it }
                Divider()
                ToggleRow(
                    Icons.Rounded.Image, MaterialTheme.colorScheme.secondary, "Add title & cover art",
                    "Embed metadata, and album art in MP3s",
                    metadata,
                ) { metadata = it; Prefs.embedMetadata = it }
            }
        }

        // ---------------------------------------------------------- accounts
        item { SectionTitle("Accounts (optional)") }
        item {
            AppCard {
                Text(
                    "Sign in only if a post won't load (private or login-only). Your login stays on this phone and is used only to download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Account.entries.forEachIndexed { i, acc ->
                    if (i > 0) Divider()
                    val signedIn = remember(accountsVersion) { CookieStore.isSignedIn(context, acc) }
                    val color = Color(
                        when (acc) {
                            Account.Instagram -> Platform.Instagram.color
                            Account.X -> Platform.X.color
                            Account.Facebook -> Platform.Facebook.color
                        }
                    )
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.AccountCircle, color)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(acc.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (signedIn) "Signed in" else "Not signed in",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (signedIn) Success else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (signedIn) {
                            OutlinedButton(onClick = {
                                CookieStore.signOut(context, acc); accountsVersion++
                            }, shape = RoundedCornerShape(12.dp)) { Text("Sign out") }
                        } else {
                            Button(onClick = {
                                loginLauncher.launch(Intent(context, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_ACCOUNT, acc.name))
                            }, shape = RoundedCornerShape(12.dp)) { Text("Sign in") }
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------- engine
        item { SectionTitle("Engine") }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.Rounded.Memory, MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("yt-dlp", style = MaterialTheme.typography.titleMedium)
                        Text(version.ifBlank { "Starting…" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        enabled = !updating,
                        onClick = {
                            scope.launch {
                                val msg = try {
                                    if (Engine.update(context)) "Engine updated" else "Already up to date"
                                } catch (e: Throwable) {
                                    "Update failed: " + ErrorText.friendly(e, "")
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        if (updating) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Updating")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update")
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "If a site suddenly stops working, update — fixes ship within days.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Divider()
                ToggleRow(Icons.Rounded.Update, MaterialTheme.colorScheme.primary, "Auto-update daily", "Check for a new engine when the app opens", autoUpdate) {
                    autoUpdate = it; Prefs.autoUpdate = it
                }
                Divider()
                ToggleRow(Icons.Rounded.Science, MaterialTheme.colorScheme.secondary, "Nightly builds", "Newest fixes first, slightly less tested", nightly) {
                    nightly = it; Prefs.nightly = it
                }
            }
        }

        // ---------------------------------------------------------- about
        item { SectionTitle("About") }
        item {
            AppCard {
                InfoRow(Icons.Rounded.Folder, "Saved to", "Videos → Movies/VidGrab\nAudio → Music/VidGrab\nPhotos → Pictures/VidGrab")
                Divider()
                InfoRow(
                    Icons.Rounded.Info, "Everything runs on your phone",
                    "No servers, no accounts, no tracking. Download only content you have the right to save, and respect each platform's terms.",
                )
            }
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun ToggleRow(icon: ImageVector, tint: Color, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    icon: ImageVector, tint: Color, title: String, subtitle: String,
    value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps, modifier = Modifier.padding(start = 52.dp))
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        IconBubble(icon, MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
