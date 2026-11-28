package com.example.model

import androidx.compose.runtime.Immutable

enum class ArenaMapId(
    val displayName: String,
    val subtitle: String,
    val halfExtent: Float,
    val accentHex: Long
) {
    NEON_GRID(
        displayName = "Neon Grid",
        subtitle = "Open cyber-arena with sniper pillars & center core",
        halfExtent = 26f,
        accentHex = 0xFF00E5FF
    ),
    FOUNDRY_CORE(
        displayName = "Foundry Core",
        subtitle = "Tight industrial corridors & ember reactor cover",
        halfExtent = 24f,
        accentHex = 0xFFFF5E3A
    )
}

enum class GameMode(val displayName: String, val scoreLimit: Int, val durationSec: Int) {
    FREE_FOR_ALL("Free-For-All", scoreLimit = 15, durationSec = 180),
    TEAM_DEATHMATCH("Team Deathmatch", scoreLimit = 20, durationSec = 210)
}

enum class WeaponType(
    val displayName: String,
    val shortName: String,
    val damage: Int,
    val fireIntervalMs: Long,
    val magSize: Int,
    val reloadMs: Long,
    val projectileSpeed: Float,
    val pellets: Int,
    val spreadRad: Float,
    val range: Float
) {
    PULSE_RIFLE(
        displayName = "VX-9 Pulse Rifle",
        shortName = "PULSE",
        damage = 19,
        fireIntervalMs = 135L,
        magSize = 24,
        reloadMs = 1250L,
        projectileSpeed = 52f,
        pellets = 1,
        spreadRad = 0.018f,
        range = 65f
    ),
    SCATTERGUN(
        displayName = "K-12 Scattergun",
        shortName = "SCATTER",
        damage = 14,
        fireIntervalMs = 620L,
        magSize = 6,
        reloadMs = 1500L,
        projectileSpeed = 42f,
        pellets = 5,
        spreadRad = 0.085f,
        range = 28f
    ),
    RAIL_LANCE(
        displayName = "XR Rail Lance",
        shortName = "RAIL",
        damage = 62,
        fireIntervalMs = 950L,
        magSize = 4,
        reloadMs = 1650L,
        projectileSpeed = 140f,
        pellets = 1,
        spreadRad = 0.002f,
        range = 90f
    )
}

enum class ObstacleKind {
    PERIMETER_WALL,
    PILLAR,
    CRATE,
    CENTER_MONOLITH
}

@Immutable
data class ArenaObstacle(
    val x: Float,
    val y: Float,
    val z: Float,
    val halfW: Float,
    val halfH: Float,
    val halfD: Float,
    val kind: ObstacleKind
)

enum class PickupKind {
    MEDKIT,
    SHIELD
}

@Immutable
data class ArenaPickup(
    val id: Int,
    val x: Float,
    val z: Float,
    val kind: PickupKind,
    val active: Boolean = true,
    val respawnTimerSec: Float = 0f
)

@Immutable
data class PlayerState(
    val id: String,
    val name: String,
    val team: Int, // 0 = Blue/Cyan, 1 = Red/Coral (in FFA each player uses distinct or team tint)
    val isBot: Boolean,
    val x: Float,
    val y: Float,
    val z: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val vz: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val hp: Int = 100,
    val shield: Int = 50,
    val alive: Boolean = true,
    val respawnTimerSec: Float = 0f,
    val kills: Int = 0,
    val deaths: Int = 0,
    val weapon: WeaponType = WeaponType.PULSE_RIFLE,
    val ammo: Int = WeaponType.PULSE_RIFLE.magSize,
    val reloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val lastShotTimeMs: Long = 0L,
    val muzzleFlashTimer: Float = 0f,
    val hurtFlashTimer: Float = 0f
)

@Immutable
data class ProjectileState(
    val id: Int,
    val ownerId: String,
    val team: Int,
    val weapon: WeaponType,
    val x: Float,
    val y: Float,
    val z: Float,
    val dx: Float,
    val dy: Float,
    val dz: Float,
    val speed: Float,
    val damage: Int,
    val remainingDist: Float
)

@Immutable
data class ImpactBurst(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val colorType: Int, // 0=cyan, 1=coral, 2=gold hit
    val ageSec: Float = 0f
)

@Immutable
data class KillFeedEntry(
    val id: Long,
    val killerName: String,
    val victimName: String,
    val weaponName: String,
    val killerTeam: Int,
    val isHeadshot: Boolean,
    val timestampMs: Long
)

@Immutable
data class PlayerInput(
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val firing: Boolean = false,
    val jumpRequested: Boolean = false,
    val reloadRequested: Boolean = false,
    val weapon: WeaponType = WeaponType.PULSE_RIFLE
)

@Immutable
data class MatchSnapshot(
    val mapId: ArenaMapId = ArenaMapId.NEON_GRID,
    val gameMode: GameMode = GameMode.FREE_FOR_ALL,
    val localPlayerId: String = "local",
    val players: List<PlayerState> = emptyList(),
    val projectiles: List<ProjectileState> = emptyList(),
    val pickups: List<ArenaPickup> = emptyList(),
    val impacts: List<ImpactBurst> = emptyList(),
    val killFeed: List<KillFeedEntry> = emptyList(),
    val timeRemainingSec: Int = 180,
    val matchEnded: Boolean = false,
    val winnerText: String = "",
    val lastKilledBy: String? = null,
    val hitMarkerTimeMs: Long = 0L,
    val headshotHitTimeMs: Long = 0L,
    val damageIndicatorAngleRad: Float? = null,
    val damageIndicatorTimeMs: Long = 0L
)

@Immutable
data class DiscoveredRoom(
    val serviceName: String,
    val roomTitle: String,
    val hostAddress: String,
    val port: Int,
    val mapName: String = "",
    val playerCountText: String = ""
)

@Immutable
data class LobbyPeer(
    val id: String,
    val name: String,
    val team: Int,
    val isHost: Boolean
)

enum class ConnectionRole {
    NONE,
    SOLO,
    LAN_HOST,
    LAN_CLIENT
}

@Immutable
data class PlayerPreferences(
    val callsign: String = "STRIKER",
    val sensitivity: Float = 1.0f,
    val autoFire: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val totalKills: Int = 0,
    val totalMatches: Int = 0,
    val totalWins: Int = 0
)
