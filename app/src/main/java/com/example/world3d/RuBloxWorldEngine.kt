package com.example.world3d

import com.example.avatar3d.AnimationState
import com.example.avatar3d.AnimatorSnapshot
import com.example.avatar3d.AvatarAnimator
import com.example.avatar3d.RbxKeyframeSequence
import com.example.data.model.AvatarType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class WorldStepSnapshot(
    val animatorSnapshot: AnimatorSnapshot,
    val avatarX: Float,
    val avatarY: Float, // rootWorldY = feetY - rigFloorY
    val avatarZ: Float,
    val feetY: Float,
    val shadowFloorY: Float,
    val avatarYawDeg: Float,
    val isGrounded: Boolean,
    val activeState: AnimationState,
    val activeRbxAssetId: String?,
)

/**
 * Pure-Kotlin 3D character controller & physics engine for RuBlox's own world renderer:
 * - Camera-relative analog thumbstick movement (`Walk` <-> `Run` <-> `Idle`)
 * - Gravity + Jump + AABB platform & wall collision (`CanCollide` parts + step-up)
 * - Automatic Animator state transitions + `rbxassetid://` emote playback overlay
 * - Void detection & clean SpawnLocation respawn
 */
class RuBloxWorldEngine(
    initialScene: WorldSceneData,
    initialRigType: AvatarType = AvatarType.R15,
    initialRigFloorY: Float = -3.02f,
) {
    private var scene: WorldSceneData = initialScene
    private var rigType: AvatarType = initialRigType
    private var rigFloorY: Float = initialRigFloorY

    private val animator = AvatarAnimator(rigType = initialRigType, initialState = AnimationState.IDLE)

    var feetY: Float = initialScene.spawnY
        private set
    var avatarX: Float = initialScene.spawnX
        private set
    var avatarZ: Float = initialScene.spawnZ
        private set
    var velY: Float = 0f
        private set
    var isGrounded: Boolean = true
        private set
    var avatarYawDeg: Float = 0f
        private set
    var shadowFloorY: Float = 0f
        private set

    private var lastSolidGroundY: Float = initialScene.spawnY
    private var coyoteTimer: Float = 0f

    fun setScene(newScene: WorldSceneData) {
        if (newScene.placeId == scene.placeId && newScene.parts.size == scene.parts.size && newScene.loadedFromPlaceXml == scene.loadedFromPlaceXml) {
            scene = newScene
            return
        }
        scene = newScene
        respawn()
    }

    fun setRig(type: AvatarType, floorY: Float) {
        rigType = type
        rigFloorY = floorY
        animator.setRigType(type)
    }

    fun playEmote(sequence: RbxKeyframeSequence) {
        animator.playActionSequence(sequence, fadeTimeSeconds = 0.16f)
    }

    fun stopEmote() {
        animator.stopAction(fadeTimeSeconds = 0.18f)
    }

    fun respawn() {
        avatarX = scene.spawnX
        feetY = scene.spawnY + 0.5f
        avatarZ = scene.spawnZ
        velY = 0f
        isGrounded = false
        coyoteTimer = 0f
        avatarYawDeg = 0f
        animator.stopAction(0.05f)
        animator.play(AnimationState.IDLE, blendTimeSeconds = 0.1f, force = true)
    }

    fun step(
        dtSeconds: Float,
        inputMoveX: Float,
        inputMoveY: Float,
        cameraYawDeg: Float,
        jumpPressed: Boolean,
    ): WorldStepSnapshot {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)

        val rawMag = hypot(inputMoveX, inputMoveY)
        val clampedMag = rawMag.coerceIn(0f, 1f)
        val normX = if (rawMag > 1e-4f) inputMoveX / rawMag else 0f
        val normY = if (rawMag > 1e-4f) inputMoveY / rawMag else 0f

        // Camera forward on XZ plane when camera is offset by (sin(camYaw), cos(camYaw))
        val camRad = (cameraYawDeg * PI / 180.0).toFloat()
        val fwdX = -sin(camRad)
        val fwdZ = -cos(camRad)
        val rightX = cos(camRad)
        val rightZ = -sin(camRad)

        val worldDirX = rightX * normX + fwdX * normY
        val worldDirZ = rightZ * normX + fwdZ * normY

        val maxSpeed = 16.5f // standard Roblox WalkSpeed = 16 studs/s
        val speed = if (clampedMag > 0.08f) maxSpeed * clampedMag else 0f

        if (speed > 0.05f) {
            val targetYaw = (atan2(worldDirX, worldDirZ) * 180.0 / PI).toFloat()
            avatarYawDeg = turnTowards(avatarYawDeg, targetYaw, dt * 720f)

            val nextX = avatarX + worldDirX * speed * dt
            if (!collidesHorizontally(nextX, feetY, avatarZ)) {
                avatarX = nextX
            }
            val nextZ = avatarZ + worldDirZ * speed * dt
            if (!collidesHorizontally(avatarX, feetY, nextZ)) {
                avatarZ = nextZ
            }
        }

        if (isGrounded) {
            coyoteTimer = 0.12f
        } else {
            coyoteTimer = (coyoteTimer - dt).coerceAtLeast(0f)
        }

        if (jumpPressed && (isGrounded || coyoteTimer > 0f)) {
            velY = 24.5f
            isGrounded = false
            coyoteTimer = 0f
        }

        // Apply gravity & vertical surface support
        velY = (velY - 58f * dt).coerceAtLeast(-75f)
        val candidateY = feetY + velY * dt

        val supportY = findHighestSupportBelow(
            x = avatarX,
            z = avatarZ,
            maxFeetY = (feetY + 1.05f).coerceAtLeast(candidateY + 0.5f),
        )

        if (supportY != null && candidateY <= supportY && velY <= 2.5f) {
            feetY = supportY
            velY = 0f
            isGrounded = true
            lastSolidGroundY = supportY
        } else {
            feetY = candidateY
            isGrounded = false
        }

        shadowFloorY = findHighestSupportBelow(avatarX, avatarZ, feetY + 0.25f) ?: (feetY - 12f)

        // Void respawn guard
        if (feetY < -28f) {
            respawn()
        }

        // Drive Animator state automatically from real movement/air state
        val desiredState = when {
            !isGrounded && velY > 2.2f -> AnimationState.JUMP
            !isGrounded -> AnimationState.FALL
            clampedMag >= 0.72f -> AnimationState.RUN
            clampedMag >= 0.10f -> AnimationState.WALK
            else -> AnimationState.IDLE
        }
        animator.play(desiredState, blendTimeSeconds = 0.16f, force = true)
        animator.speed = when (desiredState) {
            AnimationState.WALK -> (0.7f + clampedMag * 0.7f)
            AnimationState.RUN -> (0.85f + clampedMag * 0.35f)
            else -> 1.0f
        }

        val animSnapshot = animator.update(dt)
        val worldRootY = feetY - rigFloorY

        return WorldStepSnapshot(
            animatorSnapshot = animSnapshot,
            avatarX = avatarX,
            avatarY = worldRootY,
            avatarZ = avatarZ,
            feetY = feetY,
            shadowFloorY = shadowFloorY,
            avatarYawDeg = avatarYawDeg,
            isGrounded = isGrounded,
            activeState = animSnapshot.activeState,
            activeRbxAssetId = animSnapshot.activeRbxAssetId,
        )
    }

    private fun collidesHorizontally(x: Float, fY: Float, z: Float): Boolean {
        val radius = 0.85f
        val bodyBottom = fY + 1.08f // allows stepping cleanly onto stairs / 1-stud ledges
        val bodyTop = fY + 5.2f
        for (p in scene.parts) {
            if (!p.canCollide) continue
            val pBottom = p.py - p.sy * 0.5f
            val pTop = p.py + p.sy * 0.5f
            if (pTop <= bodyBottom || pBottom >= bodyTop) continue
            val halfX = p.sx * 0.5f + radius
            val halfZ = p.sz * 0.5f + radius
            if (abs(x - p.px) < halfX && abs(z - p.pz) < halfZ) {
                return true
            }
        }
        return false
    }

    private fun findHighestSupportBelow(x: Float, z: Float, maxFeetY: Float): Float? {
        var bestTop: Float? = null
        val footRadius = 0.68f
        for (p in scene.parts) {
            if (!p.canCollide) continue
            val halfX = p.sx * 0.5f + footRadius
            val halfZ = p.sz * 0.5f + footRadius
            if (abs(x - p.px) <= halfX && abs(z - p.pz) <= halfZ) {
                val topY = p.py + p.sy * 0.5f
                if (topY <= maxFeetY && (bestTop == null || topY > bestTop)) {
                    bestTop = topY
                }
            }
        }
        return bestTop
    }

    private fun turnTowards(currentDeg: Float, targetDeg: Float, maxStepDeg: Float): Float {
        var diff = (targetDeg - currentDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return if (abs(diff) <= maxStepDeg) targetDeg else currentDeg + diff.coerceIn(-maxStepDeg, maxStepDeg)
    }
}
