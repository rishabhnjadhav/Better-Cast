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
import androidx.activity.SystemBarStyle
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
        setContent {
            // null = no saved choice yet, so follow the Android system theme; set by the header toggle.
            val themePreference = remember { ThemePreference(applicationContext) }
            var darkOverride by remember { mutableStateOf(themePreference.read()) }
            val dark = darkOverride ?: isSystemInDarkTheme()

            // Keep status/navigation bar icon contrast in step with the app theme, not only the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF),
                        android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b),
                    ) { dark },
                )
                onDispose { }
            }

            BetterCastTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Local two-screen navigation: no nav-compose dependency needed for one extra screen.
                    // Saveable, so neither a theme switch nor a system-driven recreation resets it.
                    var screen by rememberSaveable { mutableStateOf(AppScreen.Home) }
                    when (screen) {
                        AppScreen.Home -> HomeScreen(
                            darkTheme = dark,
                            onToggleTheme = {
                                val next = !dark
                                darkOverride = next
                                themePreference.save(next)
                            },
                            onHowToUse = { screen = AppScreen.HowToUse },
                        )
                        AppScreen.HowToUse -> HowToUseScreen(onBack = { screen = AppScreen.Home })
                    }
                }
            }
        }
    }
}

private enum class AppScreen { Home, HowToUse }

/** Functional baseline theme. The visual identity is a separate, approval-gated step. */
@Composable
fun BetterCastTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val dark = darkTheme
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun HomeScreen(darkTheme: Boolean, onToggleTheme: () -> Unit, onHowToUse: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = CastRuntime.library
    val items by library.itemsFlow.collectAsStateWithLifecycle()
    val state by CastRuntime.state.collectAsStateWithLifecycle()
    var copied by remember { mutableStateOf(false) }
    var copiedItemId by remember { mutableStateOf<String?>(null) }
    var vlcItemId by remember { mutableStateOf<String?>(null) }
    var batteryUnrestricted by remember { mutableStateOf(true) }

    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }
    LaunchedEffect(copiedItemId) { if (copiedItemId != null) { delay(1500); copiedItemId = null } }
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

    // Looked up by id so removing the file (or stopping the server) updates or closes the dialog.
    items.firstOrNull { it.id == vlcItemId }?.let { item ->
        VlcInstructionsDialog(
            item = item,
            url = directMediaUrl(state.httpUrl.takeIf { state.running }, item),
            onDismiss = { vlcItemId = null },
        )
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
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge)
                    }
                    Row {
                        // Moon in light mode (tap for dark), sun in dark mode (tap for light).
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                painterResource(if (darkTheme) R.drawable.ic_sun else R.drawable.ic_moon),
                                contentDescription = stringResource(if (darkTheme) R.string.theme_to_light else R.string.theme_to_dark),
                            )
                        }
                        IconButton(onClick = onHowToUse) {
                            Icon(Icons.Default.Info, contentDescription = stringResource(R.string.how_to_use))
                        }
                    }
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
                        val itemUrl = directMediaUrl(state.httpUrl.takeIf { state.running }, item)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { itemUrl?.let { copyAddress(context, it); copiedItemId = item.id } },
                                enabled = itemUrl != null,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text(stringResource(if (copiedItemId == item.id) R.string.copied else R.string.copy_link))
                            }
                            TextButton(
                                onClick = { vlcItemId = item.id },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) { Text(stringResource(R.string.vlc_instructions)) }
                        }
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

/** Shared with HowToUseScreen so both copy the server link the same way. */
internal fun copyAddress(context: Context, url: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), url))
}
