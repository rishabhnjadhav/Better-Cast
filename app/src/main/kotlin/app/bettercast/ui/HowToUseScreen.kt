package app.bettercast.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.bettercast.R
import app.bettercast.service.CastRuntime
import kotlinx.coroutines.delay

/**
 * In-app instructions for streaming to a PC and to a TV. Reads the same [CastRuntime.state] the
 * Home screen uses, so the address shown is always the server's real, current one, and reuses
 * [copyAddress] rather than duplicating it.
 *
 * Every colour comes from [MaterialTheme.colorScheme] (never a literal), and the screen sits in a
 * [Scaffold], so it follows the app's System / Light / Dark choice instead of the window theme.
 */
@Composable
fun HowToUseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state by CastRuntime.state.collectAsStateWithLifecycle()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }

    val colors = MaterialTheme.colorScheme
    val stepsCard = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow, contentColor = colors.onSurface)
    val infoCard = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface)

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    Text(
                        stringResource(R.string.how_to_use),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    stringResource(R.string.how_to_use_intro),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.howto_copy_title), style = MaterialTheme.typography.titleMedium)
                        val url = state.httpUrl.takeIf { state.running }
                        if (url != null) {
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
                                Text(stringResource(R.string.copied), style = MaterialTheme.typography.labelLarge)
                            }
                            Text(stringResource(R.string.howto_copy_hint), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(stringResource(R.string.howto_copy_not_running), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item { SectionHeader(emoji = "\uD83D\uDCFA", title = stringResource(R.string.howto_tv_title)) }
            item {
                StepsCard(
                    stepsCard,
                    listOf(
                        R.string.howto_tv_step1, R.string.howto_tv_step2, R.string.howto_tv_step3,
                        R.string.howto_tv_step4, R.string.howto_tv_step5,
                    ),
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoCard(infoCard, stringResource(R.string.howto_tv_dlna_title), stringResource(R.string.howto_tv_dlna_body))
                    InfoCard(infoCard, stringResource(R.string.howto_tv_url_title), stringResource(R.string.howto_tv_url_body))
                    Text(
                        stringResource(R.string.howto_tv_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item { SectionHeader(emoji = "\uD83D\uDCBB", title = stringResource(R.string.howto_pc_title)) }
            item {
                StepsCard(
                    stepsCard,
                    listOf(
                        R.string.howto_pc_step1, R.string.howto_pc_step2, R.string.howto_pc_step3,
                        R.string.howto_pc_step4, R.string.howto_pc_step5,
                    ),
                )
            }

            item { SectionHeader(emoji = "\u26A0\uFE0F", title = stringResource(R.string.howto_troubleshoot_title)) }
            item {
                Card(Modifier.fillMaxWidth(), colors = stepsCard) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            R.string.howto_tip_same_network, R.string.howto_tip_isolation,
                            R.string.howto_tip_firewall, R.string.howto_tip_vpn, R.string.howto_tip_ip_changed,
                        ).forEach { BulletRow(stringResource(it)) }
                    }
                }
            }
        }
    }
}

/** Section title with its icon in a tonal badge, so the label reads clearly in light and dark. */
@Composable
private fun SectionHeader(emoji: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, style = MaterialTheme.typography.titleMedium) }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 12.dp).semantics { heading() },
        )
    }
}

@Composable
private fun StepsCard(colors: androidx.compose.material3.CardColors, steps: List<Int>) {
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            steps.forEachIndexed { i, res -> StepRow(i + 1, stringResource(res)) }
        }
    }
}

/** A numbered step: a filled circle with the step number, then the instruction text. */
@Composable
internal fun StepRow(number: Int, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 12.dp, top = 2.dp),
        )
    }
}

@Composable
private fun BulletRow(text: String) {
    Row(Modifier.fillMaxWidth()) {
        Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InfoCard(colors: androidx.compose.material3.CardColors, title: String, body: String) {
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
