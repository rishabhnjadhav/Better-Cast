package app.bettercast.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.bettercast.R
import app.bettercast.service.CastRuntime
import app.bettercast.service.CastService
import app.bettercast.service.DiscoveryStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BetterCastTheme { HomeScreen() } }
    }
}

/** Functional baseline theme. The visual identity is a separate, approval-gated step. */
@Composable
fun BetterCastTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = CastRuntime.library
    val items by library.itemsFlow.collectAsStateWithLifecycle()
    val state by CastRuntime.state.collectAsStateWithLifecycle()
    var copied by remember { mutableStateOf(false) }
    var batteryUnrestricted by remember { mutableStateOf(true) }

    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }
    LifecycleResumeEffect(Unit) { // the user may change this in system settings and come back
        batteryUnrestricted = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        onPauseOrDispose { }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { library.add(uris) }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        CastService.start(context) // the service runs even if the notification is declined
    }

    fun startServer() {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else CastService.start(context)
    }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = padding.calculateTopPadding() + 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge)
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (state.running) {
                            Text(stringResource(R.string.sharing_on), style = MaterialTheme.typography.titleMedium)
                            state.httpUrl?.let { url ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SelectionContainer(Modifier.weight(1f)) {
                                        Text(url, style = MaterialTheme.typography.bodyLarge)
                                    }
                                    IconButton(onClick = { copyAddress(context, url); copied = true }) {
                                        Icon(
                                            painterResource(R.drawable.ic_copy),
                                            contentDescription = stringResource(R.string.copy_address),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                AnimatedVisibility(copied) {
                                    Text(
                                        stringResource(R.string.copied),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                }
                            }
                            Text(
                                stringResource(
                                    when (state.discovery) {
                                        DiscoveryStatus.Active -> R.string.discovery_active
                                        DiscoveryStatus.Unavailable -> R.string.discovery_unavailable
                                        DiscoveryStatus.Off -> R.string.discovery_off
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                stringResource(
                                    R.string.stats, state.activeStreams,
                                    Formatter.formatShortFileSize(context, state.bytesServed),
                                    Formatter.formatShortFileSize(context, state.throughputBps),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            Text(stringResource(R.string.server_stopped), style = MaterialTheme.typography.titleMedium)
                        }
                        if (state.running && !batteryUnrestricted) {
                            Text(stringResource(R.string.battery_hint), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                            }) { Text(stringResource(R.string.battery_action)) }
                        }
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Spacer(Modifier.height(4.dp))
                        if (state.running) {
                            OutlinedButton(onClick = { CastService.stop(context) }) { Text(stringResource(R.string.stop_sharing)) }
                        } else {
                            Button(onClick = { startServer() }, enabled = items.isNotEmpty()) { Text(stringResource(R.string.start_sharing)) }
                            if (items.isEmpty()) Text(stringResource(R.string.add_to_start), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.shared_media, items.size), style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { picker.launch(arrayOf("video/*", "image/*", "audio/*")) }) {
                        Text(stringResource(R.string.add_files))
                    }
                }
            }
            if (items.isEmpty()) {
                item { Text(stringResource(R.string.empty_library), style = MaterialTheme.typography.bodyMedium) }
            }
            items(items, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(
                                R.string.item_detail, item.mime,
                                if (item.size >= 0) Formatter.formatShortFileSize(context, item.size) else stringResource(R.string.unknown_size),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { scope.launch { library.remove(item.id) } }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_item, item.name))
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun copyAddress(context: Context, url: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), url))
}
