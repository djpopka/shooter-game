package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.ArenaMaps
import com.example.model.GameMode
import com.example.model.MatchSnapshot
import com.example.model.PickupKind
import com.example.model.WeaponType
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberCoral
import com.example.ui.theme.EmeraldVital
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun ArenaHudOverlay(
    snapshot: MatchSnapshot,
    selectedWeapon: WeaponType,
    autoFireEnabled: Boolean,
    onMoveStick: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    onJump: () -> Unit,
    onReload: () -> Unit,
    onSelectWeapon: (WeaponType) -> Unit,
    onPause: () -> Unit
) {
    val localPlayer = snapshot.players.firstOrNull { it.id == snapshot.localPlayerId }
    val nowMs = System.currentTimeMillis()
    val showHitMarker = (nowMs - snapshot.hitMarkerTimeMs) < 160L
    val isHeadshotHit = (nowMs - snapshot.headshotHitTimeMs) < 220L
    val showDmgArc = (nowMs - snapshot.damageIndicatorTimeMs) < 700L

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactPortrait = maxWidth < maxHeight

        // 1. Dual-Thumb Gesture Layer (Left half = Move Stick, Right half = Free Touch Look)
        Row(modifier = Modifier.fillMaxSize()) {
            MoveThumbstickZone(
                onMoveStick = onMoveStick,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            )
            LookTouchZone(
                onLookDelta = onLookDelta,
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
            )
        }

        // 2. Hurt Vignette Flash
        if (localPlayer != null && localPlayer.hurtFlashTimer > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, CrimsonAlert.copy(alpha = 0.34f))
                        )
                    )
            )
        }

        // 3. Center Reticle + Hit Marker + Directional Damage Arc
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val gap = 7f
                val arm = 12f
                val reticleColor = if (showHitMarker) {
                    if (isHeadshotHit) SolarAmber else CrimsonAlert
                } else {
                    Color.White.copy(alpha = 0.9f)
                }

                // Crosshair ticks
                drawLine(reticleColor, Offset(cx - gap - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(reticleColor, Offset(cx + gap, cy), Offset(cx + gap + arm, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(reticleColor, Offset(cx, cy - gap - arm), Offset(cx, cy - gap), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(reticleColor, Offset(cx, cy + gap), Offset(cx, cy + gap + arm), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawCircle(ElectricCyan, radius = 2.2f, center = Offset(cx, cy))

                if (showHitMarker) {
                    val d1 = 7f
                    val d2 = 17f
                    val hCol = if (isHeadshotHit) SolarAmber else CrimsonAlert
                    drawLine(hCol, Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), 3.2f, StrokeCap.Round)
                    drawLine(hCol, Offset(cx + d1, cy - d1), Offset(cx + d2, cy - d2), 3.2f, StrokeCap.Round)
                    drawLine(hCol, Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), 3.2f, StrokeCap.Round)
                    drawLine(hCol, Offset(cx + d1, cy + d1), Offset(cx + d2, cy + d2), 3.2f, StrokeCap.Round)
                }

                if (showDmgArc && snapshot.damageIndicatorAngleRad != null) {
                    val deg = Math.toDegrees(snapshot.damageIndicatorAngleRad.toDouble()).toFloat() - 90f
                    drawArc(
                        color = CrimsonAlert.copy(alpha = 0.85f),
                        startAngle = deg - 22f,
                        sweepAngle = 44f,
                        useCenter = false,
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // 4. Safe-Area Top & Bottom HUD Chrome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Top-Left: Tactical Minimap
            TacticalMinimap(
                snapshot = snapshot,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(if (isCompactPortrait) 92.dp else 108.dp)
            )

            // Top-Center: Match Timer & Scoreboard Pill
            ScoreTimerPill(
                snapshot = snapshot,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Top-Right: Pause + Kill Feed
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TacticalNavy.copy(alpha = 0.78f))
                        .testTag("hud_pause_button")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause Match", tint = TextPrimary)
                }

                snapshot.killFeed.takeLast(3).forEach { kf ->
                    Surface(
                        color = VoidObsidian.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (kf.killerTeam == 0) ElectricCyan.copy(alpha = 0.45f) else EmberCoral.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${kf.killerName} [${kf.weaponName}] ${if (kf.isHeadshot) "★" else "▸"} ${kf.victimName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Respawn Banner if dead
            if (localPlayer != null && !localPlayer.alive && !snapshot.matchEnded) {
                Surface(
                    color = VoidObsidian.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, CrimsonAlert),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = snapshot.lastKilledBy?.let { "ELIMINATED BY $it" } ?: "ELIMINATED",
                            style = MaterialTheme.typography.titleLarge,
                            color = CrimsonAlert
                        )
                        Text(
                            text = "Respawning in ${String.format(java.util.Locale.US, "%.1fs", localPlayer.respawnTimerSec)}...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Bottom-Center: Health, Shield & Weapon Ammo Bar
            if (localPlayer != null) {
                Column(
                    modifier = Modifier
                        .align(if (isCompactPortrait) Alignment.TopCenter else Alignment.BottomCenter)
                        .padding(top = if (isCompactPortrait) 54.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = VoidObsidian.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(modifier = Modifier.width(120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("HP ${localPlayer.hp}", style = MaterialTheme.typography.labelLarge, color = EmeraldVital)
                                    Text("SH ${localPlayer.shield}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                }
                                LinearProgressIndicator(
                                    progress = { (localPlayer.hp / 100f).coerceIn(0f, 1f) },
                                    color = if (localPlayer.hp > 30) EmeraldVital else CrimsonAlert,
                                    trackColor = TacticalNavy,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (localPlayer.reloading) "RELOAD" else "${localPlayer.ammo}/${localPlayer.weapon.magSize}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (localPlayer.reloading) SolarAmber else TextPrimary
                                )
                                Text(
                                    text = localPlayer.weapon.shortName + if (autoFireEnabled) " • AUTO" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }
                }
            }

            // Bottom-Right Action Controls: Weapon Switcher + Jump + Reload + Fire Button
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Weapon Selector Pills
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeaponType.entries.forEach { w ->
                        val active = w == selectedWeapon
                        Surface(
                            color = if (active) ElectricCyan else VoidObsidian.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) ElectricCyan else ElectricCyan.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .height(36.dp)
                                .clickable { onSelectWeapon(w) }
                                .testTag("hud_weapon_${w.shortName.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = w.shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) VoidObsidian else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Jump + Reload + Big Fire Trigger
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = TacticalNavy.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .size(54.dp)
                                .clickable { onReload() }
                                .testTag("hud_reload_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = ElectricCyan)
                            }
                        }

                        Surface(
                            color = TacticalNavy.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(1.5.dp, SolarAmber.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .size(54.dp)
                                .clickable { onJump() }
                                .testTag("hud_jump_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Jump", tint = SolarAmber)
                            }
                        }
                    }

                    // Dedicated Multi-Touch Fire Trigger Button
                    var firePressed by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(
                                if (firePressed) EmberCoral else EmberCoral.copy(alpha = 0.78f)
                            )
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    firePressed = true
                                    onFireChanged(true)
                                    do {
                                        val event = awaitPointerEvent()
                                    } while (event.changes.any { it.pressed })
                                    firePressed = false
                                    onFireChanged(false)
                                }
                            }
                            .testTag("hud_fire_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "FIRE",
                            style = MaterialTheme.typography.titleLarge,
                            color = VoidObsidian,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveThumbstickZone(
    onMoveStick: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var stickCenter by remember { mutableStateOf<Offset?>(null) }
    var knobPos by remember { mutableStateOf<Offset?>(null) }
    val maxRadiusPx = 110f

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val origin = down.position
                    stickCenter = origin
                    knobPos = origin

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null || !change.pressed) {
                            stickCenter = null
                            knobPos = null
                            onMoveStick(0f, 0f)
                            break
                        }
                        val dx = change.position.x - origin.x
                        val dy = change.position.y - origin.y
                        val dist = sqrt(dx * dx + dy * dy)
                        val clamped = min(dist, maxRadiusPx)
                        val nx = if (dist > 1f) (dx / dist) * (clamped / maxRadiusPx) else 0f
                        val ny = if (dist > 1f) -(dy / dist) * (clamped / maxRadiusPx) else 0f
                        knobPos = if (dist > 1f) {
                            Offset(origin.x + (dx / dist) * clamped, origin.y + (dy / dist) * clamped)
                        } else origin
                        onMoveStick(nx, ny)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val defaultCenter = Offset(size.width * 0.36f, size.height - 135.dp.toPx().coerceAtMost(size.height * 0.35f))
            val c = stickCenter ?: defaultCenter
            val k = knobPos ?: c
            val active = stickCenter != null

            drawCircle(
                color = VoidObsidian.copy(alpha = if (active) 0.55f else 0.32f),
                radius = maxRadiusPx,
                center = c
            )
            drawCircle(
                color = ElectricCyan.copy(alpha = if (active) 0.75f else 0.35f),
                radius = maxRadiusPx,
                center = c,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = ElectricCyan.copy(alpha = if (active) 0.9f else 0.5f),
                radius = 38f,
                center = k
            )
        }
    }
}

@Composable
private fun LookTouchZone(
    onLookDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val pointerId = down.id
                var prevPos = down.position
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId }
                    if (change == null || !change.pressed) break
                    val dx = change.position.x - prevPos.x
                    val dy = change.position.y - prevPos.y
                    prevPos = change.position
                    if (dx != 0f || dy != 0f) {
                        onLookDelta(dx, dy)
                    }
                }
            }
        }
    )
}

@Composable
private fun ScoreTimerPill(snapshot: MatchSnapshot, modifier: Modifier = Modifier) {
    val mins = snapshot.timeRemainingSec / 60
    val secs = snapshot.timeRemainingSec % 60
    val timeText = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)

    val scoreText = if (snapshot.gameMode == GameMode.TEAM_DEATHMATCH) {
        val blue = snapshot.players.filter { it.team == 0 }.sumOf { it.kills }
        val red = snapshot.players.filter { it.team == 1 }.sumOf { it.kills }
        "CYAN $blue : $red EMBER"
    } else {
        val me = snapshot.players.firstOrNull { it.id == snapshot.localPlayerId }
        val top = snapshot.players.maxOfOrNull { it.kills } ?: 0
        "YOU ${me?.kills ?: 0} • TOP $top/${snapshot.gameMode.scoreLimit}"
    }

    Surface(
        color = VoidObsidian.copy(alpha = 0.8f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(timeText, style = MaterialTheme.typography.labelLarge, color = SolarAmber)
            Text("•", color = TextSecondary)
            Text(scoreText, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
    }
}

@Composable
private fun TacticalMinimap(snapshot: MatchSnapshot, modifier: Modifier = Modifier) {
    val layout = remember(snapshot.mapId) { ArenaMaps.getLayout(snapshot.mapId) }
    Surface(
        color = VoidObsidian.copy(alpha = 0.78f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val extent = layout.halfExtent * 2f
            val scale = min(size.width, size.height) / extent
            val cx = size.width / 2f
            val cy = size.height / 2f

            fun mapX(wx: Float) = cx + wx * scale
            fun mapY(wz: Float) = cy + wz * scale

            // Obstacles
            layout.obstacles.forEach { obs ->
                val left = mapX(obs.x - obs.halfW)
                val top = mapY(obs.z - obs.halfD)
                val w = obs.halfW * 2f * scale
                val h = obs.halfD * 2f * scale
                drawRect(
                    color = ElectricCyan.copy(alpha = 0.28f),
                    topLeft = Offset(left, top),
                    size = Size(w, h)
                )
            }

            // Pickups
            snapshot.pickups.forEach { pk ->
                if (!pk.active) return@forEach
                drawCircle(
                    color = if (pk.kind == PickupKind.MEDKIT) EmeraldVital else ElectricCyan,
                    radius = 3.2f,
                    center = Offset(mapX(pk.x), mapY(pk.z))
                )
            }

            // Players
            val me = snapshot.players.firstOrNull { it.id == snapshot.localPlayerId }
            snapshot.players.forEach { p ->
                if (!p.alive) return@forEach
                val px = mapX(p.x)
                val py = mapY(p.z)
                if (p.id == snapshot.localPlayerId) {
                    // Heading triangle
                    val dirX = sin(p.yaw)
                    val dirY = -cos(p.yaw)
                    val perpX = cos(p.yaw)
                    val perpY = sin(p.yaw)
                    val tip = Offset(px + dirX * 9f, py + dirY * 9f)
                    val left = Offset(px - dirX * 5f - perpX * 5f, py - dirY * 5f - perpY * 5f)
                    val right = Offset(px - dirX * 5f + perpX * 5f, py - dirY * 5f + perpY * 5f)
                    val path = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(left.x, left.y)
                        lineTo(right.x, right.y)
                        close()
                    }
                    drawPath(path, color = Color.White)
                } else {
                    val isFriendly = snapshot.gameMode == GameMode.TEAM_DEATHMATCH && me != null && p.team == me.team
                    drawCircle(
                        color = if (isFriendly) ElectricCyan else EmberCoral,
                        radius = 4.5f,
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}
