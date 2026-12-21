package app.bettercast.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import app.bettercast.R
import app.bettercast.media.SharedItem
import kotlinx.coroutines.delay

private enum class VlcTarget { Pc, Tv }

/**
 * "Play with VLC": shows one file's real direct URL with a dedicated Copy button and the
 * four VLC steps. The app only gives you the link; it never tries to open VLC on another device.
 * [url] is null while the server is stopped, in which case there is nothing to copy.
 */
@Composable
internal fun VlcInstructionsDialog(item: SharedItem, url: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(VlcTarget.Pc) }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vlc_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (url != null) {
                            SelectionContainer { Text(url, style = MaterialTheme.typography.bodyMedium) }
                            Button(onClick = { copyAddress(context, url); copied = true }) {
                                Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(
                                    stringResource(if (copied) R.string.copied else R.string.copy_link),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        } else {
                            Text(stringResource(R.string.vlc_server_stopped), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = target == VlcTarget.Pc,
                        onClick = { target = VlcTarget.Pc },
                        label = { Text("\uD83D\uDCBB " + stringResource(R.string.vlc_tab_pc)) },
                    )
                    FilterChip(
                        selected = target == VlcTarget.Tv,
                        onClick = { target = VlcTarget.Tv },
                        label = { Text("\uD83D\uDCFA " + stringResource(R.string.vlc_tab_tv)) },
                    )
                }
                when (target) {
                    VlcTarget.Pc ->
                        listOf(R.string.vlc_step1, R.string.vlc_step2, R.string.vlc_step3, R.string.vlc_step4)
                            .forEachIndexed { i, res -> StepRow(i + 1, stringResource(res)) }
                    // Same steps as the How to Use TV section, so the two can never disagree.
                    VlcTarget.Tv -> {
                        listOf(
                            R.string.howto_tv_step1, R.string.howto_tv_step2, R.string.howto_tv_step3,
                            R.string.howto_tv_step4, R.string.howto_tv_step5,
                        ).forEachIndexed { i, res -> StepRow(i + 1, stringResource(res)) }
                        Text(
                            stringResource(R.string.howto_tv_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}
