package com.example.engine

import com.example.model.ArenaMapId
import com.example.model.ArenaObstacle
import com.example.model.ArenaPickup
import com.example.model.ObstacleKind
import com.example.model.PickupKind
import kotlin.math.PI

data class SpawnPoint(val x: Float, val z: Float, val yaw: Float)

data class ArenaLayout(
    val mapId: ArenaMapId,
    val halfExtent: Float,
    val obstacles: List<ArenaObstacle>,
    val pickups: List<ArenaPickup>,
    val spawns: List<SpawnPoint>,
    val botWaypoints: List<Pair<Float, Float>>
)

object ArenaMaps {

    fun getLayout(mapId: ArenaMapId): ArenaLayout = when (mapId) {
        ArenaMapId.NEON_GRID -> buildNeonGrid()
        ArenaMapId.FOUNDRY_CORE -> buildFoundryCore()
    }

    private fun buildNeonGrid(): ArenaLayout {
        val h = ArenaMapId.NEON_GRID.halfExtent
        val wallThick = 1.2f
        val wallHalfH = 3.2f
        val obstacles = mutableListOf<ArenaObstacle>()

        // Perimeter walls
        obstacles += ArenaObstacle(0f, wallHalfH, -h - wallThick, h + wallThick * 2, wallHalfH, wallThick, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(0f, wallHalfH, h + wallThick, h + wallThick * 2, wallHalfH, wallThick, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(-h - wallThick, wallHalfH, 0f, wallThick, wallHalfH, h, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(h + wallThick, wallHalfH, 0f, wallThick, wallHalfH, h, ObstacleKind.PERIMETER_WALL)

        // Central raised monolith + low stepped cover
        obstacles += ArenaObstacle(0f, 1.8f, 0f, 2.2f, 1.8f, 2.2f, ObstacleKind.CENTER_MONOLITH)
        obstacles += ArenaObstacle(0f, 0.55f, -3.6f, 2.6f, 0.55f, 0.9f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(0f, 0.55f, 3.6f, 2.6f, 0.55f, 0.9f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(-3.6f, 0.55f, 0f, 0.9f, 0.55f, 2.6f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(3.6f, 0.55f, 0f, 0.9f, 0.55f, 2.6f, ObstacleKind.CRATE)

        // Four symmetric tactical pillars
        val pDist = 11.5f
        obstacles += ArenaObstacle(-pDist, 2.8f, -pDist, 1.4f, 2.8f, 1.4f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(pDist, 2.8f, -pDist, 1.4f, 2.8f, 1.4f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(-pDist, 2.8f, pDist, 1.4f, 2.8f, 1.4f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(pDist, 2.8f, pDist, 1.4f, 2.8f, 1.4f, ObstacleKind.PILLAR)

        // Mid-lane tactical L-bunkers / crates
        obstacles += ArenaObstacle(-13.5f, 0.85f, 0f, 1.2f, 0.85f, 3.4f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(13.5f, 0.85f, 0f, 1.2f, 0.85f, 3.4f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(0f, 0.85f, -13.5f, 3.4f, 0.85f, 1.2f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(0f, 0.85f, 13.5f, 3.4f, 0.85f, 1.2f, ObstacleKind.CRATE)

        // Corner high bunkers
        obstacles += ArenaObstacle(-19f, 1.6f, -15f, 2.0f, 1.6f, 1.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(19f, 1.6f, 15f, 2.0f, 1.6f, 1.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(19f, 1.6f, -15f, 2.0f, 1.6f, 1.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(-19f, 1.6f, 15f, 2.0f, 1.6f, 1.0f, ObstacleKind.PILLAR)

        val pickups = listOf(
            ArenaPickup(1, -17.5f, 0f, PickupKind.MEDKIT),
            ArenaPickup(2, 17.5f, 0f, PickupKind.MEDKIT),
            ArenaPickup(3, 0f, -17.5f, PickupKind.SHIELD),
            ArenaPickup(4, 0f, 17.5f, PickupKind.SHIELD)
        )

        val spawns = listOf(
            SpawnPoint(0f, 21f, 0f),
            SpawnPoint(0f, -21f, PI.toFloat()),
            SpawnPoint(-21f, 0f, (PI / 2).toFloat()),
            SpawnPoint(21f, 0f, (-PI / 2).toFloat()),
            SpawnPoint(-18f, 20f, (PI / 4).toFloat()),
            SpawnPoint(18f, -20f, (-3 * PI / 4).toFloat()),
            SpawnPoint(18f, 20f, (-PI / 4).toFloat()),
            SpawnPoint(-18f, -20f, (3 * PI / 4).toFloat())
        )

        val waypoints = listOf(
            -7f to -7f, 7f to -7f, -7f to 7f, 7f to 7f,
            -17.5f to 0f, 17.5f to 0f, 0f to -17.5f, 0f to 17.5f,
            -16f to -18f, 16f to -18f, -16f to 18f, 16f to 18f
        )

        return ArenaLayout(
            mapId = ArenaMapId.NEON_GRID,
            halfExtent = h,
            obstacles = obstacles,
            pickups = pickups,
            spawns = spawns,
            botWaypoints = waypoints
        )
    }

    private fun buildFoundryCore(): ArenaLayout {
        val h = ArenaMapId.FOUNDRY_CORE.halfExtent
        val wallThick = 1.2f
        val wallHalfH = 3.5f
        val obstacles = mutableListOf<ArenaObstacle>()

        // Perimeter walls
        obstacles += ArenaObstacle(0f, wallHalfH, -h - wallThick, h + wallThick * 2, wallHalfH, wallThick, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(0f, wallHalfH, h + wallThick, h + wallThick * 2, wallHalfH, wallThick, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(-h - wallThick, wallHalfH, 0f, wallThick, wallHalfH, h, ObstacleKind.PERIMETER_WALL)
        obstacles += ArenaObstacle(h + wallThick, wallHalfH, 0f, wallThick, wallHalfH, h, ObstacleKind.PERIMETER_WALL)

        // Reactor core walls with side passages
        obstacles += ArenaObstacle(0f, 2.4f, 0f, 1.6f, 2.4f, 1.6f, ObstacleKind.CENTER_MONOLITH)
        obstacles += ArenaObstacle(-6.5f, 2.0f, -6.5f, 3.0f, 2.0f, 1.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(6.5f, 2.0f, 6.5f, 3.0f, 2.0f, 1.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(-6.5f, 2.0f, 6.5f, 1.0f, 2.0f, 3.0f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(6.5f, 2.0f, -6.5f, 1.0f, 2.0f, 3.0f, ObstacleKind.PILLAR)

        // Low crates for cover & vaulting
        obstacles += ArenaObstacle(-14.5f, 0.65f, -11f, 2.2f, 0.65f, 1.2f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(14.5f, 0.65f, 11f, 2.2f, 0.65f, 1.2f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(-14.5f, 0.65f, 11f, 1.4f, 0.65f, 2.2f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(14.5f, 0.65f, -11f, 1.4f, 0.65f, 2.2f, ObstacleKind.CRATE)

        // Corridor dividers
        obstacles += ArenaObstacle(-15f, 2.2f, 0f, 1.1f, 2.2f, 3.5f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(15f, 2.2f, 0f, 1.1f, 2.2f, 3.5f, ObstacleKind.PILLAR)
        obstacles += ArenaObstacle(0f, 0.75f, -14.5f, 3.2f, 0.75f, 1.1f, ObstacleKind.CRATE)
        obstacles += ArenaObstacle(0f, 0.75f, 14.5f, 3.2f, 0.75f, 1.1f, ObstacleKind.CRATE)

        val pickups = listOf(
            ArenaPickup(1, -10.5f, 0f, PickupKind.MEDKIT),
            ArenaPickup(2, 10.5f, 0f, PickupKind.MEDKIT),
            ArenaPickup(3, 0f, -10.5f, PickupKind.SHIELD),
            ArenaPickup(4, 0f, 10.5f, PickupKind.SHIELD)
        )

        val spawns = listOf(
            SpawnPoint(0f, 20f, 0f),
            SpawnPoint(0f, -20f, PI.toFloat()),
            SpawnPoint(-20f, 0f, (PI / 2).toFloat()),
            SpawnPoint(20f, 0f, (-PI / 2).toFloat()),
            SpawnPoint(-19f, 19f, (PI / 4).toFloat()),
            SpawnPoint(19f, -19f, (-3 * PI / 4).toFloat()),
            SpawnPoint(19f, 19f, (-PI / 4).toFloat()),
            SpawnPoint(-19f, -19f, (3 * PI / 4).toFloat())
        )

        val waypoints = listOf(
            -10.5f to 0f, 10.5f to 0f, 0f to -10.5f, 0f to 10.5f,
            -4f to -11f, 4f to 11f, -11f to 4f, 11f to -4f,
            -18f to -15f, 18f to -15f, -18f to 15f, 18f to 15f
        )

        return ArenaLayout(
            mapId = ArenaMapId.FOUNDRY_CORE,
            halfExtent = h,
            obstacles = obstacles,
            pickups = pickups,
            spawns = spawns,
            botWaypoints = waypoints
        )
    }
}
