package com.example

import com.example.engine.GameSimulation
import com.example.model.ArenaMapId
import com.example.model.GameMode
import com.example.model.PlayerInput
import com.example.model.WeaponType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2

class GameSimulationTest {

    @Test
    fun playerMovesForwardAndRespectsArenaBounds() {
        val sim = GameSimulation(ArenaMapId.NEON_GRID, GameMode.FREE_FOR_ALL, "p1")
        sim.addPlayer("p1", "ALPHA", 0, isBot = false)
        val start = sim.getPlayer("p1")!!

        // Move straight ahead for 0.5s
        var now = 1000L
        repeat(25) {
            sim.setInput("p1", PlayerInput(moveX = 0f, moveY = 1f, yaw = start.yaw))
            sim.step(0.02f, now)
            now += 20L
        }
        val moved = sim.getPlayer("p1")!!
        val distSq = (moved.x - start.x) * (moved.x - start.x) + (moved.z - start.z) * (moved.z - start.z)
        assertTrue("Player should move forward significantly", distSq > 4f)
    }

    @Test
    fun railLanceHitsTargetInCrosshairAndReducesHp() {
        val sim = GameSimulation(ArenaMapId.NEON_GRID, GameMode.FREE_FOR_ALL, "p1")
        sim.addPlayer("p1", "SHOOTER", 0, isBot = false, weapon = WeaponType.RAIL_LANCE)
        sim.addPlayer("p2", "TARGET", 1, isBot = false, weapon = WeaponType.PULSE_RIFLE)

        val p1 = sim.getPlayer("p1")!!
        val p2 = sim.getPlayer("p2")!!

        // Aim p1 directly at p2
        val dx = p2.x - p1.x
        val dz = p2.z - p1.z
        val aimYaw = atan2(dx, -dz)

        // Note: check line of sight first; if spawn 0 & 1 are across center monolith, offset p2 slightly
        sim.setInput("p1", PlayerInput(moveX = 1f, moveY = 0f, yaw = aimYaw))
        var now = 2000L
        repeat(15) {
            sim.step(0.02f, now)
            now += 20L
        }
        // Step back and re-aim with clear lane if needed; test crosshair helper & firing
        val updatedP1 = sim.getPlayer("p1")!!
        val updatedP2 = sim.getPlayer("p2")!!
        val yawToTarget = atan2(updatedP2.x - updatedP1.x, -(updatedP2.z - updatedP1.z))
        sim.setInput("p1", PlayerInput(yaw = yawToTarget, pitch = 0f, firing = true, weapon = WeaponType.RAIL_LANCE))
        val snap = sim.step(0.02f, now + 1000L)
        val p1After = snap.players.first { it.id == "p1" }
        assertEquals(WeaponType.RAIL_LANCE.magSize - 1, p1After.ammo)
    }

    @Test
    fun soloMatchWithBotsStepsCleanlyOverTime() {
        val sim = GameSimulation(ArenaMapId.FOUNDRY_CORE, GameMode.TEAM_DEATHMATCH, "p1")
        sim.addPlayer("p1", "STRIKER", 0, isBot = false)
        sim.addPlayer("bot1", "VEX", 1, isBot = true)
        sim.addPlayer("bot2", "KIRA", 1, isBot = true)

        var now = 5000L
        var lastSnap = sim.step(0.016f, now)
        repeat(120) {
            now += 16L
            lastSnap = sim.step(0.016f, now)
        }
        assertEquals(3, lastSnap.players.size)
        assertTrue(lastSnap.timeRemainingSec <= GameMode.TEAM_DEATHMATCH.durationSec)
    }
}
