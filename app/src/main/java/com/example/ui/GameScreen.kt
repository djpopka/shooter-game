package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.model.ConnectionRole
import com.example.model.MatchSnapshot
import com.example.model.WeaponType
import com.example.render.ArenaGlRenderer
import com.example.render.ArenaGlSurfaceView

@Composable
fun GameScreen(
    renderer: ArenaGlRenderer,
    snapshot: MatchSnapshot,
    selectedWeapon: WeaponType,
    autoFireEnabled: Boolean,
    connectionRole: ConnectionRole,
    onMoveStick: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    onJump: () -> Unit,
    onReload: () -> Unit,
    onSelectWeapon: (WeaponType) -> Unit,
    onOpenSettings: () -> Unit,
    onPlayAgain: () -> Unit,
    onLeaveMatch: () -> Unit
) {
    var paused by remember { mutableStateOf(false) }

    BackHandler {
        if (snapshot.matchEnded) {
            onLeaveMatch()
        } else {
            paused = !paused
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ArenaGlSurfaceView(
            renderer = renderer,
            modifier = Modifier.fillMaxSize()
        )

        if (!snapshot.matchEnded && !paused) {
            ArenaHudOverlay(
                snapshot = snapshot,
                selectedWeapon = selectedWeapon,
                autoFireEnabled = autoFireEnabled,
                onMoveStick = onMoveStick,
                onLookDelta = onLookDelta,
                onFireChanged = onFireChanged,
                onJump = onJump,
                onReload = onReload,
                onSelectWeapon = onSelectWeapon,
                onPause = {
                    onFireChanged(false)
                    onMoveStick(0f, 0f)
                    paused = true
                }
            )
        }

        if (paused && !snapshot.matchEnded) {
            PauseMatchOverlay(
                onResume = { paused = false },
                onOpenSettings = onOpenSettings,
                onLeaveMatch = {
                    paused = false
                    onLeaveMatch()
                }
            )
        }

        if (snapshot.matchEnded) {
            MatchSummaryOverlay(
                snapshot = snapshot,
                connectionRole = connectionRole,
                onPlayAgain = onPlayAgain,
                onReturnToLobby = onLeaveMatch
            )
        }
    }
}
