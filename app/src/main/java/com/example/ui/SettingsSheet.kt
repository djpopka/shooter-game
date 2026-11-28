package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.PlayerPreferences
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SlateArmor
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: PlayerPreferences,
    onDismiss: () -> Unit,
    onSave: (callsign: String, sensitivity: Float, autoFire: Boolean, sound: Boolean, haptics: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var callsign by remember(preferences.callsign) { mutableStateOf(preferences.callsign) }
    var sensitivity by remember(preferences.sensitivity) { mutableFloatStateOf(preferences.sensitivity) }
    var autoFire by remember(preferences.autoFire) { mutableStateOf(preferences.autoFire) }
    var sound by remember(preferences.soundEnabled) { mutableStateOf(preferences.soundEnabled) }
    var haptics by remember(preferences.hapticsEnabled) { mutableStateOf(preferences.hapticsEnabled) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TacticalNavy
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "OPERATOR SETTINGS",
                style = MaterialTheme.typography.headlineMedium,
                color = ElectricCyan
            )

            OutlinedTextField(
                value = callsign,
                onValueChange = { callsign = it.take(12) },
                label = { Text("Operator Callsign") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_callsign_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Look Sensitivity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx", sensitivity),
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                }
                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    valueRange = 0.4f..2.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = ElectricCyan,
                        inactiveTrackColor = SlateArmor
                    ),
                    modifier = Modifier.testTag("settings_sensitivity_slider")
                )
            }

            SettingToggleRow(
                title = "Auto-Fire on Target",
                subtitle = "Automatically fire when crosshair locks onto an enemy",
                checked = autoFire,
                onCheckedChange = { autoFire = it },
                tag = "settings_autofire_switch"
            )

            SettingToggleRow(
                title = "Synthesized Sound FX",
                subtitle = "Weapon shots, hit markers, and elimination chimes",
                checked = sound,
                onCheckedChange = { sound = it },
                tag = "settings_sound_switch"
            )

            SettingToggleRow(
                title = "Combat Haptics",
                subtitle = "Tactile vibration on shots, hits, and incoming damage",
                checked = haptics,
                onCheckedChange = { haptics = it },
                tag = "settings_haptics_switch"
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(callsign, sensitivity, autoFire, sound, haptics)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("settings_save_button")
            ) {
                Text(
                    text = "SAVE CONFIGURATION",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = ElectricCyan
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
