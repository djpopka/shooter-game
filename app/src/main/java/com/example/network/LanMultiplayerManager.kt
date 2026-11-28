package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.example.model.ArenaMapId
import com.example.model.ArenaPickup
import com.example.model.DiscoveredRoom
import com.example.model.GameMode
import com.example.model.ImpactBurst
import com.example.model.KillFeedEntry
import com.example.model.LobbyPeer
import com.example.model.MatchSnapshot
import com.example.model.PickupKind
import com.example.model.PlayerInput
import com.example.model.PlayerState
import com.example.model.ProjectileState
import com.example.model.WeaponType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

data class LanLobbyState(
    val hostIpAddress: String = "",
    val hostPort: Int = 37890,
    val mapId: ArenaMapId = ArenaMapId.NEON_GRID,
    val gameMode: GameMode = GameMode.FREE_FOR_ALL,
    val peers: List<LobbyPeer> = emptyList(),
    val discoveredRooms: List<DiscoveredRoom> = emptyList(),
    val matchStarted: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String? = null
)

class LanMultiplayerManager(private val context: Context) {

    companion object {
        private const val TAG = "LanMultiplayer"
        private const val SERVICE_TYPE = "_vectorstrike._tcp."
        const val DEFAULT_PORT = 37890
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _lobbyState = MutableStateFlow(LanLobbyState())
    val lobbyState: StateFlow<LanLobbyState> = _lobbyState.asStateFlow()

    private val _clientSnapshot = MutableStateFlow<MatchSnapshot?>(null)
    val clientSnapshot: StateFlow<MatchSnapshot?> = _clientSnapshot.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var clientSocket: Socket? = null
    private var clientWriter: BufferedWriter? = null
    private var clientReaderJob: Job? = null

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private data class ClientConn(
        val peerId: String,
        val socket: Socket,
        val writer: BufferedWriter,
        var name: String,
        var team: Int,
        var weapon: WeaponType
    )

    private val connectedClients = ConcurrentHashMap<String, ClientConn>()
    private val remoteInputs = ConcurrentHashMap<String, PlayerInput>()
    var onPeerListChanged: ((List<LobbyPeer>) -> Unit)? = null
    var onPeerJoinedMidMatch: ((LobbyPeer, WeaponType) -> Unit)? = null
    var onPeerLeftMidMatch: ((String) -> Unit)? = null

    var localPeerId: String = "host"
        private set

    fun startHost(hostName: String, mapId: ArenaMapId, gameMode: GameMode) {
        stopAll()
        localPeerId = "host"
        val ip = getLocalIpv4Address()

        scope.launch {
            try {
                val ss = ServerSocket(0)
                serverSocket = ss
                val port = ss.localPort
                val hostPeer = LobbyPeer(id = "host", name = hostName, team = 0, isHost = true)
                _lobbyState.value = LanLobbyState(
                    hostIpAddress = ip,
                    hostPort = port,
                    mapId = mapId,
                    gameMode = gameMode,
                    peers = listOf(hostPeer),
                    statusMessage = "Hosting on $ip:$port"
                )
                registerNsdService(hostName, port, mapId)

                acceptJob = scope.launch {
                    while (!ss.isClosed) {
                        val sock = try {
                            ss.accept()
                        } catch (_: Exception) {
                            break
                        }
                        sock.tcpNoDelay = true
                        handleIncomingClient(sock)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Host start failed", e)
                _lobbyState.value = _lobbyState.value.copy(
                    errorMessage = "Could not open LAN server: ${e.message}"
                )
            }
        }
    }

    fun updateHostConfig(mapId: ArenaMapId, gameMode: GameMode, started: Boolean) {
        _lobbyState.value = _lobbyState.value.copy(
            mapId = mapId,
            gameMode = gameMode,
            matchStarted = started
        )
        broadcastLobbyState()
    }

    private fun handleIncomingClient(sock: Socket) {
        scope.launch {
            val tempId = "p_${System.currentTimeMillis() % 100000}_${connectedClients.size + 1}"
            try {
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream()))

                var conn: ClientConn? = null
                while (!sock.isClosed) {
                    val line = reader.readLine() ?: break
                    val parts = line.split('|')
                    when (parts.firstOrNull()) {
                        "HELLO" -> {
                            val name = parts.getOrNull(2)?.take(12)?.ifBlank { "PLAYER" } ?: "PLAYER"
                            val weaponOrd = parts.getOrNull(3)?.toIntOrNull() ?: 0
                            val weapon = WeaponType.entries.getOrElse(weaponOrd) { WeaponType.PULSE_RIFLE }
                            val team = (connectedClients.size + 1) % 2
                            val c = ClientConn(tempId, sock, writer, name, team, weapon)
                            conn = c
                            connectedClients[tempId] = c
                            sendLine(writer, "WELCOME|$tempId")
                            refreshHostPeers()
                            broadcastLobbyState()
                            if (_lobbyState.value.matchStarted) {
                                onPeerJoinedMidMatch?.invoke(
                                    LobbyPeer(tempId, name, team, isHost = false),
                                    weapon
                                )
                            }
                        }
                        "INPUT" -> {
                            val id = conn?.peerId ?: continue
                            if (parts.size >= 9) {
                                val input = PlayerInput(
                                    moveX = parts[1].toFloatOrNull() ?: 0f,
                                    moveY = parts[2].toFloatOrNull() ?: 0f,
                                    yaw = parts[3].toFloatOrNull() ?: 0f,
                                    pitch = parts[4].toFloatOrNull() ?: 0f,
                                    firing = parts[5] == "1",
                                    jumpRequested = parts[6] == "1",
                                    reloadRequested = parts[7] == "1",
                                    weapon = WeaponType.entries.getOrElse(parts[8].toIntOrNull() ?: 0) { WeaponType.PULSE_RIFLE }
                                )
                                remoteInputs[id] = input
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Client disconnected
            } finally {
                connectedClients.remove(tempId)
                remoteInputs.remove(tempId)
                runCatching { sock.close() }
                refreshHostPeers()
                broadcastLobbyState()
                onPeerLeftMidMatch?.invoke(tempId)
            }
        }
    }

    private fun refreshHostPeers() {
        val hostPeer = _lobbyState.value.peers.firstOrNull { it.isHost }
            ?: LobbyPeer("host", "HOST", 0, isHost = true)
        val remotePeers = connectedClients.values.map {
            LobbyPeer(it.peerId, it.name, it.team, isHost = false)
        }
        val all = listOf(hostPeer) + remotePeers
        _lobbyState.value = _lobbyState.value.copy(peers = all)
        onPeerListChanged?.invoke(all)
    }

    fun getRemoteInputs(): Map<String, PlayerInput> = remoteInputs

    fun broadcastLobbyState() {
        val st = _lobbyState.value
        val peersStr = st.peers.joinToString(";") { "${it.id},${cleanField(it.name)},${it.team},${if (it.isHost) 1 else 0}" }
        val msg = "LOBBY|${st.mapId.ordinal}|${st.gameMode.ordinal}|${if (st.matchStarted) 1 else 0}|$peersStr"
        broadcastLine(msg)
    }

    fun broadcastSnapshot(snap: MatchSnapshot) {
        if (connectedClients.isEmpty()) return
        val msg = encodeSnapshot(snap)
        broadcastLine(msg)
    }

    private fun broadcastLine(line: String) {
        if (connectedClients.isEmpty()) return
        scope.launch {
            for (client in connectedClients.values) {
                if (!sendLine(client.writer, line)) {
                    runCatching { client.socket.close() }
                }
            }
        }
    }

    private fun sendLine(writer: BufferedWriter, line: String): Boolean {
        return try {
            synchronized(writer) {
                writer.write(line)
                writer.newLine()
                writer.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun startDiscovery() {
        stopDiscoveryOnly()
        _lobbyState.value = _lobbyState.value.copy(
            discoveredRooms = emptyList(),
            statusMessage = "Scanning local Wi-Fi for matches...",
            errorMessage = null
        )

        acquireMulticastLock()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE) return
                nsdManager?.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostAddr = serviceInfo.host?.hostAddress ?: return
                        val rawName = serviceInfo.serviceName
                        val parts = rawName.split("__")
                        val roomTitle = parts.getOrNull(1)?.replace("_", " ") ?: rawName
                        val mapLabel = parts.getOrNull(2)?.replace("_", " ") ?: "Arena"
                        val room = DiscoveredRoom(
                            serviceName = rawName,
                            roomTitle = roomTitle,
                            hostAddress = hostAddr,
                            port = serviceInfo.port,
                            mapName = mapLabel
                        )
                        val current = _lobbyState.value.discoveredRooms.filterNot {
                            it.hostAddress == room.hostAddress && it.port == room.port
                        }
                        _lobbyState.value = _lobbyState.value.copy(
                            discoveredRooms = current + room,
                            statusMessage = "Found ${current.size + 1} local match(es)"
                        )
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                val updated = _lobbyState.value.discoveredRooms.filterNot { it.serviceName == service.serviceName }
                _lobbyState.value = _lobbyState.value.copy(discoveredRooms = updated)
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _lobbyState.value = _lobbyState.value.copy(
                    statusMessage = "Auto-scan unavailable; use Direct IP below"
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching {
            nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun connectToHost(host: String, port: Int, playerName: String, weapon: WeaponType) {
        stopClientOnly()
        _lobbyState.value = _lobbyState.value.copy(
            statusMessage = "Connecting to $host:$port...",
            errorMessage = null
        )

        clientReaderJob = scope.launch {
            try {
                val sock = Socket()
                sock.connect(InetSocketAddress(host.trim(), port), 4500)
                sock.tcpNoDelay = true
                clientSocket = sock
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream()))
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                clientWriter = writer

                sendLine(writer, "HELLO|client|${cleanField(playerName)}|${weapon.ordinal}")
                _lobbyState.value = _lobbyState.value.copy(
                    hostIpAddress = host,
                    hostPort = port,
                    statusMessage = "Connected to host!"
                )

                while (!sock.isClosed) {
                    val line = reader.readLine() ?: break
                    handleServerMessage(line)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Client connection failed", e)
                _lobbyState.value = _lobbyState.value.copy(
                    errorMessage = "Connection failed (${e.message ?: "unreachable"})"
                )
            }
        }
    }

    fun sendClientInput(input: PlayerInput) {
        val writer = clientWriter ?: return
        val line = "INPUT|${fmt(input.moveX)}|${fmt(input.moveY)}|${fmt(input.yaw)}|${fmt(input.pitch)}|" +
            "${if (input.firing) 1 else 0}|${if (input.jumpRequested) 1 else 0}|" +
            "${if (input.reloadRequested) 1 else 0}|${input.weapon.ordinal}"
        scope.launch {
            sendLine(writer, line)
        }
    }

    private fun handleServerMessage(line: String) {
        val parts = line.split('|')
        when (parts.firstOrNull()) {
            "WELCOME" -> {
                localPeerId = parts.getOrNull(1) ?: "client"
            }
            "LOBBY" -> {
                val mapId = ArenaMapId.entries.getOrElse(parts.getOrNull(1)?.toIntOrNull() ?: 0) { ArenaMapId.NEON_GRID }
                val mode = GameMode.entries.getOrElse(parts.getOrNull(2)?.toIntOrNull() ?: 0) { GameMode.FREE_FOR_ALL }
                val started = parts.getOrNull(3) == "1"
                val peersRaw = parts.getOrNull(4).orEmpty()
                val peers = if (peersRaw.isBlank()) emptyList() else peersRaw.split(';').mapNotNull { entry ->
                    val f = entry.split(',')
                    if (f.size >= 4) LobbyPeer(f[0], f[1], f[2].toIntOrNull() ?: 0, f[3] == "1") else null
                }
                _lobbyState.value = _lobbyState.value.copy(
                    mapId = mapId,
                    gameMode = mode,
                    matchStarted = started,
                    peers = peers
                )
            }
            "STATE" -> {
                decodeSnapshot(line)?.let { _clientSnapshot.value = it }
            }
        }
    }

    private fun encodeSnapshot(snap: MatchSnapshot): String {
        val sb = StringBuilder(768)
        sb.append("STATE|")
            .append(snap.mapId.ordinal).append('|')
            .append(snap.gameMode.ordinal).append('|')
            .append(snap.timeRemainingSec).append('|')
            .append(if (snap.matchEnded) 1 else 0).append('|')
            .append(cleanField(snap.winnerText)).append('|')

        // Players
        snap.players.joinTo(sb, ";") { p ->
            "${p.id},${cleanField(p.name)},${p.team},${if (p.isBot) 1 else 0}," +
                "${fmt(p.x)},${fmt(p.y)},${fmt(p.z)},${fmt(p.yaw)},${fmt(p.pitch)}," +
                "${p.hp},${p.shield},${if (p.alive) 1 else 0},${fmt(p.respawnTimerSec)}," +
                "${p.kills},${p.deaths},${p.weapon.ordinal},${p.ammo}," +
                "${if (p.reloading) 1 else 0},${if (p.muzzleFlashTimer > 0f) 1 else 0},${if (p.hurtFlashTimer > 0f) 1 else 0}"
        }
        sb.append('|')

        // Projectiles
        snap.projectiles.joinTo(sb, ";") { pr ->
            "${pr.id},${pr.team},${pr.weapon.ordinal},${fmt(pr.x)},${fmt(pr.y)},${fmt(pr.z)},${fmt(pr.dx)},${fmt(pr.dy)},${fmt(pr.dz)}"
        }
        sb.append('|')

        // Pickups
        snap.pickups.joinTo(sb, ";") { pk ->
            "${pk.id},${fmt(pk.x)},${fmt(pk.z)},${pk.kind.ordinal},${if (pk.active) 1 else 0}"
        }
        sb.append('|')

        // Impacts
        snap.impacts.joinTo(sb, ";") { im ->
            "${im.id},${fmt(im.x)},${fmt(im.y)},${fmt(im.z)},${im.colorType},${fmt(im.ageSec)}"
        }
        sb.append('|')

        // KillFeed
        snap.killFeed.joinTo(sb, ";") { kf ->
            "${kf.id},${cleanField(kf.killerName)},${cleanField(kf.victimName)},${cleanField(kf.weaponName)},${kf.killerTeam},${if (kf.isHeadshot) 1 else 0}"
        }
        return sb.toString()
    }

    private fun decodeSnapshot(line: String): MatchSnapshot? {
        val parts = line.split('|')
        if (parts.size < 11) return null
        val mapId = ArenaMapId.entries.getOrElse(parts[1].toIntOrNull() ?: 0) { ArenaMapId.NEON_GRID }
        val mode = GameMode.entries.getOrElse(parts[2].toIntOrNull() ?: 0) { GameMode.FREE_FOR_ALL }
        val timeRem = parts[3].toIntOrNull() ?: 0
        val ended = parts[4] == "1"
        val winner = parts[5]

        val players = if (parts[6].isBlank()) emptyList() else parts[6].split(';').mapNotNull { row ->
            val f = row.split(',')
            if (f.size < 20) return@mapNotNull null
            PlayerState(
                id = f[0],
                name = f[1],
                team = f[2].toIntOrNull() ?: 0,
                isBot = f[3] == "1",
                x = f[4].toFloatOrNull() ?: 0f,
                y = f[5].toFloatOrNull() ?: 0f,
                z = f[6].toFloatOrNull() ?: 0f,
                yaw = f[7].toFloatOrNull() ?: 0f,
                pitch = f[8].toFloatOrNull() ?: 0f,
                hp = f[9].toIntOrNull() ?: 100,
                shield = f[10].toIntOrNull() ?: 0,
                alive = f[11] == "1",
                respawnTimerSec = f[12].toFloatOrNull() ?: 0f,
                kills = f[13].toIntOrNull() ?: 0,
                deaths = f[14].toIntOrNull() ?: 0,
                weapon = WeaponType.entries.getOrElse(f[15].toIntOrNull() ?: 0) { WeaponType.PULSE_RIFLE },
                ammo = f[16].toIntOrNull() ?: 0,
                reloading = f[17] == "1",
                muzzleFlashTimer = if (f[18] == "1") 0.08f else 0f,
                hurtFlashTimer = if (f[19] == "1") 0.15f else 0f
            )
        }

        val projectiles = if (parts[7].isBlank()) emptyList() else parts[7].split(';').mapNotNull { row ->
            val f = row.split(',')
            if (f.size < 9) return@mapNotNull null
            val weapon = WeaponType.entries.getOrElse(f[2].toIntOrNull() ?: 0) { WeaponType.PULSE_RIFLE }
            ProjectileState(
                id = f[0].toIntOrNull() ?: 0,
                ownerId = "",
                team = f[1].toIntOrNull() ?: 0,
                weapon = weapon,
                x = f[3].toFloatOrNull() ?: 0f,
                y = f[4].toFloatOrNull() ?: 0f,
                z = f[5].toFloatOrNull() ?: 0f,
                dx = f[6].toFloatOrNull() ?: 0f,
                dy = f[7].toFloatOrNull() ?: 0f,
                dz = f[8].toFloatOrNull() ?: 0f,
                speed = weapon.projectileSpeed,
                damage = weapon.damage,
                remainingDist = weapon.range
            )
        }

        val pickups = if (parts[8].isBlank()) emptyList() else parts[8].split(';').mapNotNull { row ->
            val f = row.split(',')
            if (f.size < 5) return@mapNotNull null
            ArenaPickup(
                id = f[0].toIntOrNull() ?: 0,
                x = f[1].toFloatOrNull() ?: 0f,
                z = f[2].toFloatOrNull() ?: 0f,
                kind = PickupKind.entries.getOrElse(f[3].toIntOrNull() ?: 0) { PickupKind.MEDKIT },
                active = f[4] == "1"
            )
        }

        val impacts = if (parts[9].isBlank()) emptyList() else parts[9].split(';').mapNotNull { row ->
            val f = row.split(',')
            if (f.size < 6) return@mapNotNull null
            ImpactBurst(
                id = f[0].toIntOrNull() ?: 0,
                x = f[1].toFloatOrNull() ?: 0f,
                y = f[2].toFloatOrNull() ?: 0f,
                z = f[3].toFloatOrNull() ?: 0f,
                colorType = f[4].toIntOrNull() ?: 0,
                ageSec = f[5].toFloatOrNull() ?: 0f
            )
        }

        val feed = if (parts[10].isBlank()) emptyList() else parts[10].split(';').mapNotNull { row ->
            val f = row.split(',')
            if (f.size < 6) return@mapNotNull null
            KillFeedEntry(
                id = f[0].toLongOrNull() ?: 0L,
                killerName = f[1],
                victimName = f[2],
                weaponName = f[3],
                killerTeam = f[4].toIntOrNull() ?: 0,
                isHeadshot = f[5] == "1",
                timestampMs = System.currentTimeMillis()
            )
        }

        return MatchSnapshot(
            mapId = mapId,
            gameMode = mode,
            localPlayerId = localPeerId,
            players = players,
            projectiles = projectiles,
            pickups = pickups,
            impacts = impacts,
            killFeed = feed,
            timeRemainingSec = timeRem,
            matchEnded = ended,
            winnerText = winner
        )
    }

    private fun registerNsdService(hostName: String, port: Int, mapId: ArenaMapId) {
        acquireMulticastLock()
        val safeHost = hostName.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "ARENA" }
        val safeMap = mapId.displayName.replace(" ", "_")
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "VS__${safeHost}__${safeMap}"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching {
            nsdManager?.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("VectorStrikeNsdLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun stopDiscoveryOnly() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    private fun stopClientOnly() {
        clientReaderJob?.cancel()
        clientReaderJob = null
        runCatching { clientSocket?.close() }
        clientSocket = null
        clientWriter = null
        _clientSnapshot.value = null
    }

    fun stopAll() {
        stopDiscoveryOnly()
        stopClientOnly()
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        connectedClients.values.forEach { runCatching { it.socket.close() } }
        connectedClients.clear()
        remoteInputs.clear()
        runCatching { multicastLock?.release() }
        multicastLock = null
        _lobbyState.value = LanLobbyState()
    }

    private fun getLocalIpv4Address(): String {
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: continue
                    }
                }
            }
        }
        return "127.0.0.1"
    }

    private fun cleanField(s: String): String =
        s.replace("|", "").replace(";", "").replace(",", "").trim()

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)
}
