package moe.rukamori.archivetune.ui.screens.settings

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.link.VengeanceLinkViewModel
import moe.rukamori.archivetune.ui.player.HelioxPlayerHaptics
import moe.rukamori.archivetune.ui.vengeance.HelioxDesignTokens
import moe.rukamori.archivetune.ui.vengeance.LocalPureBlack
import moe.rukamori.archivetune.ui.vengeance.UiSurfaceRole
import moe.rukamori.archivetune.ui.vengeance.helioxSurface
import moe.rukamori.archivetune.utils.makeTimeString
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VengeanceLinkScreen(
    navController: NavController,
    viewModel: VengeanceLinkViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val haptic = LocalHapticFeedback.current
    val pureBlack = LocalPureBlack.current
    val uiState by viewModel.uiState.collectAsState()
    val phoneMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) })

    DisposableEffect(viewModel) {
        viewModel.setPollingActive(true)
        onDispose { viewModel.setPollingActive(false) }
    }

    var hostInput by rememberSaveable(uiState.pairing.host, uiState.pairing.port) {
        mutableStateOf(
            if (uiState.pairing.host.isNotBlank()) {
                "${uiState.pairing.host}:${uiState.pairing.port}"
            } else {
                ""
            },
        )
    }
    var secretInput by rememberSaveable { mutableStateOf("") }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.vlink_title),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.vlink_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.vlink_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshRemoteState(silent = false) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = stringResource(R.string.vlink_refresh),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val cardShape = RoundedCornerShape(HelioxDesignTokens.Radii.Card)

            // Status / Error Banner
            if (uiState.errorMessage != null || uiState.statusMessage != null) {
                val isError = uiState.errorMessage != null
                Surface(
                    shape = cardShape,
                    color =
                        if (isError) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.60f)
                        },
                    border =
                        BorderStroke(
                            1.dp,
                            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uiState.errorMessage ?: uiState.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // Remote Now Playing & Control Card
            val remote = uiState.remoteState
            if (uiState.pairing.isConfigured) {
                Surface(
                    shape = cardShape,
                    color = Color.Transparent,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .helioxSurface(
                                shape = cardShape,
                                role = UiSurfaceRole.CARD,
                                pureBlack = pureBlack,
                            ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = remote?.deviceName?.ifBlank { uiState.pairing.deviceName } ?: uiState.pairing.host,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text =
                                        if (uiState.isConnected) {
                                            stringResource(R.string.vlink_connected_host, uiState.pairing.host, uiState.pairing.port)
                                        } else {
                                            stringResource(R.string.vlink_reconnecting)
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color =
                                        if (uiState.isConnected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            }
                            OutlinedButton(onClick = { viewModel.disconnect() }) {
                                Text(stringResource(R.string.vlink_unpair))
                            }
                        }

                        if (remote?.track != null) {
                            val track = remote.track
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = track.thumbnail,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier =
                                        Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist.ifBlank { "Vengeance Desktop" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (track.durationSec > 0) {
                                        val frac = (remote.positionSec / track.durationSec.toDouble()).toFloat().coerceIn(0f, 1f)
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { frac },
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text =
                                    if (uiState.isConnected) {
                                        stringResource(R.string.vlink_nothing_playing_pc)
                                    } else {
                                        stringResource(R.string.vlink_waiting_pc_state)
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    HelioxPlayerHaptics.performSkip(haptic)
                                    viewModel.sendRemoteControl("prev")
                                },
                                enabled = uiState.isConnected,
                            ) {
                                Icon(painterResource(R.drawable.skip_previous), contentDescription = stringResource(R.string.vlink_previous))
                            }
                            Button(
                                onClick = {
                                    HelioxPlayerHaptics.performPlayPause(haptic)
                                    viewModel.sendRemoteControl("play-pause")
                                },
                                enabled = uiState.isConnected,
                            ) {
                                Icon(
                                    painter = painterResource(if (remote?.isPlaying == true) R.drawable.pause else R.drawable.play),
                                    contentDescription = stringResource(R.string.vlink_play_pause_desc),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(
                                        if (remote?.isPlaying == true) R.string.vlink_pause_pc else R.string.vlink_play_pc,
                                    ),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    HelioxPlayerHaptics.performSkip(haptic)
                                    viewModel.sendRemoteControl("next")
                                },
                                enabled = uiState.isConnected,
                            ) {
                                Icon(painterResource(R.drawable.skip_next), contentDescription = stringResource(R.string.vlink_next))
                            }
                        }

                        // PC Volume Slider
                        var volDrag by remember(remote?.volume) { mutableFloatStateOf((remote?.volume ?: 85).toFloat()) }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(R.string.vlink_pc_volume), style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${volDrag.roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = volDrag,
                                onValueChange = { volDrag = it },
                                onValueChangeFinished = {
                                    viewModel.sendRemoteControl("volume", volDrag.roundToInt())
                                },
                                valueRange = 0f..100f,
                                enabled = uiState.isConnected,
                            )
                        }

                        // Gaming HUD Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.vlink_hud_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.vlink_hud_desc, remote?.hudLayout ?: "standard"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = remote?.hudEnabled == true,
                                onCheckedChange = {
                                    HelioxPlayerHaptics.performScrubStart(haptic)
                                    viewModel.sendRemoteControl("hud-toggle")
                                },
                                enabled = uiState.isConnected,
                            )
                        }
                    }
                }

                // 1-Tap Handoff Card
                Surface(
                    shape = cardShape,
                    color = Color.Transparent,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .helioxSurface(
                                shape = cardShape,
                                role = UiSurfaceRole.CARD,
                                pureBlack = pureBlack,
                            ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.vlink_handoff_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.vlink_pause_pc_on_handoff),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.vlink_pause_pc_on_handoff_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.pausePcOnHandoff,
                                onCheckedChange = {
                                    HelioxPlayerHaptics.performScrubStart(haptic)
                                    viewModel.setPausePcOnHandoff(it)
                                },
                            )
                        }
                        Button(
                            onClick = {
                                HelioxPlayerHaptics.performPlayPause(haptic)
                                val posMs = playerConnection?.player?.currentPosition ?: 0L
                                viewModel.sendPhoneTrackToPc(context, phoneMetadata, posMs)
                            },
                            enabled = uiState.isConnected && phoneMetadata != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text =
                                    phoneMetadata?.let {
                                        val posLabel = makeTimeString(playerConnection?.player?.currentPosition ?: 0L)
                                        stringResource(R.string.vlink_send_to_pc_track, it.title, posLabel)
                                    } ?: stringResource(R.string.vlink_no_track_phone),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                HelioxPlayerHaptics.performPlayPause(haptic)
                                viewModel.continuePcTrackOnPhone(context, playerConnection)
                            },
                            enabled = uiState.isConnected && remote?.track != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text =
                                    remote?.track?.let {
                                        val posLabel = makeTimeString((remote.positionSec * 1000).roundToLong())
                                        stringResource(R.string.vlink_continue_on_phone_track, it.title, posLabel)
                                    } ?: stringResource(R.string.vlink_no_track_pc),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Pair / Discovery Card
            Surface(
                shape = cardShape,
                color = Color.Transparent,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .helioxSurface(
                            shape = cardShape,
                            role = UiSurfaceRole.CARD,
                            pureBlack = pureBlack,
                        ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text =
                                    stringResource(
                                        if (uiState.pairing.isConfigured) {
                                            R.string.vlink_pair_another_pc
                                        } else {
                                            R.string.vlink_connect_desktop
                                        },
                                    ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.vlink_pair_instructions),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.scanLocalNetwork() },
                            enabled = !uiState.isScanning,
                        ) {
                            Icon(painterResource(R.drawable.wifi), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (uiState.isScanning) R.string.vlink_scanning_wifi else R.string.vlink_scan_wifi,
                                ),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                if (text.startsWith("vengeance-link://", ignoreCase = true)) {
                                    viewModel.pairWithUri(text)
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.vlink_copy_uri_first),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        ) {
                            Icon(painterResource(R.drawable.link), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.vlink_paste_qr_link))
                        }
                    }

                    if (uiState.discoveredHosts.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            uiState.discoveredHosts.forEach { host ->
                                AssistChip(
                                    onClick = { hostInput = "${host.host}:${host.port}" },
                                    label = { Text("${host.deviceName} (${host.host})") },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text(stringResource(R.string.vlink_host_label)) },
                        placeholder = { Text(stringResource(R.string.vlink_host_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text(stringResource(R.string.vlink_secret_label)) },
                        placeholder = { Text(stringResource(R.string.vlink_secret_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.pairWithHostAndSecret(hostInput, secretInput) },
                        enabled = !uiState.isConnecting && hostInput.isNotBlank() && secretInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                if (uiState.isConnecting) R.string.vlink_connecting else R.string.vlink_connect_and_pair,
                            ),
                        )
                    }
                }
            }
        }
    }
}
