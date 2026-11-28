package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ArenaMapId
import com.example.model.GameMode
import com.example.model.PlayerPreferences
import com.example.model.WeaponType
import com.example.network.LanLobbyState
import com.example.network.LanMultiplayerManager
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberCoral
import com.example.ui.theme.EmberMuted
import com.example.ui.theme.EmeraldVital
import com.example.ui.theme.SlateArmor
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian

@Composable
fun LobbyScreen(
    preferences: PlayerPreferences,
    selectedMap: ArenaMapId,
    selectedMode: GameMode,
    selectedWeapon: WeaponType,
    onSelectMap: (ArenaMapId) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onSelectWeapon: (WeaponType) -> Unit,
    onPlaySolo: () -> Unit,
    onHostLan: () -> Unit,
    onJoinLan: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner with Title & Operator Badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_arena_banner),
                    contentDescription = "Vector Strike 3D Arena",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    VoidObsidian.copy(alpha = 0.20f),
                                    VoidObsidian.copy(alpha = 0.65f),
                                    VoidObsidian
                                )
                            )
                        )
                )

                // Top Bar inside Hero
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = TacticalNavy.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldVital)
                            )
                            Text(
                                text = preferences.callsign,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(TacticalNavy.copy(alpha = 0.90f))
                            .testTag("lobby_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Operator Settings",
                            tint = ElectricCyan
                        )
                    }
                }

                // Title & Career Stats
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "VECTOR STRIKE",
                        style = MaterialTheme.typography.displayLarge,
                        color = TextPrimary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatChip(label = "KILLS", value = preferences.totalKills.toString())
                        StatChip(label = "WINS", value = preferences.totalWins.toString())
                        StatChip(label = "MATCHES", value = preferences.totalMatches.toString())
                    }
                }
            }

            // Primary Combat Deployment Actions
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onPlaySolo,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .testTag("play_solo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = VoidObsidian,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "PLAY SOLO (VS BOTS)",
                        style = MaterialTheme.typography.headlineMedium,
                        color = VoidObsidian,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LobbyModeCard(
                        title = "HOST LAN",
                        subtitle = "Create Wi-Fi room",
                        icon = Icons.Default.Dns,
                        accent = EmberCoral,
                        tag = "host_lan_button",
                        onClick = onHostLan,
                        modifier = Modifier.weight(1f)
                    )
                    LobbyModeCard(
                        title = "JOIN LAN",
                        subtitle = "Join nearby phone",
                        icon = Icons.Default.WifiFind,
                        accent = ElectricCyan,
                        tag = "join_lan_button",
                        onClick = onJoinLan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Arena & Mode Selector
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ARENA & RULESET",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArenaMapId.entries.forEach { map ->
                        val selected = map == selectedMap
                        val accent = Color(map.accentHex)
                        Surface(
                            color = if (selected) accent.copy(alpha = 0.14f) else TacticalNavy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accent else SlateBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectMap(map) }
                                .testTag("map_card_${map.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = map.displayName.uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (selected) accent else TextPrimary
                                )
                                Text(
                                    text = map.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GameMode.entries.forEach { mode ->
                        val selected = mode == selectedMode
                        Surface(
                            color = if (selected) CyanMuted else TacticalNavy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) ElectricCyan else SlateBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { onSelectMode(mode) }
                                .testTag("mode_chip_${mode.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ElectricCyan else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Weapon Loadout Selector
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PRIMARY WEAPON LOADOUT",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )

                WeaponType.entries.forEach { weapon ->
                    val selected = weapon == selectedWeapon
                    Surface(
                        color = if (selected) SlateArmor else TacticalNavy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ElectricCyan else SlateBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectWeapon(weapon) }
                            .testTag("weapon_card_${weapon.shortName.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = weapon.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) ElectricCyan else TextPrimary
                                )
                                val desc = when (weapon) {
                                    WeaponType.PULSE_RIFLE -> "Rapid automatic plasma • ${weapon.magSize} rd mag"
                                    WeaponType.SCATTERGUN -> "5-pellet close quarters blast • ${weapon.magSize} shells"
                                    WeaponType.RAIL_LANCE -> "High-velocity precision slug • ${weapon.magSize} charges"
                                }
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            Surface(
                                color = if (selected) ElectricCyan.copy(alpha = 0.2f) else VoidObsidian,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "DMG ${weapon.damage * weapon.pellets}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ElectricCyan else TextMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HostLobbyScreen(
    lobbyState: LanLobbyState,
    selectedMap: ArenaMapId,
    selectedMode: GameMode,
    fillWithBots: Boolean,
    onSelectMap: (ArenaMapId) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onToggleFillBots: (Boolean) -> Unit,
    onLaunchMatch: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("host_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("LAN MULTIPLAYER HOST", style = MaterialTheme.typography.headlineMedium, color = EmberCoral)
                    Text("Share Wi-Fi or Mobile Hotspot with friends", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }

            // Connection Address Card
            Card(
                colors = CardDefaults.cardColors(containerColor = TacticalNavy),
                border = BorderStroke(1.dp, EmberCoral.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = EmberCoral)
                        Text("ROOM BROADCAST ACTIVE", style = MaterialTheme.typography.labelLarge, color = EmberCoral)
                    }
                    Text(
                        text = if (lobbyState.hostIpAddress.isNotBlank()) {
                            "Direct IP: ${lobbyState.hostIpAddress}:${lobbyState.hostPort}"
                        } else {
                            "Initializing local server..."
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Nearby phones on the same Wi-Fi will see this room automatically under Join LAN, or can enter the Direct IP above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // Connected Players List
            Card(
                colors = CardDefaults.cardColors(containerColor = TacticalNavy),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricCyan)
                            Text("SQUAD LOBBY (${lobbyState.peers.size})", style = MaterialTheme.typography.titleLarge)
                        }
                    }

                    lobbyState.peers.forEach { peer ->
                        Surface(
                            color = SlateArmor,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(peer.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = if (peer.isHost) "HOST" else "CONNECTED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (peer.isHost) EmberCoral else EmeraldVital
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = SolarAmber)
                            Column {
                                Text("Fill Empty Slots with Bots", style = MaterialTheme.typography.titleMedium)
                                Text("Adds tactical AI up to 4 combatants", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                        Switch(
                            checked = fillWithBots,
                            onCheckedChange = onToggleFillBots,
                            colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                        )
                    }
                }
            }

            // Quick Map & Mode Switch
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ArenaMapId.entries.forEach { map ->
                    val selected = map == selectedMap
                    OutlinedButton(
                        onClick = { onSelectMap(map) },
                        border = BorderStroke(1.dp, if (selected) ElectricCyan else SlateBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) CyanMuted else TacticalNavy
                        ),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(map.displayName, color = if (selected) ElectricCyan else TextSecondary)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GameMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    OutlinedButton(
                        onClick = { onSelectMode(mode) },
                        border = BorderStroke(1.dp, if (selected) EmberCoral else SlateBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) EmberMuted else TacticalNavy
                        ),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(mode.displayName, color = if (selected) EmberCoral else TextSecondary)
                    }
                }
            }

            Button(
                onClick = onLaunchMatch,
                colors = ButtonDefaults.buttonColors(containerColor = EmberCoral),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("launch_lan_match_button")
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = VoidObsidian)
                Spacer(Modifier.width(8.dp))
                Text("LAUNCH 3D ARENA", style = MaterialTheme.typography.titleLarge, color = VoidObsidian)
            }
        }
    }
}

@Composable
fun JoinLobbyScreen(
    lobbyState: LanLobbyState,
    onRefreshScan: () -> Unit,
    onConnectDirect: (String, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var ipInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf(LanMultiplayerManager.DEFAULT_PORT.toString()) }

    val connected = lobbyState.peers.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("join_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("JOIN LOCAL MATCH", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)
                        Text("Same Wi-Fi or Hotspot", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }

                IconButton(
                    onClick = onRefreshScan,
                    modifier = Modifier.size(48.dp).testTag("join_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = ElectricCyan)
                }
            }

            if (lobbyState.errorMessage != null) {
                Surface(
                    color = CrimsonAlert.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonAlert)
                ) {
                    Text(
                        text = lobbyState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonAlert,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            AnimatedVisibility(visible = connected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TacticalNavy),
                    border = BorderStroke(1.5.dp, EmeraldVital),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("CONNECTED TO HOST", style = MaterialTheme.typography.labelLarge, color = EmeraldVital)
                        Text(
                            text = "${lobbyState.mapId.displayName} • ${lobbyState.gameMode.displayName}",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Waiting for host to launch match... (${lobbyState.peers.size} players in room)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        lobbyState.peers.forEach { peer ->
                            Text("• ${peer.name}", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        }
                    }
                }
            }

            // Discovered Nearby Rooms
            Card(
                colors = CardDefaults.cardColors(containerColor = TacticalNavy),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                        Text(
                            text = lobbyState.statusMessage.ifBlank { "Scanning local Wi-Fi..." },
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }

                    if (lobbyState.discoveredRooms.isEmpty()) {
                        Text(
                            text = "No rooms discovered yet. Make sure both phones are on the same Wi-Fi or Hotspot, or connect via Direct IP below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        lobbyState.discoveredRooms.forEach { room ->
                            Surface(
                                color = SlateArmor,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onConnectDirect(room.hostAddress, room.port) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${room.roomTitle}'s Arena", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text("${room.mapName} • ${room.hostAddress}:${room.port}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    }
                                    Text("JOIN", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                                }
                            }
                        }
                    }
                }
            }

            // Direct IP Fallback
            Card(
                colors = CardDefaults.cardColors(containerColor = TacticalNavy),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("DIRECT IP CONNECT", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = ipInput,
                            onValueChange = { ipInput = it },
                            label = { Text("Host IP") },
                            placeholder = { Text("192.168.43.1") },
                            singleLine = true,
                            modifier = Modifier.weight(2f).testTag("direct_ip_input")
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("direct_port_input")
                        )
                    }
                    Button(
                        onClick = {
                            val p = portInput.toIntOrNull() ?: LanMultiplayerManager.DEFAULT_PORT
                            if (ipInput.isNotBlank()) onConnectDirect(ipInput, p)
                        },
                        enabled = ipInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("direct_connect_button")
                    ) {
                        Text("CONNECT TO HOST", style = MaterialTheme.typography.titleLarge, color = VoidObsidian)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = ElectricCyan, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun LobbyModeCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TacticalNavy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
