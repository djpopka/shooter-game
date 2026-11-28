package com.example.ui

import android.app.Application
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.engine.GameSimulation
import com.example.engine.SimulationEventsListener
import com.example.engine.SoundEffects
import com.example.model.ArenaMapId
import com.example.model.ConnectionRole
import com.example.model.GameMode
import com.example.model.MatchSnapshot
import com.example.model.PlayerInput
import com.example.model.PlayerPreferences
import com.example.model.WeaponType
import com.example.network.LanLobbyState
import com.example.network.LanMultiplayerManager
import com.example.render.ArenaGlRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

enum class AppScreen {
    LOBBY,
    HOST_LOBBY,
    JOIN_LOBBY,
    IN_MATCH
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    val preferences: StateFlow<PlayerPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PlayerPreferences()
    )

    private val lanManager = LanMultiplayerManager(application)
    val lanLobbyState: StateFlow<LanLobbyState> = lanManager.lobbyState

    val soundEffects = SoundEffects()
    val glRenderer = ArenaGlRenderer()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (application.getSystemService(Application.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        application.getSystemService(Application.VIBRATOR_SERVICE) as? Vibrator
    }

    private val _screen = MutableStateFlow(AppScreen.LOBBY)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _selectedMap = MutableStateFlow(ArenaMapId.NEON_GRID)
    val selectedMap: StateFlow<ArenaMapId> = _selectedMap.asStateFlow()

    private val _selectedMode = MutableStateFlow(GameMode.FREE_FOR_ALL)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _selectedWeapon = MutableStateFlow(WeaponType.PULSE_RIFLE)
    val selectedWeapon: StateFlow<WeaponType> = _selectedWeapon.asStateFlow()

    private val _fillWithBots = MutableStateFlow(true)
    val fillWithBots: StateFlow<Boolean> = _fillWithBots.asStateFlow()

    private val _connectionRole = MutableStateFlow(ConnectionRole.NONE)
    val connectionRole: StateFlow<ConnectionRole> = _connectionRole.asStateFlow()

    private val _matchSnapshot = MutableStateFlow(MatchSnapshot())
    val matchSnapshot: StateFlow<MatchSnapshot> = _matchSnapshot.asStateFlow()

    // High-frequency local input state (updated directly by touch controls)
    @Volatile private var inputMoveX = 0f
    @Volatile private var inputMoveY = 0f
    @Volatile private var inputYaw = 0f
    @Volatile private var inputPitch = 0f
    @Volatile private var inputFiring = false
    @Volatile private var inputJumpQueued = false
    @Volatile private var inputReloadQueued = false
    @Volatile private var walkPhase = 0f

    private var simulation: GameSimulation? = null
    private var loopJob: Job? = null
    private var clientObserverJob: Job? = null
    private var matchResultRecorded = false

    private val botNames = listOf("VEX", "KIRA", "DRIFT", "NOVA", "TITAN", "ECHO")

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                soundEffects.enabled = prefs.soundEnabled
            }
        }
        viewModelScope.launch {
            lanLobbyState.collect { lobby ->
                if (_connectionRole.value == ConnectionRole.LAN_CLIENT &&
                    lobby.matchStarted &&
                    _screen.value == AppScreen.JOIN_LOBBY
                ) {
                    enterClientMatch()
                }
            }
        }
    }

    fun selectMap(mapId: ArenaMapId) {
        _selectedMap.value = mapId
        if (_connectionRole.value == ConnectionRole.LAN_HOST) {
            lanManager.updateHostConfig(mapId, _selectedMode.value, started = false)
        }
    }

    fun selectMode(mode: GameMode) {
        _selectedMode.value = mode
        if (_connectionRole.value == ConnectionRole.LAN_HOST) {
            lanManager.updateHostConfig(_selectedMap.value, mode, started = false)
        }
    }

    fun selectWeapon(weapon: WeaponType) {
        _selectedWeapon.value = weapon
        glRenderer.localWeaponOverride = weapon
    }

    fun setFillWithBots(fill: Boolean) {
        _fillWithBots.value = fill
    }

    fun updateSettings(
        callsign: String,
        sensitivity: Float,
        autoFire: Boolean,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.updateSettings(callsign, sensitivity, autoFire, soundEnabled, hapticsEnabled)
        }
    }

    fun startSoloMatch() {
        stopMatchInternal()
        _connectionRole.value = ConnectionRole.SOLO
        startHostSimulation(includeRemoteLanPeers = false, forceBots = true)
        _screen.value = AppScreen.IN_MATCH
    }

    fun openHostLobby() {
        stopMatchInternal()
        _connectionRole.value = ConnectionRole.LAN_HOST
        lanManager.startHost(
            hostName = preferences.value.callsign,
            mapId = _selectedMap.value,
            gameMode = _selectedMode.value
        )
        _screen.value = AppScreen.HOST_LOBBY
    }

    fun launchHostedLanMatch() {
        _connectionRole.value = ConnectionRole.LAN_HOST
        lanManager.updateHostConfig(_selectedMap.value, _selectedMode.value, started = true)
        startHostSimulation(includeRemoteLanPeers = true, forceBots = _fillWithBots.value)
        _screen.value = AppScreen.IN_MATCH
    }

    fun openJoinLobby() {
        stopMatchInternal()
        _connectionRole.value = ConnectionRole.LAN_CLIENT
        lanManager.startDiscovery()
        _screen.value = AppScreen.JOIN_LOBBY
    }

    fun refreshLanDiscovery() {
        lanManager.startDiscovery()
    }

    fun joinLanHost(hostIp: String, port: Int) {
        _connectionRole.value = ConnectionRole.LAN_CLIENT
        lanManager.connectToHost(
            host = hostIp,
            port = port,
            playerName = preferences.value.callsign,
            weapon = _selectedWeapon.value
        )
    }

    fun leaveToLobby() {
        stopMatchInternal()
        lanManager.stopAll()
        _connectionRole.value = ConnectionRole.NONE
        _screen.value = AppScreen.LOBBY
    }

    fun restartMatch() {
        when (_connectionRole.value) {
            ConnectionRole.SOLO -> startSoloMatch()
            ConnectionRole.LAN_HOST -> launchHostedLanMatch()
            ConnectionRole.LAN_CLIENT -> {
                // Wait for host restart or stay synced
            }
            ConnectionRole.NONE -> leaveToLobby()
        }
    }

    private fun startHostSimulation(includeRemoteLanPeers: Boolean, forceBots: Boolean) {
        loopJob?.cancel()
        matchResultRecorded = false
        val mapId = _selectedMap.value
        val mode = _selectedMode.value
        val localId = if (includeRemoteLanPeers) "host" else "local"

        val sim = GameSimulation(
            mapId = mapId,
            gameMode = mode,
            localPlayerId = localId,
            listener = object : SimulationEventsListener {
                override fun onLocalShot(weapon: WeaponType) {
                    soundEffects.playShot(weapon)
                    triggerHaptic(18L)
                }

                override fun onLocalHit(headshot: Boolean) {
                    soundEffects.playHit(headshot)
                    triggerHaptic(if (headshot) 35L else 14L)
                }

                override fun onLocalElimination() {
                    soundEffects.playElimination()
                    triggerHaptic(45L)
                }

                override fun onLocalHurt(attackerAngleRad: Float) {
                    triggerHaptic(32L)
                }

                override fun onLocalPickup() {
                    soundEffects.playPickup()
                }
            }
        )

        sim.addPlayer(
            id = localId,
            name = preferences.value.callsign,
            team = 0,
            isBot = false,
            weapon = _selectedWeapon.value
        )

        if (includeRemoteLanPeers) {
            lanLobbyState.value.peers.filter { !it.isHost }.forEach { peer ->
                sim.addPlayer(peer.id, peer.name, peer.team, isBot = false, weapon = WeaponType.PULSE_RIFLE)
            }
            lanManager.onPeerJoinedMidMatch = { peer, weapon ->
                sim.addPlayer(peer.id, peer.name, peer.team, isBot = false, weapon = weapon)
            }
            lanManager.onPeerLeftMidMatch = { peerId ->
                sim.removePlayer(peerId)
            }
        }

        val currentCount = if (includeRemoteLanPeers) lanLobbyState.value.peers.size else 1
        if (forceBots || currentCount < 2) {
            val targetTotal = 4
            val botsNeeded = (targetTotal - currentCount).coerceAtLeast(if (forceBots && currentCount < 2) 3 else 0)
            for (i in 0 until botsNeeded) {
                val botTeam = if (mode == GameMode.TEAM_DEATHMATCH) {
                    // Balance teams
                    if ((currentCount + i) % 2 == 1) 1 else 0
                } else {
                    1
                }
                val botWeapon = WeaponType.entries[i % WeaponType.entries.size]
                sim.addPlayer(
                    id = "bot_$i",
                    name = botNames[i % botNames.size],
                    team = botTeam,
                    isBot = true,
                    weapon = botWeapon
                )
            }
        }

        simulation = sim
        val initialLocal = sim.getPlayer(localId)
        inputYaw = initialLocal?.yaw ?: 0f
        inputPitch = 0f
        inputMoveX = 0f
        inputMoveY = 0f
        inputFiring = false
        glRenderer.useLocalLookOverride = true
        glRenderer.localYawOverride = inputYaw
        glRenderer.localPitchOverride = inputPitch
        glRenderer.localWeaponOverride = _selectedWeapon.value

        loopJob = viewModelScope.launch(Dispatchers.Default) {
            var lastTimeMs = System.currentTimeMillis()
            var lastLanSendMs = 0L
            while (isActive) {
                val nowMs = System.currentTimeMillis()
                val dt = ((nowMs - lastTimeMs) / 1000f).coerceIn(0.004f, 0.05f)
                lastTimeMs = nowMs

                val autoFireTrigger = if (preferences.value.autoFire) {
                    sim.hasEnemyInCrosshair(localId, inputYaw, inputPitch)
                } else false

                val localInput = PlayerInput(
                    moveX = inputMoveX,
                    moveY = inputMoveY,
                    yaw = inputYaw,
                    pitch = inputPitch,
                    firing = inputFiring || autoFireTrigger,
                    jumpRequested = inputJumpQueued,
                    reloadRequested = inputReloadQueued,
                    weapon = _selectedWeapon.value
                )
                inputJumpQueued = false
                inputReloadQueued = false

                sim.setInput(localId, localInput)
                if (includeRemoteLanPeers) {
                    lanManager.getRemoteInputs().forEach { (pid, pin) ->
                        sim.setInput(pid, pin)
                    }
                }

                val snap = sim.step(dt, nowMs)
                val localPlayer = snap.players.firstOrNull { it.id == localId }
                if (localPlayer != null) {
                    val spd = sqrt(localPlayer.vx * localPlayer.vx + localPlayer.vz * localPlayer.vz)
                    walkPhase += spd * dt * 1.4f
                    glRenderer.localWalkPhase = walkPhase
                }

                glRenderer.snapshot = snap
                _matchSnapshot.value = snap

                if (includeRemoteLanPeers && nowMs - lastLanSendMs >= 40L) {
                    lastLanSendMs = nowMs
                    lanManager.broadcastSnapshot(snap)
                }

                if (snap.matchEnded && !matchResultRecorded) {
                    matchResultRecorded = true
                    recordCareerResult(snap, localId)
                }

                delay(16L)
            }
        }
    }

    private fun enterClientMatch() {
        loopJob?.cancel()
        clientObserverJob?.cancel()
        matchResultRecorded = false
        glRenderer.useLocalLookOverride = true
        glRenderer.localWeaponOverride = _selectedWeapon.value
        _screen.value = AppScreen.IN_MATCH

        // Observe snapshots from Host
        clientObserverJob = viewModelScope.launch {
            var prevHp = 100
            var prevKills = 0
            var prevAmmo = -1
            lanManager.clientSnapshot.collect { snap ->
                if (snap == null) return@collect
                glRenderer.snapshot = snap
                _matchSnapshot.value = snap

                val me = snap.players.firstOrNull { it.id == snap.localPlayerId }
                if (me != null) {
                    if (prevAmmo >= 0 && me.ammo < prevAmmo) {
                        soundEffects.playShot(me.weapon)
                    }
                    if (me.kills > prevKills) {
                        soundEffects.playElimination()
                        triggerHaptic(40L)
                    }
                    if (me.hp < prevHp) {
                        triggerHaptic(30L)
                    }
                    prevAmmo = me.ammo
                    prevKills = me.kills
                    prevHp = me.hp
                }

                if (snap.matchEnded && !matchResultRecorded) {
                    matchResultRecorded = true
                    recordCareerResult(snap, snap.localPlayerId)
                }
            }
        }

        // Send inputs to Host at ~30Hz
        loopJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val snap = _matchSnapshot.value
                val autoFireTrigger = if (preferences.value.autoFire) {
                    hasApproximateTargetInSight(snap)
                } else false

                lanManager.sendClientInput(
                    PlayerInput(
                        moveX = inputMoveX,
                        moveY = inputMoveY,
                        yaw = inputYaw,
                        pitch = inputPitch,
                        firing = inputFiring || autoFireTrigger,
                        jumpRequested = inputJumpQueued,
                        reloadRequested = inputReloadQueued,
                        weapon = _selectedWeapon.value
                    )
                )
                inputJumpQueued = false
                inputReloadQueued = false
                walkPhase += (sqrt(inputMoveX * inputMoveX + inputMoveY * inputMoveY) * 0.25f)
                glRenderer.localWalkPhase = walkPhase
                delay(33L)
            }
        }
    }

    private fun hasApproximateTargetInSight(snap: MatchSnapshot): Boolean {
        val me = snap.players.firstOrNull { it.id == snap.localPlayerId } ?: return false
        if (!me.alive) return false
        val fx = kotlin.math.sin(inputYaw)
        val fz = -kotlin.math.cos(inputYaw)
        for (other in snap.players) {
            if (other.id == me.id || !other.alive) continue
            if (snap.gameMode == GameMode.TEAM_DEATHMATCH && other.team == me.team) continue
            val dx = other.x - me.x
            val dz = other.z - me.z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            if (dist > _selectedWeapon.value.range) continue
            val dot = (dx / dist) * fx + (dz / dist) * fz
            if (dot > 0.985f) return true
        }
        return false
    }

    private fun recordCareerResult(snap: MatchSnapshot, localId: String) {
        val me = snap.players.firstOrNull { it.id == localId } ?: return
        val topKills = snap.players.maxOfOrNull { it.kills } ?: 0
        val won = if (snap.gameMode == GameMode.FREE_FOR_ALL) {
            me.kills >= topKills && me.kills > 0
        } else {
            val myTeamKills = snap.players.filter { it.team == me.team }.sumOf { it.kills }
            val otherTeamKills = snap.players.filter { it.team != me.team }.sumOf { it.kills }
            myTeamKills > otherTeamKills
        }
        viewModelScope.launch {
            prefsRepo.recordMatchResult(killsAdded = me.kills, won = won)
        }
    }

    // Touch Control Callbacks (zero-recomposition direct updates)
    fun onMoveStick(x: Float, y: Float) {
        inputMoveX = x.coerceIn(-1f, 1f)
        inputMoveY = y.coerceIn(-1f, 1f)
    }

    fun onLookDelta(dxPx: Float, dyPx: Float) {
        val sens = preferences.value.sensitivity * 0.0052f
        inputYaw += dxPx * sens
        inputPitch = (inputPitch - dyPx * sens).coerceIn(-1.15f, 1.15f)
        glRenderer.localYawOverride = inputYaw
        glRenderer.localPitchOverride = inputPitch
    }

    fun onFireChanged(firing: Boolean) {
        inputFiring = firing
    }

    fun onJump() {
        inputJumpQueued = true
    }

    fun onReload() {
        inputReloadQueued = true
    }

    private fun triggerHaptic(ms: Long) {
        if (!preferences.value.hapticsEnabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        }
    }

    private fun stopMatchInternal() {
        loopJob?.cancel()
        loopJob = null
        clientObserverJob?.cancel()
        clientObserverJob = null
        simulation = null
        lanManager.onPeerJoinedMidMatch = null
        lanManager.onPeerLeftMidMatch = null
    }

    override fun onCleared() {
        super.onCleared()
        stopMatchInternal()
        lanManager.stopAll()
    }
}
