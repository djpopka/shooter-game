package com.example.engine

import com.example.model.ArenaMapId
import com.example.model.ArenaObstacle
import com.example.model.ArenaPickup
import com.example.model.GameMode
import com.example.model.ImpactBurst
import com.example.model.KillFeedEntry
import com.example.model.MatchSnapshot
import com.example.model.PickupKind
import com.example.model.PlayerInput
import com.example.model.PlayerState
import com.example.model.ProjectileState
import com.example.model.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

interface SimulationEventsListener {
    fun onLocalShot(weapon: WeaponType)
    fun onLocalHit(headshot: Boolean)
    fun onLocalElimination()
    fun onLocalHurt(attackerAngleRad: Float)
    fun onLocalPickup()
}

class GameSimulation(
    private val mapId: ArenaMapId,
    private val gameMode: GameMode,
    private val localPlayerId: String,
    private val listener: SimulationEventsListener? = null
) {
    private val layout: ArenaLayout = ArenaMaps.getLayout(mapId)
    private val players = linkedMapOf<String, PlayerState>()
    private val inputs = hashMapOf<String, PlayerInput>()
    private val projectiles = mutableListOf<ProjectileState>()
    private val pickups = layout.pickups.toMutableList()
    private val impacts = mutableListOf<ImpactBurst>()
    private val killFeed = mutableListOf<KillFeedEntry>()

    private val botTargets = hashMapOf<String, Pair<Float, Float>>()
    private val botStrafeDir = hashMapOf<String, Float>()
    private val botStrafeSwitchTime = hashMapOf<String, Long>()

    private var nextProjectileId = 1
    private var nextImpactId = 1
    private var nextKillId = 1L

    private var matchTimeRemainingSec = gameMode.durationSec.toFloat()
    private var matchEnded = false
    private var winnerText = ""
    private var lastKilledBy: String? = null
    private var hitMarkerTimeMs = 0L
    private var headshotHitTimeMs = 0L
    private var damageIndicatorAngleRad: Float? = null
    private var damageIndicatorTimeMs = 0L

    private val playerRadius = 0.48f
    private val playerHeight = 1.75f
    private val eyeHeight = 1.48f
    private val gravity = -22.5f
    private val jumpVelocity = 8.4f
    private val baseSpeed = 7.9f

    fun addPlayer(id: String, name: String, team: Int, isBot: Boolean, weapon: WeaponType = WeaponType.PULSE_RIFLE) {
        val spawnIdx = players.size % layout.spawns.size
        val sp = layout.spawns[spawnIdx]
        players[id] = PlayerState(
            id = id,
            name = name,
            team = team,
            isBot = isBot,
            x = sp.x,
            y = 0f,
            z = sp.z,
            yaw = sp.yaw,
            pitch = 0f,
            hp = 100,
            shield = 50,
            alive = true,
            weapon = weapon,
            ammo = weapon.magSize
        )
        inputs[id] = PlayerInput(yaw = sp.yaw, weapon = weapon)
    }

    fun removePlayer(id: String) {
        players.remove(id)
        inputs.remove(id)
        botTargets.remove(id)
    }

    fun setInput(playerId: String, input: PlayerInput) {
        inputs[playerId] = input
    }

    fun getPlayer(playerId: String): PlayerState? = players[playerId]

    fun hasEnemyInCrosshair(shooterId: String, yaw: Float, pitch: Float): Boolean {
        val shooter = players[shooterId] ?: return false
        if (!shooter.alive) return false
        val cosP = cos(pitch)
        val dx = sin(yaw) * cosP
        val dy = sin(pitch)
        val dz = -cos(yaw) * cosP
        val ox = shooter.x
        val oy = shooter.y + eyeHeight
        val oz = shooter.z
        val maxRange = shooter.weapon.range
        val ex = ox + dx * maxRange
        val ey = oy + dy * maxRange
        val ez = oz + dz * maxRange

        var wallT = 1.0f
        for (obs in layout.obstacles) {
            val t = segmentAabbHitFraction(ox, oy, oz, ex, ey, ez, obs)
            if (t != null && t < wallT) {
                wallT = t
            }
        }

        for (target in players.values) {
            if (target.id == shooterId || !target.alive) continue
            if (gameMode == GameMode.TEAM_DEATHMATCH && target.team == shooter.team) continue
            val t = segmentPlayerHitFraction(ox, oy, oz, ex, ey, ez, target)
            if (t != null && t < wallT) {
                return true
            }
        }
        return false
    }

    fun step(dtSec: Float, nowMs: Long): MatchSnapshot {
        val dt = dtSec.coerceIn(0.001f, 0.05f)

        if (!matchEnded) {
            matchTimeRemainingSec = max(0f, matchTimeRemainingSec - dt)
            if (matchTimeRemainingSec <= 0f) {
                finishMatchByTime()
            }
        }

        // Update pickups
        for (i in pickups.indices) {
            val p = pickups[i]
            if (!p.active) {
                val rem = p.respawnTimerSec - dt
                if (rem <= 0f) {
                    pickups[i] = p.copy(active = true, respawnTimerSec = 0f)
                } else {
                    pickups[i] = p.copy(respawnTimerSec = rem)
                }
            }
        }

        // Age & prune impact bursts
        val iterImp = impacts.iterator()
        while (iterImp.hasNext()) {
            val imp = iterImp.next()
            val nextAge = imp.ageSec + dt
            if (nextAge >= 0.28f) {
                iterImp.remove()
            } else {
                impacts[impacts.indexOf(imp)] = imp.copy(ageSec = nextAge)
            }
        }

        if (!matchEnded) {
            // Update AI bots
            for (p in players.values.toList()) {
                if (p.isBot) {
                    updateBotInput(p, dt, nowMs)
                }
            }

            // Update players movement & shooting
            for (id in players.keys.toList()) {
                val p = players[id] ?: continue
                val input = inputs[id] ?: PlayerInput()
                updatePlayer(p, input, dt, nowMs)
            }

            // Update projectiles
            updateProjectiles(dt, nowMs)
        }

        return MatchSnapshot(
            mapId = mapId,
            gameMode = gameMode,
            localPlayerId = localPlayerId,
            players = players.values.toList(),
            projectiles = projectiles.toList(),
            pickups = pickups.toList(),
            impacts = impacts.toList(),
            killFeed = killFeed.takeLast(4),
            timeRemainingSec = matchTimeRemainingSec.toInt(),
            matchEnded = matchEnded,
            winnerText = winnerText,
            lastKilledBy = lastKilledBy,
            hitMarkerTimeMs = hitMarkerTimeMs,
            headshotHitTimeMs = headshotHitTimeMs,
            damageIndicatorAngleRad = damageIndicatorAngleRad,
            damageIndicatorTimeMs = damageIndicatorTimeMs
        )
    }

    private fun updatePlayer(p0: PlayerState, input: PlayerInput, dt: Float, nowMs: Long) {
        if (!p0.alive) {
            val rem = p0.respawnTimerSec - dt
            if (rem <= 0f) {
                val sp = pickBestSpawn(p0)
                players[p0.id] = p0.copy(
                    x = sp.x,
                    y = 0f,
                    z = sp.z,
                    vx = 0f,
                    vy = 0f,
                    vz = 0f,
                    yaw = sp.yaw,
                    pitch = 0f,
                    hp = 100,
                    shield = 50,
                    alive = true,
                    respawnTimerSec = 0f,
                    ammo = p0.weapon.magSize,
                    reloading = false,
                    reloadProgress = 0f,
                    muzzleFlashTimer = 0f,
                    hurtFlashTimer = 0f
                )
                if (p0.id == localPlayerId) {
                    lastKilledBy = null
                }
            } else {
                players[p0.id] = p0.copy(respawnTimerSec = rem)
            }
            return
        }

        var p = p0
        // Handle weapon switch
        if (input.weapon != p.weapon) {
            p = p.copy(
                weapon = input.weapon,
                ammo = input.weapon.magSize,
                reloading = false,
                reloadProgress = 0f
            )
        }

        val yaw = input.yaw
        val pitch = input.pitch.coerceIn(-1.18f, 1.18f)

        val fwdX = sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)

        val moveMag = sqrt(input.moveX * input.moveX + input.moveY * input.moveY)
        val clampedMag = min(1f, moveMag)
        val normX = if (moveMag > 0.001f) input.moveX / moveMag * clampedMag else 0f
        val normY = if (moveMag > 0.001f) input.moveY / moveMag * clampedMag else 0f
        val speedBoost = if (clampedMag > 0.85f) 1.16f else 1.0f

        val targetVx = (rightX * normX + fwdX * normY) * baseSpeed * speedBoost
        val targetVz = (rightZ * normX + fwdZ * normY) * baseSpeed * speedBoost

        var nextVy = p.vy + gravity * dt
        val grounded = isGrounded(p.x, p.y, p.z)
        if (grounded && nextVy < 0f) {
            nextVy = 0f
        }
        if (grounded && input.jumpRequested) {
            nextVy = jumpVelocity
        }

        var nextX = p.x + targetVx * dt
        var nextY = p.y + nextVy * dt
        var nextZ = p.z + targetVz * dt

        // Resolve obstacle collisions
        val resolved = resolveCollisions(nextX, nextY, nextZ, nextVy)
        nextX = resolved.x
        nextY = resolved.y
        nextZ = resolved.z
        nextVy = resolved.vy

        // Clamp within arena outer perimeter just in case
        val limit = layout.halfExtent - playerRadius - 0.1f
        nextX = nextX.coerceIn(-limit, limit)
        nextZ = nextZ.coerceIn(-limit, limit)

        // Check pickups
        for (i in pickups.indices) {
            val pk = pickups[i]
            if (!pk.active) continue
            val dx = nextX - pk.x
            val dz = nextZ - pk.z
            if (dx * dx + dz * dz < 1.55f * 1.55f && nextY < 1.5f) {
                when (pk.kind) {
                    PickupKind.MEDKIT -> {
                        if (p.hp < 100) {
                            p = p.copy(hp = min(100, p.hp + 45))
                            pickups[i] = pk.copy(active = false, respawnTimerSec = 12f)
                            if (p.id == localPlayerId) listener?.onLocalPickup()
                        }
                    }
                    PickupKind.SHIELD -> {
                        if (p.shield < 50) {
                            p = p.copy(shield = min(50, p.shield + 35))
                            pickups[i] = pk.copy(active = false, respawnTimerSec = 12f)
                            if (p.id == localPlayerId) listener?.onLocalPickup()
                        }
                    }
                }
            }
        }

        // Reloading
        var reloading = p.reloading
        var reloadProgress = p.reloadProgress
        var ammo = p.ammo
        if ((input.reloadRequested || ammo <= 0) && !reloading && ammo < p.weapon.magSize) {
            reloading = true
            reloadProgress = 0f
        }
        if (reloading) {
            reloadProgress += (dt * 1000f) / p.weapon.reloadMs.toFloat()
            if (reloadProgress >= 1f) {
                reloading = false
                reloadProgress = 0f
                ammo = p.weapon.magSize
            }
        }

        var lastShotTimeMs = p.lastShotTimeMs
        var muzzleFlash = max(0f, p.muzzleFlashTimer - dt)
        val hurtFlash = max(0f, p.hurtFlashTimer - dt)

        // Firing
        if (input.firing && !reloading && ammo > 0 && (nowMs - lastShotTimeMs) >= p.weapon.fireIntervalMs) {
            lastShotTimeMs = nowMs
            ammo -= 1
            muzzleFlash = 0.09f
            spawnProjectiles(p.copy(x = nextX, y = nextY, z = nextZ, yaw = yaw, pitch = pitch))
            if (p.id == localPlayerId) {
                listener?.onLocalShot(p.weapon)
            }
            if (ammo <= 0) {
                reloading = true
                reloadProgress = 0f
            }
        }

        players[p.id] = p.copy(
            x = nextX,
            y = nextY,
            z = nextZ,
            vx = targetVx,
            vy = nextVy,
            vz = targetVz,
            yaw = yaw,
            pitch = pitch,
            ammo = ammo,
            reloading = reloading,
            reloadProgress = reloadProgress,
            lastShotTimeMs = lastShotTimeMs,
            muzzleFlashTimer = muzzleFlash,
            hurtFlashTimer = hurtFlash
        )
    }

    private fun spawnProjectiles(shooter: PlayerState) {
        val weapon = shooter.weapon
        val cosP = cos(shooter.pitch)
        val baseDx = sin(shooter.yaw) * cosP
        val baseDy = sin(shooter.pitch)
        val baseDz = -cos(shooter.yaw) * cosP

        val rightX = cos(shooter.yaw)
        val rightZ = sin(shooter.yaw)

        val ox = shooter.x + rightX * 0.16f + baseDx * 0.45f
        val oy = shooter.y + eyeHeight - 0.08f + baseDy * 0.45f
        val oz = shooter.z + rightZ * 0.16f + baseDz * 0.45f

        repeat(weapon.pellets) {
            val sx = (Random.nextFloat() - 0.5f) * 2f * weapon.spreadRad
            val sy = (Random.nextFloat() - 0.5f) * 2f * weapon.spreadRad
            val sz = (Random.nextFloat() - 0.5f) * 2f * weapon.spreadRad
            var dx = baseDx + sx
            var dy = baseDy + sy
            var dz = baseDz + sz
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
            dx /= len; dy /= len; dz /= len

            projectiles += ProjectileState(
                id = nextProjectileId++,
                ownerId = shooter.id,
                team = shooter.team,
                weapon = weapon,
                x = ox,
                y = oy,
                z = oz,
                dx = dx,
                dy = dy,
                dz = dz,
                speed = weapon.projectileSpeed,
                damage = weapon.damage,
                remainingDist = weapon.range
            )
        }
    }

    private fun updateProjectiles(dt: Float, nowMs: Long) {
        val iter = projectiles.listIterator()
        while (iter.hasNext()) {
            val proj = iter.next()
            val stepDist = min(proj.speed * dt, proj.remainingDist)
            val nx = proj.x + proj.dx * stepDist
            val ny = proj.y + proj.dy * stepDist
            val nz = proj.z + proj.dz * stepDist

            // Check wall hit
            var bestWallT = 2.0f
            for (obs in layout.obstacles) {
                val t = segmentAabbHitFraction(proj.x, proj.y, proj.z, nx, ny, nz, obs)
                if (t != null && t < bestWallT) {
                    bestWallT = t
                }
            }
            // Floor hit
            if (ny <= 0f && proj.y > 0f) {
                val tFloor = proj.y / (proj.y - ny)
                if (tFloor < bestWallT) bestWallT = tFloor
            }

            // Check player hit
            var hitPlayer: PlayerState? = null
            var bestPlayerT = bestWallT
            for (target in players.values) {
                if (target.id == proj.ownerId || !target.alive) continue
                if (gameMode == GameMode.TEAM_DEATHMATCH && target.team == proj.team) continue
                val t = segmentPlayerHitFraction(proj.x, proj.y, proj.z, nx, ny, nz, target)
                if (t != null && t < bestPlayerT) {
                    bestPlayerT = t
                    hitPlayer = target
                }
            }

            if (hitPlayer != null) {
                val hx = proj.x + (nx - proj.x) * bestPlayerT
                val hy = proj.y + (ny - proj.y) * bestPlayerT
                val hz = proj.z + (nz - proj.z) * bestPlayerT
                val isHeadshot = hy >= hitPlayer.y + 1.24f
                val dmg = if (isHeadshot) (proj.damage * 1.5f).toInt() else proj.damage
                applyDamage(proj.ownerId, hitPlayer.id, dmg, proj.weapon, isHeadshot, hx, hy, hz, nowMs)
                iter.remove()
            } else if (bestWallT <= 1.0f) {
                val hx = proj.x + (nx - proj.x) * bestWallT
                val hy = proj.y + (ny - proj.y) * bestWallT
                val hz = proj.z + (nz - proj.z) * bestWallT
                impacts += ImpactBurst(nextImpactId++, hx, hy, hz, proj.team, 0f)
                iter.remove()
            } else {
                val rem = proj.remainingDist - stepDist
                if (rem <= 0.05f) {
                    iter.remove()
                } else {
                    iter.set(proj.copy(x = nx, y = ny, z = nz, remainingDist = rem))
                }
            }
        }
    }

    private fun applyDamage(
        attackerId: String,
        victimId: String,
        damage: Int,
        weapon: WeaponType,
        isHeadshot: Boolean,
        hx: Float,
        hy: Float,
        hz: Float,
        nowMs: Long
    ) {
        val victim = players[victimId] ?: return
        if (!victim.alive) return

        impacts += ImpactBurst(nextImpactId++, hx, hy, hz, colorType = 2, ageSec = 0f)

        var remDamage = damage
        var newShield = victim.shield
        var newHp = victim.hp
        if (newShield > 0) {
            val absorbed = min(newShield, remDamage)
            newShield -= absorbed
            remDamage -= absorbed
        }
        newHp = max(0, newHp - remDamage)

        if (attackerId == localPlayerId) {
            hitMarkerTimeMs = nowMs
            if (isHeadshot) headshotHitTimeMs = nowMs
            listener?.onLocalHit(isHeadshot)
        }
        if (victimId == localPlayerId) {
            val attacker = players[attackerId]
            if (attacker != null) {
                val worldAngle = atan2(attacker.x - victim.x, -(attacker.z - victim.z))
                damageIndicatorAngleRad = worldAngle - victim.yaw
                damageIndicatorTimeMs = nowMs
                listener?.onLocalHurt(damageIndicatorAngleRad ?: 0f)
            }
        }

        if (newHp <= 0) {
            // Elimination!
            players[victimId] = victim.copy(
                hp = 0,
                shield = 0,
                alive = false,
                respawnTimerSec = 2.6f,
                deaths = victim.deaths + 1,
                hurtFlashTimer = 0.35f
            )
            val attacker = players[attackerId]
            if (attacker != null) {
                players[attackerId] = attacker.copy(kills = attacker.kills + 1)
                killFeed += KillFeedEntry(
                    id = nextKillId++,
                    killerName = attacker.name,
                    victimName = victim.name,
                    weaponName = weapon.shortName,
                    killerTeam = attacker.team,
                    isHeadshot = isHeadshot,
                    timestampMs = nowMs
                )
                if (attackerId == localPlayerId) {
                    listener?.onLocalElimination()
                }
                if (victimId == localPlayerId) {
                    lastKilledBy = attacker.name
                }
                checkScoreWinCondition(attacker)
            }
        } else {
            players[victimId] = victim.copy(
                hp = newHp,
                shield = newShield,
                hurtFlashTimer = 0.22f
            )
        }
    }

    private fun checkScoreWinCondition(attacker: PlayerState) {
        if (gameMode == GameMode.FREE_FOR_ALL) {
            if (attacker.kills >= gameMode.scoreLimit) {
                matchEnded = true
                winnerText = "${attacker.name} WINS THE ARENA"
            }
        } else {
            val teamKills = players.values.filter { it.team == attacker.team }.sumOf { it.kills }
            if (teamKills >= gameMode.scoreLimit) {
                matchEnded = true
                winnerText = if (attacker.team == 0) "CYAN SQUAD VICTORY" else "EMBER SQUAD VICTORY"
            }
        }
    }

    private fun finishMatchByTime() {
        matchEnded = true
        winnerText = if (gameMode == GameMode.FREE_FOR_ALL) {
            val top = players.values.maxByOrNull { it.kills * 100 - it.deaths }
            if (top != null) "${top.name} WINS ON TIME" else "MATCH COMPLETE"
        } else {
            val blue = players.values.filter { it.team == 0 }.sumOf { it.kills }
            val red = players.values.filter { it.team == 1 }.sumOf { it.kills }
            when {
                blue > red -> "CYAN SQUAD VICTORY"
                red > blue -> "EMBER SQUAD VICTORY"
                else -> "TACTICAL DRAW"
            }
        }
    }

    private fun updateBotInput(bot: PlayerState, dt: Float, nowMs: Long) {
        if (!bot.alive) return

        // Find nearest visible enemy
        var nearestEnemy: PlayerState? = null
        var bestDistSq = Float.MAX_VALUE
        for (other in players.values) {
            if (other.id == bot.id || !other.alive) continue
            if (gameMode == GameMode.TEAM_DEATHMATCH && other.team == bot.team) continue
            val dx = other.x - bot.x
            val dz = other.z - bot.z
            val dSq = dx * dx + dz * dz
            if (dSq < bestDistSq && hasLineOfSight(bot, other)) {
                bestDistSq = dSq
                nearestEnemy = other
            }
        }

        if (nowMs - (botStrafeSwitchTime[bot.id] ?: 0L) > 1600L) {
            botStrafeSwitchTime[bot.id] = nowMs
            botStrafeDir[bot.id] = if (Random.nextBoolean()) 1f else -1f
        }

        if (nearestEnemy != null) {
            val dx = nearestEnemy.x - bot.x
            val dy = (nearestEnemy.y + 1.15f) - (bot.y + eyeHeight)
            val dz = nearestEnemy.z - bot.z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            val targetYaw = atan2(dx, -dz)
            val targetPitch = atan2(dy, dist).coerceIn(-0.8f, 0.8f)

            val yawDiff = normalizeAngle(targetYaw - bot.yaw)
            val newYaw = bot.yaw + yawDiff.coerceIn(-3.6f * dt, 3.6f * dt)
            val newPitch = bot.pitch + (targetPitch - bot.pitch).coerceIn(-2.5f * dt, 2.5f * dt)

            val strafe = botStrafeDir[bot.id] ?: 1f
            val fwdMove = when {
                dist > 14f -> 0.85f
                dist < 5.5f -> -0.55f
                else -> 0.15f
            }
            val shouldFire = abs(yawDiff) < 0.24f && dist < bot.weapon.range
            val shouldJump = Random.nextFloat() < 0.012f

            inputs[bot.id] = PlayerInput(
                moveX = strafe * 0.72f,
                moveY = fwdMove,
                yaw = newYaw,
                pitch = newPitch,
                firing = shouldFire,
                jumpRequested = shouldJump,
                weapon = bot.weapon
            )
        } else {
            // Patrol waypoint or seek health pickup when hurt
            val wp = if (bot.hp < 55) {
                val med = pickups.firstOrNull { it.active && it.kind == PickupKind.MEDKIT }
                if (med != null) med.x to med.z else pickWaypoint(bot)
            } else {
                pickWaypoint(bot)
            }
            val dx = wp.first - bot.x
            val dz = wp.second - bot.z
            val dist = sqrt(dx * dx + dz * dz)
            if (dist < 2.2f) {
                botTargets[bot.id] = layout.botWaypoints.random()
            }
            val targetYaw = atan2(dx, -dz)
            val yawDiff = normalizeAngle(targetYaw - bot.yaw)
            val newYaw = bot.yaw + yawDiff.coerceIn(-2.8f * dt, 2.8f * dt)

            // If stuck near wall, pick a fresh waypoint
            val stuckJump = abs(bot.vx) < 0.3f && abs(bot.vz) < 0.3f && Random.nextFloat() < 0.06f
            if (stuckJump) {
                botTargets[bot.id] = layout.botWaypoints.random()
            }

            inputs[bot.id] = PlayerInput(
                moveX = 0f,
                moveY = 0.82f,
                yaw = newYaw,
                pitch = bot.pitch * 0.9f,
                firing = false,
                jumpRequested = stuckJump,
                weapon = bot.weapon
            )
        }
    }

    private fun pickWaypoint(bot: PlayerState): Pair<Float, Float> {
        return botTargets.getOrPut(bot.id) { layout.botWaypoints.random() }
    }

    private fun hasLineOfSight(a: PlayerState, b: PlayerState): Boolean {
        val ax = a.x; val ay = a.y + eyeHeight; val az = a.z
        val bx = b.x; val by = b.y + 1.15f; val bz = b.z
        for (obs in layout.obstacles) {
            if (segmentAabbHitFraction(ax, ay, az, bx, by, bz, obs) != null) {
                return false
            }
        }
        return true
    }

    private fun pickBestSpawn(respawning: PlayerState): SpawnPoint {
        var best = layout.spawns.first()
        var bestMinDistSq = -1f
        for (sp in layout.spawns) {
            var minDistSq = Float.MAX_VALUE
            for (other in players.values) {
                if (other.id == respawning.id || !other.alive) continue
                val dx = other.x - sp.x
                val dz = other.z - sp.z
                minDistSq = min(minDistSq, dx * dx + dz * dz)
            }
            if (minDistSq > bestMinDistSq) {
                bestMinDistSq = minDistSq
                best = sp
            }
        }
        return best
    }

    private data class ResolvedPos(val x: Float, val y: Float, val z: Float, val vy: Float)

    private fun resolveCollisions(x0: Float, y0: Float, z0: Float, vy0: Float): ResolvedPos {
        var x = x0
        var y = y0
        var z = z0
        var vy = vy0

        if (y < 0f) {
            y = 0f
            vy = 0f
        }

        for (obs in layout.obstacles) {
            val minX = obs.x - obs.halfW - playerRadius
            val maxX = obs.x + obs.halfW + playerRadius
            val minZ = obs.z - obs.halfD - playerRadius
            val maxZ = obs.z + obs.halfD + playerRadius
            val obsTop = obs.y + obs.halfH
            val obsBottom = obs.y - obs.halfH

            if (x > minX && x < maxX && z > minZ && z < maxZ) {
                // Check if player is standing on or stepping onto obstacle top
                if (y >= obsTop - 0.36f && vy <= 0.5f && obsTop <= 2.2f) {
                    if (y <= obsTop) {
                        y = obsTop
                        vy = 0f
                    }
                    continue
                }
                if (y + playerHeight > obsBottom && y < obsTop - 0.05f) {
                    val pushLeft = x - minX
                    val pushRight = maxX - x
                    val pushBack = z - minZ
                    val pushFront = maxZ - z
                    val minPush = min(min(pushLeft, pushRight), min(pushBack, pushFront))
                    when (minPush) {
                        pushLeft -> x = minX
                        pushRight -> x = maxX
                        pushBack -> z = minZ
                        else -> z = maxZ
                    }
                }
            }
        }
        return ResolvedPos(x, y, z, vy)
    }

    private fun isGrounded(x: Float, y: Float, z: Float): Boolean {
        if (y <= 0.02f) return true
        for (obs in layout.obstacles) {
            val obsTop = obs.y + obs.halfH
            if (abs(y - obsTop) <= 0.05f &&
                x > obs.x - obs.halfW - playerRadius &&
                x < obs.x + obs.halfW + playerRadius &&
                z > obs.z - obs.halfD - playerRadius &&
                z < obs.z + obs.halfD + playerRadius
            ) {
                return true
            }
        }
        return false
    }

    private fun segmentAabbHitFraction(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        obs: ArenaObstacle
    ): Float? {
        var tMin = 0f
        var tMax = 1f
        val d = floatArrayOf(x2 - x1, y2 - y1, z2 - z1)
        val p = floatArrayOf(x1, y1, z1)
        val minB = floatArrayOf(obs.x - obs.halfW, obs.y - obs.halfH, obs.z - obs.halfD)
        val maxB = floatArrayOf(obs.x + obs.halfW, obs.y + obs.halfH, obs.z + obs.halfD)

        for (i in 0..2) {
            if (abs(d[i]) < 1e-6f) {
                if (p[i] < minB[i] || p[i] > maxB[i]) return null
            } else {
                var t1 = (minB[i] - p[i]) / d[i]
                var t2 = (maxB[i] - p[i]) / d[i]
                if (t1 > t2) {
                    val tmp = t1; t1 = t2; t2 = tmp
                }
                tMin = max(tMin, t1)
                tMax = min(tMax, t2)
                if (tMin > tMax) return null
            }
        }
        return tMin
    }

    private fun segmentPlayerHitFraction(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        target: PlayerState
    ): Float? {
        val hitBox = ArenaObstacle(
            x = target.x,
            y = target.y + playerHeight * 0.5f,
            z = target.z,
            halfW = playerRadius + 0.10f,
            halfH = playerHeight * 0.5f,
            halfD = playerRadius + 0.10f,
            kind = com.example.model.ObstacleKind.CRATE
        )
        return segmentAabbHitFraction(x1, y1, z1, x2, y2, z2, hitBox)
    }

    private fun normalizeAngle(angle: Float): Float {
        var a = angle
        while (a > PI) a -= (2.0 * PI).toFloat()
        while (a < -PI) a += (2.0 * PI).toFloat()
        return a
    }
}
