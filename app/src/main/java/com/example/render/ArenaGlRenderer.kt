package com.example.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.ArenaMaps
import com.example.model.ArenaMapId
import com.example.model.ArenaObstacle
import com.example.model.GameMode
import com.example.model.MatchSnapshot
import com.example.model.ObstacleKind
import com.example.model.PickupKind
import com.example.model.PlayerState
import com.example.model.WeaponType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class ArenaGlRenderer : GLSurfaceView.Renderer {

    @Volatile var snapshot: MatchSnapshot = MatchSnapshot()
    @Volatile var localYawOverride: Float = 0f
    @Volatile var localPitchOverride: Float = 0f
    @Volatile var localWeaponOverride: WeaponType = WeaponType.PULSE_RIFLE
    @Volatile var useLocalLookOverride: Boolean = true
    @Volatile var localWalkPhase: Float = 0f

    private var currentMapId: ArenaMapId = ArenaMapId.NEON_GRID
    private var currentObstacles: List<ArenaObstacle> = ArenaMaps.getLayout(ArenaMapId.NEON_GRID).obstacles

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Shader programs
    private var litProgram = 0
    private var floorProgram = 0

    // Lit shader handles
    private var litPosHandle = 0
    private var litNormalHandle = 0
    private var litMvpHandle = 0
    private var litModelHandle = 0
    private var litColorHandle = 0
    private var litTrimColorHandle = 0
    private var litEmissiveHandle = 0
    private var litCamPosHandle = 0
    private var litFogColorHandle = 0

    // Floor shader handles
    private var floorPosHandle = 0
    private var floorMvpHandle = 0
    private var floorGridColorHandle = 0
    private var floorBaseColorHandle = 0
    private var floorFogColorHandle = 0
    private var floorCamPosHandle = 0

    // Geometry buffers
    private lateinit var unitCubeBuf: FloatBuffer // pos(3) + normal(3) = 36 verts
    private lateinit var diamondBuf: FloatBuffer  // pos(3) + normal(3) = 24 verts
    private lateinit var floorBuf: FloatBuffer    // pos(3) = 6 verts

    // Smooth interpolated remote positions
    private data class InterpState(var x: Float, var y: Float, var z: Float, var yaw: Float)
    private val interpMap = HashMap<String, InterpState>()
    private var lastFrameNs = System.nanoTime()
    private var recoilAmount = 0f
    private var lastLocalAmmo = -1

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        litProgram = buildProgram(LIT_VERT, LIT_FRAG)
        floorProgram = buildProgram(FLOOR_VERT, FLOOR_FRAG)

        litPosHandle = GLES20.glGetAttribLocation(litProgram, "aPos")
        litNormalHandle = GLES20.glGetAttribLocation(litProgram, "aNormal")
        litMvpHandle = GLES20.glGetUniformLocation(litProgram, "uMvp")
        litModelHandle = GLES20.glGetUniformLocation(litProgram, "uModel")
        litColorHandle = GLES20.glGetUniformLocation(litProgram, "uColor")
        litTrimColorHandle = GLES20.glGetUniformLocation(litProgram, "uTrimColor")
        litEmissiveHandle = GLES20.glGetUniformLocation(litProgram, "uEmissive")
        litCamPosHandle = GLES20.glGetUniformLocation(litProgram, "uCamPos")
        litFogColorHandle = GLES20.glGetUniformLocation(litProgram, "uFogColor")

        floorPosHandle = GLES20.glGetAttribLocation(floorProgram, "aPos")
        floorMvpHandle = GLES20.glGetUniformLocation(floorProgram, "uMvp")
        floorGridColorHandle = GLES20.glGetUniformLocation(floorProgram, "uGridColor")
        floorBaseColorHandle = GLES20.glGetUniformLocation(floorProgram, "uBaseColor")
        floorFogColorHandle = GLES20.glGetUniformLocation(floorProgram, "uFogColor")
        floorCamPosHandle = GLES20.glGetUniformLocation(floorProgram, "uCamPos")

        unitCubeBuf = createFloatBuffer(UNIT_CUBE_DATA)
        diamondBuf = createFloatBuffer(DIAMOND_DATA)
        floorBuf = createFloatBuffer(FLOOR_QUAD_DATA)
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / max(1, height).toFloat()
        val fov = if (ratio < 1f) 76f else 66f
        Matrix.perspectiveM(projMatrix, 0, fov, ratio, 0.08f, 140f)
    }

    override fun onDrawFrame(unused: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        val timeSec = (nowNs / 1_000_000_000.0).toFloat()

        val snap = snapshot
        if (snap.mapId != currentMapId) {
            currentMapId = snap.mapId
            currentObstacles = ArenaMaps.getLayout(currentMapId).obstacles
        }

        val isNeon = currentMapId == ArenaMapId.NEON_GRID
        val fogR = if (isNeon) 0.03f else 0.07f
        val fogG = if (isNeon) 0.05f else 0.04f
        val fogB = if (isNeon) 0.11f else 0.04f
        GLES20.glClearColor(fogR, fogG, fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val localPlayer = snap.players.firstOrNull { it.id == snap.localPlayerId }
        val camYaw = if (useLocalLookOverride) localYawOverride else (localPlayer?.yaw ?: 0f)
        val camPitch = if (useLocalLookOverride) localPitchOverride else (localPlayer?.pitch ?: 0f)

        val camX: Float
        val camY: Float
        val camZ: Float
        if (localPlayer != null) {
            val interp = interpMap.getOrPut(localPlayer.id) {
                InterpState(localPlayer.x, localPlayer.y, localPlayer.z, camYaw)
            }
            val blend = (dt * 24f).coerceAtMost(1f)
            interp.x += (localPlayer.x - interp.x) * blend
            interp.y += (localPlayer.y - interp.y) * blend
            interp.z += (localPlayer.z - interp.z) * blend

            val speed = sqrt(localPlayer.vx * localPlayer.vx + localPlayer.vz * localPlayer.vz)
            val bobY = if (localPlayer.alive && localPlayer.y < 0.05f && speed > 0.5f) {
                sin(localWalkPhase * 2f) * 0.035f
            } else 0f

            camX = interp.x
            camY = interp.y + (if (localPlayer.alive) 1.48f else 2.6f) + bobY
            camZ = interp.z

            if (localPlayer.ammo < lastLocalAmmo && lastLocalAmmo >= 0) {
                recoilAmount = 1f
            }
            lastLocalAmmo = localPlayer.ammo
        } else {
            camX = 0f; camY = 8f; camZ = 22f
        }
        recoilAmount = max(0f, recoilAmount - dt * 7.5f)

        val cosP = cos(camPitch)
        val lookX = sin(camYaw) * cosP
        val lookY = sin(camPitch)
        val lookZ = -cos(camYaw) * cosP

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            camX + lookX, camY + lookY, camZ + lookZ,
            0f, 1f, 0f
        )

        // 1. Draw Floor Grid
        drawFloor(camX, camY, camZ, fogR, fogG, fogB, isNeon)

        // 2. Draw Lit Arena Geometry
        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3f(litCamPosHandle, camX, camY, camZ)
        GLES20.glUniform3f(litFogColorHandle, fogR, fogG, fogB)

        for (obs in currentObstacles) {
            drawObstacle(obs, isNeon)
        }

        // 3. Draw Pickups
        for (pk in snap.pickups) {
            if (!pk.active) continue
            val floatY = 0.85f + sin(timeSec * 3.2f + pk.id) * 0.18f
            val spinDeg = (timeSec * 90f + pk.id * 45f) % 360f
            val r: Float; val g: Float; val b: Float
            if (pk.kind == PickupKind.MEDKIT) {
                r = 0.06f; g = 0.92f; b = 0.54f
            } else {
                r = 0.0f; g = 0.88f; b = 1.0f
            }
            drawDiamond(pk.x, floatY, pk.z, 0.44f, spinDeg, r, g, b)
            // Pedestal pad
            drawBox(pk.x, 0.04f, pk.z, 0.65f, 0.04f, 0.65f, 0f, 0.14f, 0.18f, 0.24f, r, g, b, 0.35f)
        }

        // 4. Draw Remote Players / Bots
        for (p in snap.players) {
            if (p.id == snap.localPlayerId || !p.alive) continue
            val interp = interpMap.getOrPut(p.id) { InterpState(p.x, p.y, p.z, p.yaw) }
            val blend = (dt * 18f).coerceAtMost(1f)
            interp.x += (p.x - interp.x) * blend
            interp.y += (p.y - interp.y) * blend
            interp.z += (p.z - interp.z) * blend
            interp.yaw = p.yaw
            drawOperatorModel(p, interp.x, interp.y, interp.z, camX, camZ, snap.gameMode, timeSec)
        }

        // 5. Draw Projectiles
        for (pr in snap.projectiles) {
            val isCyan = pr.team == 0
            val r = when {
                pr.weapon == WeaponType.SCATTERGUN -> 1.0f
                isCyan -> 0.05f
                else -> 1.0f
            }
            val g = when {
                pr.weapon == WeaponType.SCATTERGUN -> 0.72f
                isCyan -> 0.92f
                else -> 0.35f
            }
            val b = when {
                pr.weapon == WeaponType.SCATTERGUN -> 0.18f
                isCyan -> 1.0f
                else -> 0.22f
            }
            val yawDeg = Math.toDegrees(atan2(pr.dx.toDouble(), -pr.dz.toDouble())).toFloat()
            val length = if (pr.weapon == WeaponType.RAIL_LANCE) 1.5f else 0.55f
            val thick = if (pr.weapon == WeaponType.RAIL_LANCE) 0.06f else 0.08f
            drawOrientedBox(pr.x, pr.y, pr.z, thick, thick, length, -yawDeg, r, g, b, 1.0f)
        }

        // 6. Draw Impact Particle Bursts
        for (imp in snap.impacts) {
            val t = (imp.ageSec / 0.28f).coerceIn(0f, 1f)
            val s = 0.18f + t * 0.55f
            val fade = 1f - t
            val (r, g, b) = when (imp.colorType) {
                0 -> Triple(0.1f, 0.9f, 1.0f)
                2 -> Triple(1.0f, 0.85f, 0.2f)
                else -> Triple(1.0f, 0.38f, 0.22f)
            }
            drawDiamond(imp.x, imp.y, imp.z, s * fade, t * 240f, r, g, b)
        }

        // 7. Draw First-Person Weapon Viewmodel in Camera Space
        if (localPlayer != null && localPlayer.alive) {
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            drawFirstPersonWeapon(localPlayer, recoilAmount, timeSec)
        }
    }

    private fun drawFloor(
        camX: Float, camY: Float, camZ: Float,
        fogR: Float, fogG: Float, fogB: Float,
        isNeon: Boolean
    ) {
        GLES20.glUseProgram(floorProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES20.glUniformMatrix4fv(floorMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(floorCamPosHandle, camX, camY, camZ)
        GLES20.glUniform3f(floorFogColorHandle, fogR, fogG, fogB)
        if (isNeon) {
            GLES20.glUniform3f(floorBaseColorHandle, 0.045f, 0.07f, 0.14f)
            GLES20.glUniform3f(floorGridColorHandle, 0.0f, 0.82f, 0.95f)
        } else {
            GLES20.glUniform3f(floorBaseColorHandle, 0.09f, 0.07f, 0.07f)
            GLES20.glUniform3f(floorGridColorHandle, 0.98f, 0.42f, 0.16f)
        }

        floorBuf.position(0)
        GLES20.glEnableVertexAttribArray(floorPosHandle)
        GLES20.glVertexAttribPointer(floorPosHandle, 3, GLES20.GL_FLOAT, false, 12, floorBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(floorPosHandle)
    }

    private fun drawObstacle(obs: ArenaObstacle, isNeon: Boolean) {
        when (obs.kind) {
            ObstacleKind.PERIMETER_WALL -> {
                val (r, g, b) = if (isNeon) Triple(0.10f, 0.15f, 0.27f) else Triple(0.19f, 0.14f, 0.14f)
                val (tr, tg, tb) = if (isNeon) Triple(0.0f, 0.72f, 0.92f) else Triple(0.95f, 0.35f, 0.15f)
                drawBox(obs.x, obs.y, obs.z, obs.halfW, obs.halfH, obs.halfD, 0f, r, g, b, tr, tg, tb, 0.18f)
            }
            ObstacleKind.CENTER_MONOLITH -> {
                val (r, g, b) = if (isNeon) Triple(0.13f, 0.21f, 0.36f) else Triple(0.24f, 0.17f, 0.16f)
                val (tr, tg, tb) = if (isNeon) Triple(0.0f, 0.95f, 1.0f) else Triple(1.0f, 0.45f, 0.15f)
                drawBox(obs.x, obs.y, obs.z, obs.halfW, obs.halfH, obs.halfD, 0f, r, g, b, tr, tg, tb, 0.36f)
            }
            ObstacleKind.PILLAR -> {
                val (r, g, b) = if (isNeon) Triple(0.14f, 0.19f, 0.32f) else Triple(0.22f, 0.17f, 0.16f)
                val (tr, tg, tb) = if (isNeon) Triple(0.0f, 0.85f, 1.0f) else Triple(1.0f, 0.55f, 0.2f)
                drawBox(obs.x, obs.y, obs.z, obs.halfW, obs.halfH, obs.halfD, 0f, r, g, b, tr, tg, tb, 0.26f)
            }
            ObstacleKind.CRATE -> {
                val (r, g, b) = if (isNeon) Triple(0.20f, 0.26f, 0.38f) else Triple(0.32f, 0.23f, 0.18f)
                val (tr, tg, tb) = if (isNeon) Triple(1.0f, 0.42f, 0.22f) else Triple(0.0f, 0.85f, 1.0f)
                drawBox(obs.x, obs.y, obs.z, obs.halfW, obs.halfH, obs.halfD, 0f, r, g, b, tr, tg, tb, 0.14f)
            }
        }
    }

    private fun drawOperatorModel(
        p: PlayerState,
        px: Float,
        py: Float,
        pz: Float,
        camX: Float,
        camZ: Float,
        mode: GameMode,
        timeSec: Float
    ) {
        val isFriendly = mode == GameMode.TEAM_DEATHMATCH && p.team == 0 && p.team == snapshot.players.firstOrNull { it.id == snapshot.localPlayerId }?.team
        val (accentR, accentG, accentB) = when {
            p.hurtFlashTimer > 0f -> Triple(1.0f, 1.0f, 1.0f)
            mode == GameMode.TEAM_DEATHMATCH && p.team == 0 -> Triple(0.0f, 0.90f, 1.0f)
            mode == GameMode.TEAM_DEATHMATCH && p.team == 1 -> Triple(1.0f, 0.34f, 0.20f)
            p.isBot -> Triple(1.0f, 0.36f, 0.22f)
            else -> Triple(1.0f, 0.68f, 0.12f)
        }
        val bodyR = if (isFriendly) 0.14f else 0.20f
        val bodyG = if (isFriendly) 0.28f else 0.22f
        val bodyB = if (isFriendly) 0.42f else 0.28f

        val yawDeg = -Math.toDegrees(p.yaw.toDouble()).toFloat()
        val speed = sqrt(p.vx * p.vx + p.vz * p.vz)
        val stride = if (speed > 0.4f) sin(timeSec * 12f + p.x) * 0.12f else 0f

        // Left & Right Legs
        drawPlayerPart(px, py, pz, yawDeg, -0.17f, 0.38f, stride, 0.12f, 0.38f, 0.13f, bodyR * 0.8f, bodyG * 0.8f, bodyB * 0.8f, accentR, accentG, accentB, 0.05f)
        drawPlayerPart(px, py, pz, yawDeg, 0.17f, 0.38f, -stride, 0.12f, 0.38f, 0.13f, bodyR * 0.8f, bodyG * 0.8f, bodyB * 0.8f, accentR, accentG, accentB, 0.05f)

        // Armored Torso
        drawPlayerPart(px, py, pz, yawDeg, 0f, 1.02f, 0f, 0.30f, 0.34f, 0.20f, bodyR, bodyG, bodyB, accentR, accentG, accentB, 0.22f)

        // Head / Helmet + Glowing Visor
        drawPlayerPart(px, py, pz, yawDeg, 0f, 1.54f, 0f, 0.19f, 0.19f, 0.19f, bodyR * 1.15f, bodyG * 1.15f, bodyB * 1.15f, accentR, accentG, accentB, 0.15f)
        drawPlayerPart(px, py, pz, yawDeg, 0f, 1.56f, -0.16f, 0.15f, 0.06f, 0.06f, accentR, accentG, accentB, accentR, accentG, accentB, 0.95f)

        // Weapon Barrel held on right side
        drawPlayerPart(px, py, pz, yawDeg, 0.28f, 1.08f, -0.35f, 0.06f, 0.07f, 0.38f, 0.12f, 0.14f, 0.18f, accentR, accentG, accentB, 0.35f)

        // Muzzle flash on remote operator
        if (p.muzzleFlashTimer > 0f) {
            drawPlayerPart(px, py, pz, yawDeg, 0.28f, 1.08f, -0.82f, 0.12f, 0.12f, 0.12f, 1.0f, 0.92f, 0.4f, 1.0f, 0.95f, 0.5f, 1.0f)
        }

        // Billboarded Floating Health Bar above head
        val billYawDeg = -Math.toDegrees(atan2((camX - px).toDouble(), (camZ - pz).toDouble())).toFloat()
        val hpFrac = (p.hp / 100f).coerceIn(0f, 1f)
        // Dark background bar
        drawPlayerPart(px, py, pz, billYawDeg, 0f, 1.98f, 0f, 0.48f, 0.055f, 0.02f, 0.05f, 0.07f, 0.12f, 0.05f, 0.07f, 0.12f, 0.2f)
        if (hpFrac > 0.01f) {
            val barHalfW = 0.46f * hpFrac
            val offsetX = -(0.46f - barHalfW)
            drawPlayerPart(px, py, pz, billYawDeg, offsetX, 1.98f, 0.015f, barHalfW, 0.042f, 0.02f, accentR, accentG, accentB, accentR, accentG, accentB, 0.95f)
        }
    }

    private fun drawFirstPersonWeapon(local: PlayerState, recoil: Float, timeSec: Float) {
        val weapon = if (useLocalLookOverride) localWeaponOverride else local.weapon
        val speed = sqrt(local.vx * local.vx + local.vz * local.vz)
        val swayX = if (speed > 0.4f) cos(localWalkPhase) * 0.018f else sin(timeSec * 1.8f) * 0.004f
        val swayY = if (speed > 0.4f) sin(localWalkPhase * 2f) * 0.018f else cos(timeSec * 1.8f) * 0.004f
        val reloadDip = if (local.reloading) -sin(local.reloadProgress * PI.toFloat()) * 0.24f else 0f
        val kickZ = recoil * 0.10f
        val kickPitch = recoil * 6f

        val (tr, tg, tb) = when (weapon) {
            WeaponType.PULSE_RIFLE -> Triple(0.0f, 0.90f, 1.0f)
            WeaponType.SCATTERGUN -> Triple(1.0f, 0.62f, 0.15f)
            WeaponType.RAIL_LANCE -> Triple(0.85f, 0.96f, 1.0f)
        }

        // Camera space = identity view matrix!
        val savedView = viewMatrix.copyOf()
        Matrix.setIdentityM(viewMatrix, 0)

        // Main receiver body
        val len = when (weapon) {
            WeaponType.PULSE_RIFLE -> 0.34f
            WeaponType.SCATTERGUN -> 0.28f
            WeaponType.RAIL_LANCE -> 0.44f
        }
        val width = if (weapon == WeaponType.SCATTERGUN) 0.068f else 0.052f

        // Body
        drawViewmodelBox(
            0.26f + swayX, -0.24f + swayY + reloadDip, -0.52f + kickZ,
            width, 0.075f, len, kickPitch,
            0.14f, 0.18f, 0.26f, tr, tg, tb, 0.25f
        )
        // Glowing rail / energy core strip on top
        drawViewmodelBox(
            0.26f + swayX, -0.175f + swayY + reloadDip, -0.56f + kickZ,
            width * 0.45f, 0.018f, len * 0.85f, kickPitch,
            tr, tg, tb, tr, tg, tb, 0.92f
        )
        // Barrel shroud
        drawViewmodelBox(
            0.26f + swayX, -0.22f + swayY + reloadDip, -0.52f - len * 0.8f + kickZ,
            width * 0.55f, 0.04f, len * 0.42f, kickPitch,
            0.09f, 0.12f, 0.18f, tr, tg, tb, 0.15f
        )

        // Muzzle flash
        if (recoil > 0.62f) {
            drawViewmodelBox(
                0.26f + swayX, -0.21f + swayY, -0.96f,
                0.08f, 0.08f, 0.08f, 45f,
                1.0f, 0.95f, 0.55f, 1.0f, 0.95f, 0.55f, 1.0f
            )
        }

        System.arraycopy(savedView, 0, viewMatrix, 0, 16)
    }

    private fun drawViewmodelBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        pitchDeg: Float,
        r: Float, g: Float, b: Float,
        tr: Float, tg: Float, tb: Float,
        emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawLitCube(r, g, b, tr, tg, tb, emissive)
    }

    private fun drawPlayerPart(
        px: Float, py: Float, pz: Float, yawDeg: Float,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        tr: Float, tg: Float, tb: Float,
        emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawLitCube(r, g, b, tr, tg, tb, emissive)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rotYDeg: Float,
        r: Float, g: Float, b: Float,
        tr: Float, tg: Float, tb: Float,
        emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotYDeg != 0f) Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawLitCube(r, g, b, tr, tg, tb, emissive)
    }

    private fun drawOrientedBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rotYDeg: Float,
        r: Float, g: Float, b: Float,
        emissive: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawLitCube(r, g, b, r, g, b, emissive)
    }

    private fun drawLitCube(
        r: Float, g: Float, b: Float,
        tr: Float, tg: Float, tb: Float,
        emissive: Float
    ) {
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES20.glUniformMatrix4fv(litMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litModelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(litColorHandle, r, g, b)
        GLES20.glUniform3f(litTrimColorHandle, tr, tg, tb)
        GLES20.glUniform1f(litEmissiveHandle, emissive)

        unitCubeBuf.position(0)
        GLES20.glEnableVertexAttribArray(litPosHandle)
        GLES20.glVertexAttribPointer(litPosHandle, 3, GLES20.GL_FLOAT, false, 24, unitCubeBuf)

        unitCubeBuf.position(3)
        GLES20.glEnableVertexAttribArray(litNormalHandle)
        GLES20.glVertexAttribPointer(litNormalHandle, 3, GLES20.GL_FLOAT, false, 24, unitCubeBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(litPosHandle)
        GLES20.glDisableVertexAttribArray(litNormalHandle)
    }

    private fun drawDiamond(
        x: Float, y: Float, z: Float,
        scale: Float, rotYDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, scale, scale * 1.35f, scale)

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES20.glUniformMatrix4fv(litMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litModelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(litColorHandle, r, g, b)
        GLES20.glUniform3f(litTrimColorHandle, 1f, 1f, 1f)
        GLES20.glUniform1f(litEmissiveHandle, 0.85f)

        diamondBuf.position(0)
        GLES20.glEnableVertexAttribArray(litPosHandle)
        GLES20.glVertexAttribPointer(litPosHandle, 3, GLES20.GL_FLOAT, false, 24, diamondBuf)

        diamondBuf.position(3)
        GLES20.glEnableVertexAttribArray(litNormalHandle)
        GLES20.glVertexAttribPointer(litNormalHandle, 3, GLES20.GL_FLOAT, false, 24, diamondBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 24)
        GLES20.glDisableVertexAttribArray(litPosHandle)
        GLES20.glDisableVertexAttribArray(litNormalHandle)
    }

    private fun buildProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    companion object {
        private const val LIT_VERT = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vWorldNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);
                vLocalPos = aPos;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val LIT_FRAG = """
            precision mediump float;
            uniform vec3 uColor;
            uniform vec3 uTrimColor;
            uniform float uEmissive;
            uniform vec3 uCamPos;
            uniform vec3 uFogColor;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;
            void main() {
                vec3 n = normalize(vWorldNormal);
                vec3 lightDir = normalize(vec3(0.45, 0.85, 0.35));
                float diff = max(dot(n, lightDir), 0.0);
                float fill = max(dot(n, normalize(vec3(-0.6, 0.3, -0.5))), 0.0) * 0.32;
                float ambient = 0.28;
                float lighting = ambient + diff * 0.72 + fill;

                // Subtle glowing neon edge trim on box faces
                float edgeX = abs(vLocalPos.x);
                float edgeY = abs(vLocalPos.y);
                float edgeZ = abs(vLocalPos.z);
                float maxEdge = max(max(min(edgeX, edgeY), min(edgeY, edgeZ)), min(edgeX, edgeZ));
                float trimMask = smoothstep(0.88, 0.97, maxEdge) * uEmissive;

                vec3 baseLit = uColor * lighting + uTrimColor * trimMask + uColor * (uEmissive * 0.55);

                float dist = length(vWorldPos - uCamPos);
                float fogFactor = clamp((dist - 18.0) / 52.0, 0.0, 0.88);
                vec3 finalColor = mix(baseLit, uFogColor, fogFactor);
                gl_FragColor = vec4(finalColor, 1.0);
            }
        """

        private const val FLOOR_VERT = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            varying vec3 vWorldPos;
            void main() {
                vWorldPos = aPos;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FLOOR_FRAG = """
            precision mediump float;
            uniform vec3 uGridColor;
            uniform vec3 uBaseColor;
            uniform vec3 uFogColor;
            uniform vec3 uCamPos;
            varying vec3 vWorldPos;
            void main() {
                vec2 coord = vWorldPos.xz * 0.5;
                vec2 grid = abs(fract(coord - 0.5) - 0.5) / 0.035;
                float line = 1.0 - min(min(grid.x, grid.y), 1.0);

                vec2 majorCoord = vWorldPos.xz * 0.125;
                vec2 majorGrid = abs(fract(majorCoord - 0.5) - 0.5) / 0.025;
                float majorLine = 1.0 - min(min(majorGrid.x, majorGrid.y), 1.0);

                float dist = length(vWorldPos - uCamPos);
                float gridFade = clamp(1.0 - dist / 46.0, 0.08, 1.0);
                vec3 col = uBaseColor + uGridColor * (line * 0.22 + majorLine * 0.45) * gridFade;

                float fogFactor = clamp((dist - 16.0) / 50.0, 0.0, 0.92);
                gl_FragColor = vec4(mix(col, uFogColor, fogFactor), 1.0);
            }
        """

        private val FLOOR_QUAD_DATA = floatArrayOf(
            -40f, 0f, -40f,
            -40f, 0f,  40f,
             40f, 0f,  40f,
            -40f, 0f, -40f,
             40f, 0f,  40f,
             40f, 0f, -40f
        )

        // Unit cube [-1, 1] with normals (36 vertices, 6 floats per vertex)
        private val UNIT_CUBE_DATA = floatArrayOf(
            // Front (+Z)
            -1f, -1f,  1f,  0f,  0f,  1f,
             1f, -1f,  1f,  0f,  0f,  1f,
             1f,  1f,  1f,  0f,  0f,  1f,
            -1f, -1f,  1f,  0f,  0f,  1f,
             1f,  1f,  1f,  0f,  0f,  1f,
            -1f,  1f,  1f,  0f,  0f,  1f,
            // Back (-Z)
             1f, -1f, -1f,  0f,  0f, -1f,
            -1f, -1f, -1f,  0f,  0f, -1f,
            -1f,  1f, -1f,  0f,  0f, -1f,
             1f, -1f, -1f,  0f,  0f, -1f,
            -1f,  1f, -1f,  0f,  0f, -1f,
             1f,  1f, -1f,  0f,  0f, -1f,
            // Left (-X)
            -1f, -1f, -1f, -1f,  0f,  0f,
            -1f, -1f,  1f, -1f,  0f,  0f,
            -1f,  1f,  1f, -1f,  0f,  0f,
            -1f, -1f, -1f, -1f,  0f,  0f,
            -1f,  1f,  1f, -1f,  0f,  0f,
            -1f,  1f, -1f, -1f,  0f,  0f,
            // Right (+X)
             1f, -1f,  1f,  1f,  0f,  0f,
             1f, -1f, -1f,  1f,  0f,  0f,
             1f,  1f, -1f,  1f,  0f,  0f,
             1f, -1f,  1f,  1f,  0f,  0f,
             1f,  1f, -1f,  1f,  0f,  0f,
             1f,  1f,  1f,  1f,  0f,  0f,
            // Top (+Y)
            -1f,  1f,  1f,  0f,  1f,  0f,
             1f,  1f,  1f,  0f,  1f,  0f,
             1f,  1f, -1f,  0f,  1f,  0f,
            -1f,  1f,  1f,  0f,  1f,  0f,
             1f,  1f, -1f,  0f,  1f,  0f,
            -1f,  1f, -1f,  0f,  1f,  0f,
            // Bottom (-Y)
            -1f, -1f, -1f,  0f, -1f,  0f,
             1f, -1f, -1f,  0f, -1f,  0f,
             1f, -1f,  1f,  0f, -1f,  0f,
            -1f, -1f, -1f,  0f, -1f,  0f,
             1f, -1f,  1f,  0f, -1f,  0f,
            -1f, -1f,  1f,  0f, -1f,  0f
        )

        // Octahedron (24 vertices, pos + normal)
        private val DIAMOND_DATA = floatArrayOf(
            // Top 4 faces
             0f,  1f,  0f,  0.5f, 0.5f,  0.5f,  -1f, 0f,  1f,  0.5f, 0.5f,  0.5f,   1f, 0f,  1f,  0.5f, 0.5f,  0.5f,
             0f,  1f,  0f,  0.5f, 0.5f, -0.5f,   1f, 0f,  1f,  0.5f, 0.5f, -0.5f,   1f, 0f, -1f,  0.5f, 0.5f, -0.5f,
             0f,  1f,  0f, -0.5f, 0.5f, -0.5f,   1f, 0f, -1f, -0.5f, 0.5f, -0.5f,  -1f, 0f, -1f, -0.5f, 0.5f, -0.5f,
             0f,  1f,  0f, -0.5f, 0.5f,  0.5f,  -1f, 0f, -1f, -0.5f, 0.5f,  0.5f,  -1f, 0f,  1f, -0.5f, 0.5f,  0.5f,
            // Bottom 4 faces
             0f, -1f,  0f,  0.5f,-0.5f,  0.5f,   1f, 0f,  1f,  0.5f,-0.5f,  0.5f,  -1f, 0f,  1f,  0.5f,-0.5f,  0.5f,
             0f, -1f,  0f,  0.5f,-0.5f, -0.5f,   1f, 0f, -1f,  0.5f,-0.5f, -0.5f,   1f, 0f,  1f,  0.5f,-0.5f, -0.5f,
             0f, -1f,  0f, -0.5f,-0.5f, -0.5f,  -1f, 0f, -1f, -0.5f,-0.5f, -0.5f,   1f, 0f, -1f, -0.5f,-0.5f, -0.5f,
             0f, -1f,  0f, -0.5f,-0.5f,  0.5f,  -1f, 0f,  1f, -0.5f,-0.5f,  0.5f,  -1f, 0f, -1f, -0.5f,-0.5f,  0.5f
        )
    }
}
