package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppScreen
import com.example.ui.GameScreen
import com.example.ui.HostLobbyScreen
import com.example.ui.JoinLobbyScreen
import com.example.ui.LobbyScreen
import com.example.ui.MainViewModel
import com.example.ui.SettingsSheet
import com.example.ui.theme.VectorStrikeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            VectorStrikeTheme {
                val screen by viewModel.screen.collectAsStateWithLifecycle()
                val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                val selectedMap by viewModel.selectedMap.collectAsStateWithLifecycle()
                val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
                val selectedWeapon by viewModel.selectedWeapon.collectAsStateWithLifecycle()
                val fillWithBots by viewModel.fillWithBots.collectAsStateWithLifecycle()
                val lanLobby by viewModel.lanLobbyState.collectAsStateWithLifecycle()
                val snapshot by viewModel.matchSnapshot.collectAsStateWithLifecycle()
                val role by viewModel.connectionRole.collectAsStateWithLifecycle()

                var showSettings by remember { mutableStateOf(false) }

                when (screen) {
                    AppScreen.LOBBY -> {
                        LobbyScreen(
                            preferences = preferences,
                            selectedMap = selectedMap,
                            selectedMode = selectedMode,
                            selectedWeapon = selectedWeapon,
                            onSelectMap = viewModel::selectMap,
                            onSelectMode = viewModel::selectMode,
                            onSelectWeapon = viewModel::selectWeapon,
                            onPlaySolo = viewModel::startSoloMatch,
                            onHostLan = viewModel::openHostLobby,
                            onJoinLan = viewModel::openJoinLobby,
                            onOpenSettings = { showSettings = true }
                        )
                    }

                    AppScreen.HOST_LOBBY -> {
                        HostLobbyScreen(
                            lobbyState = lanLobby,
                            selectedMap = selectedMap,
                            selectedMode = selectedMode,
                            fillWithBots = fillWithBots,
                            onSelectMap = viewModel::selectMap,
                            onSelectMode = viewModel::selectMode,
                            onToggleFillBots = viewModel::setFillWithBots,
                            onLaunchMatch = viewModel::launchHostedLanMatch,
                            onBack = viewModel::leaveToLobby
                        )
                    }

                    AppScreen.JOIN_LOBBY -> {
                        JoinLobbyScreen(
                            lobbyState = lanLobby,
                            onRefreshScan = viewModel::refreshLanDiscovery,
                            onConnectDirect = viewModel::joinLanHost,
                            onBack = viewModel::leaveToLobby
                        )
                    }

                    AppScreen.IN_MATCH -> {
                        GameScreen(
                            renderer = viewModel.glRenderer,
                            snapshot = snapshot,
                            selectedWeapon = selectedWeapon,
                            autoFireEnabled = preferences.autoFire,
                            connectionRole = role,
                            onMoveStick = viewModel::onMoveStick,
                            onLookDelta = viewModel::onLookDelta,
                            onFireChanged = viewModel::onFireChanged,
                            onJump = viewModel::onJump,
                            onReload = viewModel::onReload,
                            onSelectWeapon = viewModel::selectWeapon,
                            onOpenSettings = { showSettings = true },
                            onPlayAgain = viewModel::restartMatch,
                            onLeaveMatch = viewModel::leaveToLobby
                        )
                    }
                }

                if (showSettings) {
                    SettingsSheet(
                        preferences = preferences,
                        onDismiss = { showSettings = false },
                        onSave = viewModel::updateSettings
                    )
                }
            }
        }
    }
}
