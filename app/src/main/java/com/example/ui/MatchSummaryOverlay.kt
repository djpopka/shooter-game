package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionRole
import com.example.model.MatchSnapshot
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberCoral
import com.example.ui.theme.SlateArmor
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian

@Composable
fun PauseMatchOverlay(
    onResume: () -> Unit,
    onOpenSettings: () -> Unit,
    onLeaveMatch: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian.copy(alpha = 0.78f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = TacticalNavy),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MATCH PAUSED", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)
                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pause_resume_button")
                ) {
                    Text("RESUME COMBAT", style = MaterialTheme.typography.titleLarge, color = VoidObsidian)
                }

                OutlinedButton(
                    onClick = onOpenSettings,
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_settings_button")
                ) {
                    Text("CONTROLS & SETTINGS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }

                OutlinedButton(
                    onClick = onLeaveMatch,
                    border = BorderStroke(1.dp, CrimsonAlert),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_leave_button")
                ) {
                    Text("EXIT TO LOBBY", style = MaterialTheme.typography.titleMedium, color = CrimsonAlert)
                }
            }
        }
    }
}

@Composable
fun MatchSummaryOverlay(
    snapshot: MatchSnapshot,
    connectionRole: ConnectionRole,
    onPlayAgain: () -> Unit,
    onReturnToLobby: () -> Unit
) {
    val sortedPlayers = snapshot.players.sortedByDescending { it.kills * 100 - it.deaths }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian.copy(alpha = 0.86f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = TacticalNavy),
            border = BorderStroke(1.5.dp, SolarAmber.copy(alpha = 0.7f)),
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MATCH COMPLETE", style = MaterialTheme.typography.labelLarge, color = SolarAmber)
                Text(
                    text = snapshot.winnerText.ifBlank { "ARENA RESULTS" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = ElectricCyan
                )

                // Scoreboard Table
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("OPERATOR", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1.4f))
                        Text("KILLS", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(0.6f))
                        Text("DEATHS", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(0.6f))
                    }

                    sortedPlayers.forEachIndexed { idx, p ->
                        val isMe = p.id == snapshot.localPlayerId
                        Surface(
                            color = if (isMe) CyanMuted else SlateArmor,
                            shape = RoundedCornerShape(10.dp),
                            border = if (isMe) BorderStroke(1.dp, ElectricCyan) else null
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${p.name}" + if (p.isBot) " [BOT]" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isMe) ElectricCyan else if (p.team == 1) EmberCoral else TextPrimary,
                                    modifier = Modifier.weight(1.4f)
                                )
                                Text("${p.kills}", style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.weight(0.6f))
                                Text("${p.deaths}", style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.weight(0.6f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (connectionRole != ConnectionRole.LAN_CLIENT) {
                        Button(
                            onClick = onPlayAgain,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("summary_play_again_button")
                        ) {
                            Text("PLAY AGAIN", style = MaterialTheme.typography.titleMedium, color = VoidObsidian)
                        }
                    }
                    OutlinedButton(
                        onClick = onReturnToLobby,
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("summary_lobby_button")
                    ) {
                        Text("LOBBY", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                }
            }
        }
    }
}
