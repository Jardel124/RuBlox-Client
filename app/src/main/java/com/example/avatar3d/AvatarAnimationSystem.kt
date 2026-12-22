package com.example.avatar3d

import com.example.data.model.AvatarType
import kotlin.math.PI
import kotlin.math.abs

enum class AnimationState(val displayName: String) {
    IDLE("Idle"),
    WALK("Andar"),
    RUN("Correr"),
    JUMP("Pular"),
    FALL("Queda"),
}

enum class AnimationPriority(val level: Int) {
    CORE(0),
    IDLE(1),
    MOVEMENT(2),
    ACTION(3),
}

/**
 * Local joint pose applied to `Motor6D.Transform`.
 * Angles are in radians (matching Roblox Pose / CFrame.Angles semantics).
 */
data class JointPose(
    val rx: Float = 0f,
    val ry: Float = 0f,
    val rz: Float = 0f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val tz: Float = 0f,
) {
    fun lerp(target: JointPose, t: Float): JointPose {
        val f = t.coerceIn(0f, 1f)
        return JointPose(
            rx = rx + (target.rx - rx) * f,
            ry = ry + (target.ry - ry) * f,
            rz = rz + (target.rz - rz) * f,
            tx = tx + (target.tx - tx) * f,
            ty = ty + (target.ty - ty) * f,
            tz = tz + (target.tz - tz) * f,
        )
    }

    fun toMatrix(): FloatArray = Mat4.fromTranslationEuler(tx, ty, tz, rx, ry, rz)

    companion object {
        val IDENTITY = JointPose()
    }
}

data class Keyframe(
    val time: Float,
    val poses: Map<String, JointPose>,
    val rootOffsetY: Float = 0f,
    val rootPitch: Float = 0f,
)

data class AnimationClip(
    val name: String,
    val state: AnimationState,
    val rigType: AvatarType,
    val priority: AnimationPriority,
    val duration: Float,
    val looped: Boolean,
    val keyframes: List<Keyframe>,
) {
    fun sample(timeSeconds: Float): Pair<Map<String, JointPose>, Pair<Float, Float>> {
        if (keyframes.isEmpty()) return emptyMap<String, JointPose>() to (0f to 0f)
        val t = if (looped && duration > 0f) {
            val m = timeSeconds % duration
            if (m < 0f) m + duration else m
        } else {
            timeSeconds.coerceIn(0f, duration)
        }

        if (keyframes.size == 1) {
            val k = keyframes[0]
            return k.poses to (k.rootOffsetY to k.rootPitch)
        }

        var k0 = keyframes.first()
        var k1 = keyframes.last()
        for (i in 0 until keyframes.size - 1) {
            val a = keyframes[i]
            val b = keyframes[i + 1]
            if (t >= a.time && t <= b.time) {
                k0 = a
                k1 = b
                break
            }
        }
        val span = (k1.time - k0.time).coerceAtLeast(1e-4f)
        // Smoothstep easing for natural limb acceleration/deceleration
        val rawAlpha = ((t - k0.time) / span).coerceIn(0f, 1f)
        val alpha = rawAlpha * rawAlpha * (3f - 2f * rawAlpha)

        val allJoints = HashSet<String>(k0.poses.size + k1.poses.size)
        allJoints.addAll(k0.poses.keys)
        allJoints.addAll(k1.poses.keys)

        val out = HashMap<String, JointPose>(allJoints.size)
        for (joint in allJoints) {
            val p0 = k0.poses[joint] ?: JointPose.IDENTITY
            val p1 = k1.poses[joint] ?: JointPose.IDENTITY
            out[joint] = p0.lerp(p1, alpha)
        }
        val rootY = k0.rootOffsetY + (k1.rootOffsetY - k0.rootOffsetY) * alpha
        val rootPitch = k0.rootPitch + (k1.rootPitch - k0.rootPitch) * alpha
        return out to (rootY to rootPitch)
    }
}

data class AnimatorSnapshot(
    val jointTransforms: Map<String, FloatArray>,
    val rootTransform: FloatArray,
    val activeState: AnimationState,
    val activePriority: AnimationPriority,
    val blendFactor: Float,
    val isPlaying: Boolean,
    val activeRbxAssetId: String? = null,
    val isActionPlaying: Boolean = false,
)

/**
 * Real Roblox-compatible animation library with separate keyframe tracks for
 * R6 (6 parts / 5 joints) and R15 (15 parts / 15 joints) covering
 * Idle, Walk, Run, Jump, and Fall.
 */
object RobloxAnimationLibrary {

    private fun deg(d: Float): Float = (d * PI / 180.0).toFloat()

    fun clipFor(rigType: AvatarType, state: AnimationState): AnimationClip =
        if (rigType == AvatarType.R6) r6Clip(state) else r15Clip(state)

    private fun r6Clip(state: AnimationState): AnimationClip = when (state) {
        AnimationState.IDLE -> AnimationClip(
            name = "R6_Idle",
            state = state,
            rigType = AvatarType.R6,
            priority = AnimationPriority.IDLE,
            duration = 2.6f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(0f), ry = deg(-2f)),
                        "Left Shoulder" to JointPose(rx = deg(2f), rz = deg(-4f)),
                        "Right Shoulder" to JointPose(rx = deg(-2f), rz = deg(4f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0f,
                ),
                Keyframe(
                    1.3f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(-2.5f), ry = deg(4f)),
                        "Left Shoulder" to JointPose(rx = deg(-4f), rz = deg(-7f)),
                        "Right Shoulder" to JointPose(rx = deg(4f), rz = deg(7f)),
                        "Left Hip" to JointPose(rx = deg(1.5f)),
                        "Right Hip" to JointPose(rx = deg(-1.5f)),
                    ),
                    rootOffsetY = 0.04f,
                ),
                Keyframe(
                    2.6f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(0f), ry = deg(-2f)),
                        "Left Shoulder" to JointPose(rx = deg(2f), rz = deg(-4f)),
                        "Right Shoulder" to JointPose(rx = deg(-2f), rz = deg(4f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0f,
                ),
            ),
        )

        AnimationState.WALK -> AnimationClip(
            name = "R6_Walk",
            state = state,
            rigType = AvatarType.R6,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.90f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(2f), ry = deg(-3f)),
                        "Left Shoulder" to JointPose(rx = deg(34f), rz = deg(-3f)),
                        "Right Shoulder" to JointPose(rx = deg(-34f), rz = deg(3f)),
                        "Left Hip" to JointPose(rx = deg(-32f)),
                        "Right Hip" to JointPose(rx = deg(32f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
                Keyframe(
                    0.225f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(0f), ry = deg(0f)),
                        "Left Shoulder" to JointPose(rx = deg(0f), rz = deg(-4f)),
                        "Right Shoulder" to JointPose(rx = deg(0f), rz = deg(4f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0.09f,
                ),
                Keyframe(
                    0.45f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(2f), ry = deg(3f)),
                        "Left Shoulder" to JointPose(rx = deg(-34f), rz = deg(-3f)),
                        "Right Shoulder" to JointPose(rx = deg(34f), rz = deg(3f)),
                        "Left Hip" to JointPose(rx = deg(32f)),
                        "Right Hip" to JointPose(rx = deg(-32f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
                Keyframe(
                    0.675f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(0f), ry = deg(0f)),
                        "Left Shoulder" to JointPose(rx = deg(0f), rz = deg(-4f)),
                        "Right Shoulder" to JointPose(rx = deg(0f), rz = deg(4f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0.09f,
                ),
                Keyframe(
                    0.90f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(2f), ry = deg(-3f)),
                        "Left Shoulder" to JointPose(rx = deg(34f), rz = deg(-3f)),
                        "Right Shoulder" to JointPose(rx = deg(-34f), rz = deg(3f)),
                        "Left Hip" to JointPose(rx = deg(-32f)),
                        "Right Hip" to JointPose(rx = deg(32f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
            ),
        )

        AnimationState.RUN -> AnimationClip(
            name = "R6_Run",
            state = state,
            rigType = AvatarType.R6,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.58f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(-10f), ry = deg(-6f)),
                        "Neck" to JointPose(rx = deg(8f), ry = deg(6f)),
                        "Left Shoulder" to JointPose(rx = deg(58f), rz = deg(-6f)),
                        "Right Shoulder" to JointPose(rx = deg(-58f), rz = deg(6f)),
                        "Left Hip" to JointPose(rx = deg(-52f)),
                        "Right Hip" to JointPose(rx = deg(52f)),
                    ),
                    rootOffsetY = 0.02f,
                ),
                Keyframe(
                    0.145f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(-10f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(8f), ry = deg(0f)),
                        "Left Shoulder" to JointPose(rx = deg(0f), rz = deg(-6f)),
                        "Right Shoulder" to JointPose(rx = deg(0f), rz = deg(6f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0.16f,
                ),
                Keyframe(
                    0.29f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(-10f), ry = deg(6f)),
                        "Neck" to JointPose(rx = deg(8f), ry = deg(-6f)),
                        "Left Shoulder" to JointPose(rx = deg(-58f), rz = deg(-6f)),
                        "Right Shoulder" to JointPose(rx = deg(58f), rz = deg(6f)),
                        "Left Hip" to JointPose(rx = deg(52f)),
                        "Right Hip" to JointPose(rx = deg(-52f)),
                    ),
                    rootOffsetY = 0.02f,
                ),
                Keyframe(
                    0.435f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(-10f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(8f), ry = deg(0f)),
                        "Left Shoulder" to JointPose(rx = deg(0f), rz = deg(-6f)),
                        "Right Shoulder" to JointPose(rx = deg(0f), rz = deg(6f)),
                        "Left Hip" to JointPose(rx = deg(0f)),
                        "Right Hip" to JointPose(rx = deg(0f)),
                    ),
                    rootOffsetY = 0.16f,
                ),
                Keyframe(
                    0.58f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(-10f), ry = deg(-6f)),
                        "Neck" to JointPose(rx = deg(8f), ry = deg(6f)),
                        "Left Shoulder" to JointPose(rx = deg(58f), rz = deg(-6f)),
                        "Right Shoulder" to JointPose(rx = deg(-58f), rz = deg(6f)),
                        "Left Hip" to JointPose(rx = deg(-52f)),
                        "Right Hip" to JointPose(rx = deg(52f)),
                    ),
                    rootOffsetY = 0.02f,
                ),
            ),
        )

        AnimationState.JUMP -> AnimationClip(
            name = "R6_Jump",
            state = state,
            rigType = AvatarType.R6,
            priority = AnimationPriority.ACTION,
            duration = 0.65f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(6f)),
                        "Left Shoulder" to JointPose(rx = deg(110f), rz = deg(-14f)),
                        "Right Shoulder" to JointPose(rx = deg(110f), rz = deg(14f)),
                        "Left Hip" to JointPose(rx = deg(-18f)),
                        "Right Hip" to JointPose(rx = deg(16f)),
                    ),
                    rootOffsetY = 0.25f,
                ),
                Keyframe(
                    0.32f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(10f)),
                        "Left Shoulder" to JointPose(rx = deg(138f), rz = deg(-18f)),
                        "Right Shoulder" to JointPose(rx = deg(138f), rz = deg(18f)),
                        "Left Hip" to JointPose(rx = deg(-10f)),
                        "Right Hip" to JointPose(rx = deg(22f)),
                    ),
                    rootOffsetY = 0.52f,
                ),
                Keyframe(
                    0.65f,
                    mapOf(
                        "Neck" to JointPose(rx = deg(6f)),
                        "Left Shoulder" to JointPose(rx = deg(110f), rz = deg(-14f)),
                        "Right Shoulder" to JointPose(rx = deg(110f), rz = deg(14f)),
                        "Left Hip" to JointPose(rx = deg(-18f)),
                        "Right Hip" to JointPose(rx = deg(16f)),
                    ),
                    rootOffsetY = 0.25f,
                ),
            ),
        )

        AnimationState.FALL -> AnimationClip(
            name = "R6_Fall",
            state = state,
            rigType = AvatarType.R6,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.72f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(8f)),
                        "Neck" to JointPose(rx = deg(-10f)),
                        "Left Shoulder" to JointPose(rx = deg(120f), rz = deg(-28f)),
                        "Right Shoulder" to JointPose(rx = deg(105f), rz = deg(24f)),
                        "Left Hip" to JointPose(rx = deg(-24f)),
                        "Right Hip" to JointPose(rx = deg(12f)),
                    ),
                    rootOffsetY = 0.12f,
                ),
                Keyframe(
                    0.36f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(6f)),
                        "Neck" to JointPose(rx = deg(-8f)),
                        "Left Shoulder" to JointPose(rx = deg(102f), rz = deg(-24f)),
                        "Right Shoulder" to JointPose(rx = deg(122f), rz = deg(28f)),
                        "Left Hip" to JointPose(rx = deg(10f)),
                        "Right Hip" to JointPose(rx = deg(-22f)),
                    ),
                    rootOffsetY = 0.20f,
                ),
                Keyframe(
                    0.72f,
                    mapOf(
                        "RootJoint" to JointPose(rx = deg(8f)),
                        "Neck" to JointPose(rx = deg(-10f)),
                        "Left Shoulder" to JointPose(rx = deg(120f), rz = deg(-28f)),
                        "Right Shoulder" to JointPose(rx = deg(105f), rz = deg(24f)),
                        "Left Hip" to JointPose(rx = deg(-24f)),
                        "Right Hip" to JointPose(rx = deg(12f)),
                    ),
                    rootOffsetY = 0.12f,
                ),
            ),
        )
    }

    private fun r15Clip(state: AnimationState): AnimationClip = when (state) {
        AnimationState.IDLE -> AnimationClip(
            name = "R15_Idle",
            state = state,
            rigType = AvatarType.R15,
            priority = AnimationPriority.IDLE,
            duration = 2.8f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(0f), ry = deg(-2f)),
                        "Neck" to JointPose(rx = deg(1f), ry = deg(2f)),
                        "LeftShoulder" to JointPose(rx = deg(3f), rz = deg(-6f)),
                        "LeftElbow" to JointPose(rx = deg(10f)),
                        "RightShoulder" to JointPose(rx = deg(-2f), rz = deg(6f)),
                        "RightElbow" to JointPose(rx = deg(10f)),
                        "LeftHip" to JointPose(rx = deg(-2f)),
                        "LeftKnee" to JointPose(rx = deg(-4f)),
                        "RightHip" to JointPose(rx = deg(2f)),
                        "RightKnee" to JointPose(rx = deg(-2f)),
                    ),
                    rootOffsetY = 0f,
                ),
                Keyframe(
                    1.4f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-2.5f), ry = deg(3f)),
                        "Neck" to JointPose(rx = deg(3f), ry = deg(-3f)),
                        "LeftShoulder" to JointPose(rx = deg(-3f), rz = deg(-10f)),
                        "LeftElbow" to JointPose(rx = deg(16f)),
                        "RightShoulder" to JointPose(rx = deg(3f), rz = deg(10f)),
                        "RightElbow" to JointPose(rx = deg(16f)),
                        "LeftHip" to JointPose(rx = deg(2f)),
                        "LeftKnee" to JointPose(rx = deg(-6f)),
                        "RightHip" to JointPose(rx = deg(-2f)),
                        "RightKnee" to JointPose(rx = deg(-4f)),
                    ),
                    rootOffsetY = 0.045f,
                ),
                Keyframe(
                    2.8f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(0f), ry = deg(-2f)),
                        "Neck" to JointPose(rx = deg(1f), ry = deg(2f)),
                        "LeftShoulder" to JointPose(rx = deg(3f), rz = deg(-6f)),
                        "LeftElbow" to JointPose(rx = deg(10f)),
                        "RightShoulder" to JointPose(rx = deg(-2f), rz = deg(6f)),
                        "RightElbow" to JointPose(rx = deg(10f)),
                        "LeftHip" to JointPose(rx = deg(-2f)),
                        "LeftKnee" to JointPose(rx = deg(-4f)),
                        "RightHip" to JointPose(rx = deg(2f)),
                        "RightKnee" to JointPose(rx = deg(-2f)),
                    ),
                    rootOffsetY = 0f,
                ),
            ),
        )

        AnimationState.WALK -> AnimationClip(
            name = "R15_Walk",
            state = state,
            rigType = AvatarType.R15,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.92f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-3f), ry = deg(7f)),
                        "Neck" to JointPose(rx = deg(3f), ry = deg(-6f)),
                        "LeftShoulder" to JointPose(rx = deg(32f), rz = deg(-4f)),
                        "LeftElbow" to JointPose(rx = deg(28f)),
                        "LeftWrist" to JointPose(rx = deg(6f)),
                        "RightShoulder" to JointPose(rx = deg(-28f), rz = deg(4f)),
                        "RightElbow" to JointPose(rx = deg(12f)),
                        "LeftHip" to JointPose(rx = deg(-30f)),
                        "LeftKnee" to JointPose(rx = deg(-14f)),
                        "LeftAnkle" to JointPose(rx = deg(8f)),
                        "RightHip" to JointPose(rx = deg(28f)),
                        "RightKnee" to JointPose(rx = deg(-24f)),
                        "RightAnkle" to JointPose(rx = deg(-12f)),
                    ),
                    rootOffsetY = -0.02f,
                ),
                Keyframe(
                    0.23f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-1f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(1f), ry = deg(0f)),
                        "LeftShoulder" to JointPose(rx = deg(0f), rz = deg(-5f)),
                        "LeftElbow" to JointPose(rx = deg(18f)),
                        "RightShoulder" to JointPose(rx = deg(0f), rz = deg(5f)),
                        "RightElbow" to JointPose(rx = deg(18f)),
                        "LeftHip" to JointPose(rx = deg(0f)),
                        "LeftKnee" to JointPose(rx = deg(-6f)),
                        "RightHip" to JointPose(rx = deg(12f)),
                        "RightKnee" to JointPose(rx = deg(-38f)),
                    ),
                    rootOffsetY = 0.085f,
                ),
                Keyframe(
                    0.46f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-3f), ry = deg(-7f)),
                        "Neck" to JointPose(rx = deg(3f), ry = deg(6f)),
                        "LeftShoulder" to JointPose(rx = deg(-28f), rz = deg(-4f)),
                        "LeftElbow" to JointPose(rx = deg(12f)),
                        "RightShoulder" to JointPose(rx = deg(32f), rz = deg(4f)),
                        "RightElbow" to JointPose(rx = deg(28f)),
                        "RightWrist" to JointPose(rx = deg(6f)),
                        "LeftHip" to JointPose(rx = deg(28f)),
                        "LeftKnee" to JointPose(rx = deg(-24f)),
                        "LeftAnkle" to JointPose(rx = deg(-12f)),
                        "RightHip" to JointPose(rx = deg(-30f)),
                        "RightKnee" to JointPose(rx = deg(-14f)),
                        "RightAnkle" to JointPose(rx = deg(8f)),
                    ),
                    rootOffsetY = -0.02f,
                ),
                Keyframe(
                    0.69f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-1f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(1f), ry = deg(0f)),
                        "LeftShoulder" to JointPose(rx = deg(0f), rz = deg(-5f)),
                        "LeftElbow" to JointPose(rx = deg(18f)),
                        "RightShoulder" to JointPose(rx = deg(0f), rz = deg(5f)),
                        "RightElbow" to JointPose(rx = deg(18f)),
                        "LeftHip" to JointPose(rx = deg(12f)),
                        "LeftKnee" to JointPose(rx = deg(-38f)),
                        "RightHip" to JointPose(rx = deg(0f)),
                        "RightKnee" to JointPose(rx = deg(-6f)),
                    ),
                    rootOffsetY = 0.085f,
                ),
                Keyframe(
                    0.92f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-3f), ry = deg(7f)),
                        "Neck" to JointPose(rx = deg(3f), ry = deg(-6f)),
                        "LeftShoulder" to JointPose(rx = deg(32f), rz = deg(-4f)),
                        "LeftElbow" to JointPose(rx = deg(28f)),
                        "LeftWrist" to JointPose(rx = deg(6f)),
                        "RightShoulder" to JointPose(rx = deg(-28f), rz = deg(4f)),
                        "RightElbow" to JointPose(rx = deg(12f)),
                        "LeftHip" to JointPose(rx = deg(-30f)),
                        "LeftKnee" to JointPose(rx = deg(-14f)),
                        "LeftAnkle" to JointPose(rx = deg(8f)),
                        "RightHip" to JointPose(rx = deg(28f)),
                        "RightKnee" to JointPose(rx = deg(-24f)),
                        "RightAnkle" to JointPose(rx = deg(-12f)),
                    ),
                    rootOffsetY = -0.02f,
                ),
            ),
        )

        AnimationState.RUN -> AnimationClip(
            name = "R15_Run",
            state = state,
            rigType = AvatarType.R15,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.56f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Root" to JointPose(rx = deg(-12f)),
                        "Waist" to JointPose(rx = deg(-6f), ry = deg(12f)),
                        "Neck" to JointPose(rx = deg(14f), ry = deg(-10f)),
                        "LeftShoulder" to JointPose(rx = deg(54f), rz = deg(-8f)),
                        "LeftElbow" to JointPose(rx = deg(72f)),
                        "RightShoulder" to JointPose(rx = deg(-52f), rz = deg(8f)),
                        "RightElbow" to JointPose(rx = deg(56f)),
                        "LeftHip" to JointPose(rx = deg(-48f)),
                        "LeftKnee" to JointPose(rx = deg(-26f)),
                        "LeftAnkle" to JointPose(rx = deg(14f)),
                        "RightHip" to JointPose(rx = deg(46f)),
                        "RightKnee" to JointPose(rx = deg(-52f)),
                        "RightAnkle" to JointPose(rx = deg(-20f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
                Keyframe(
                    0.14f,
                    mapOf(
                        "Root" to JointPose(rx = deg(-12f)),
                        "Waist" to JointPose(rx = deg(-4f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(12f), ry = deg(0f)),
                        "LeftShoulder" to JointPose(rx = deg(0f), rz = deg(-10f)),
                        "LeftElbow" to JointPose(rx = deg(64f)),
                        "RightShoulder" to JointPose(rx = deg(0f), rz = deg(10f)),
                        "RightElbow" to JointPose(rx = deg(64f)),
                        "LeftHip" to JointPose(rx = deg(8f)),
                        "LeftKnee" to JointPose(rx = deg(-14f)),
                        "RightHip" to JointPose(rx = deg(26f)),
                        "RightKnee" to JointPose(rx = deg(-68f)),
                    ),
                    rootOffsetY = 0.16f,
                ),
                Keyframe(
                    0.28f,
                    mapOf(
                        "Root" to JointPose(rx = deg(-12f)),
                        "Waist" to JointPose(rx = deg(-6f), ry = deg(-12f)),
                        "Neck" to JointPose(rx = deg(14f), ry = deg(10f)),
                        "LeftShoulder" to JointPose(rx = deg(-52f), rz = deg(-8f)),
                        "LeftElbow" to JointPose(rx = deg(56f)),
                        "RightShoulder" to JointPose(rx = deg(54f), rz = deg(8f)),
                        "RightElbow" to JointPose(rx = deg(72f)),
                        "LeftHip" to JointPose(rx = deg(46f)),
                        "LeftKnee" to JointPose(rx = deg(-52f)),
                        "LeftAnkle" to JointPose(rx = deg(-20f)),
                        "RightHip" to JointPose(rx = deg(-48f)),
                        "RightKnee" to JointPose(rx = deg(-26f)),
                        "RightAnkle" to JointPose(rx = deg(14f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
                Keyframe(
                    0.42f,
                    mapOf(
                        "Root" to JointPose(rx = deg(-12f)),
                        "Waist" to JointPose(rx = deg(-4f), ry = deg(0f)),
                        "Neck" to JointPose(rx = deg(12f), ry = deg(0f)),
                        "LeftShoulder" to JointPose(rx = deg(0f), rz = deg(-10f)),
                        "LeftElbow" to JointPose(rx = deg(64f)),
                        "RightShoulder" to JointPose(rx = deg(0f), rz = deg(10f)),
                        "RightElbow" to JointPose(rx = deg(64f)),
                        "LeftHip" to JointPose(rx = deg(26f)),
                        "LeftKnee" to JointPose(rx = deg(-68f)),
                        "RightHip" to JointPose(rx = deg(8f)),
                        "RightKnee" to JointPose(rx = deg(-14f)),
                    ),
                    rootOffsetY = 0.16f,
                ),
                Keyframe(
                    0.56f,
                    mapOf(
                        "Root" to JointPose(rx = deg(-12f)),
                        "Waist" to JointPose(rx = deg(-6f), ry = deg(12f)),
                        "Neck" to JointPose(rx = deg(14f), ry = deg(-10f)),
                        "LeftShoulder" to JointPose(rx = deg(54f), rz = deg(-8f)),
                        "LeftElbow" to JointPose(rx = deg(72f)),
                        "RightShoulder" to JointPose(rx = deg(-52f), rz = deg(8f)),
                        "RightElbow" to JointPose(rx = deg(56f)),
                        "LeftHip" to JointPose(rx = deg(-48f)),
                        "LeftKnee" to JointPose(rx = deg(-26f)),
                        "LeftAnkle" to JointPose(rx = deg(14f)),
                        "RightHip" to JointPose(rx = deg(46f)),
                        "RightKnee" to JointPose(rx = deg(-52f)),
                        "RightAnkle" to JointPose(rx = deg(-20f)),
                    ),
                    rootOffsetY = 0.0f,
                ),
            ),
        )

        AnimationState.JUMP -> AnimationClip(
            name = "R15_Jump",
            state = state,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            duration = 0.68f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-6f)),
                        "Neck" to JointPose(rx = deg(8f)),
                        "LeftShoulder" to JointPose(rx = deg(112f), rz = deg(-16f)),
                        "LeftElbow" to JointPose(rx = deg(26f)),
                        "RightShoulder" to JointPose(rx = deg(112f), rz = deg(16f)),
                        "RightElbow" to JointPose(rx = deg(26f)),
                        "LeftHip" to JointPose(rx = deg(26f)),
                        "LeftKnee" to JointPose(rx = deg(-54f)),
                        "RightHip" to JointPose(rx = deg(-18f)),
                        "RightKnee" to JointPose(rx = deg(-24f)),
                    ),
                    rootOffsetY = 0.28f,
                ),
                Keyframe(
                    0.34f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-4f)),
                        "Neck" to JointPose(rx = deg(12f)),
                        "LeftShoulder" to JointPose(rx = deg(138f), rz = deg(-22f)),
                        "LeftElbow" to JointPose(rx = deg(18f)),
                        "RightShoulder" to JointPose(rx = deg(138f), rz = deg(22f)),
                        "RightElbow" to JointPose(rx = deg(18f)),
                        "LeftHip" to JointPose(rx = deg(34f)),
                        "LeftKnee" to JointPose(rx = deg(-66f)),
                        "RightHip" to JointPose(rx = deg(-10f)),
                        "RightKnee" to JointPose(rx = deg(-34f)),
                    ),
                    rootOffsetY = 0.54f,
                ),
                Keyframe(
                    0.68f,
                    mapOf(
                        "Waist" to JointPose(rx = deg(-6f)),
                        "Neck" to JointPose(rx = deg(8f)),
                        "LeftShoulder" to JointPose(rx = deg(112f), rz = deg(-16f)),
                        "LeftElbow" to JointPose(rx = deg(26f)),
                        "RightShoulder" to JointPose(rx = deg(112f), rz = deg(16f)),
                        "RightElbow" to JointPose(rx = deg(26f)),
                        "LeftHip" to JointPose(rx = deg(26f)),
                        "LeftKnee" to JointPose(rx = deg(-54f)),
                        "RightHip" to JointPose(rx = deg(-18f)),
                        "RightKnee" to JointPose(rx = deg(-24f)),
                    ),
                    rootOffsetY = 0.28f,
                ),
            ),
        )

        AnimationState.FALL -> AnimationClip(
            name = "R15_Fall",
            state = state,
            rigType = AvatarType.R15,
            priority = AnimationPriority.MOVEMENT,
            duration = 0.74f,
            looped = true,
            keyframes = listOf(
                Keyframe(
                    0.0f,
                    mapOf(
                        "Root" to JointPose(rx = deg(10f)),
                        "Waist" to JointPose(rx = deg(4f)),
                        "Neck" to JointPose(rx = deg(-12f)),
                        "LeftShoulder" to JointPose(rx = deg(118f), rz = deg(-28f)),
                        "LeftElbow" to JointPose(rx = deg(36f)),
                        "RightShoulder" to JointPose(rx = deg(102f), rz = deg(24f)),
                        "RightElbow" to JointPose(rx = deg(28f)),
                        "LeftHip" to JointPose(rx = deg(-16f)),
                        "LeftKnee" to JointPose(rx = deg(-42f)),
                        "RightHip" to JointPose(rx = deg(18f)),
                        "RightKnee" to JointPose(rx = deg(-22f)),
                    ),
                    rootOffsetY = 0.14f,
                ),
                Keyframe(
                    0.37f,
                    mapOf(
                        "Root" to JointPose(rx = deg(8f)),
                        "Waist" to JointPose(rx = deg(2f)),
                        "Neck" to JointPose(rx = deg(-10f)),
                        "LeftShoulder" to JointPose(rx = deg(102f), rz = deg(-24f)),
                        "LeftElbow" to JointPose(rx = deg(28f)),
                        "RightShoulder" to JointPose(rx = deg(120f), rz = deg(28f)),
                        "RightElbow" to JointPose(rx = deg(36f)),
                        "LeftHip" to JointPose(rx = deg(14f)),
                        "LeftKnee" to JointPose(rx = deg(-24f)),
                        "RightHip" to JointPose(rx = deg(-18f)),
                        "RightKnee" to JointPose(rx = deg(-46f)),
                    ),
                    rootOffsetY = 0.22f,
                ),
                Keyframe(
                    0.74f,
                    mapOf(
                        "Root" to JointPose(rx = deg(10f)),
                        "Waist" to JointPose(rx = deg(4f)),
                        "Neck" to JointPose(rx = deg(-12f)),
                        "LeftShoulder" to JointPose(rx = deg(118f), rz = deg(-28f)),
                        "LeftElbow" to JointPose(rx = deg(36f)),
                        "RightShoulder" to JointPose(rx = deg(102f), rz = deg(24f)),
                        "RightElbow" to JointPose(rx = deg(28f)),
                        "LeftHip" to JointPose(rx = deg(-16f)),
                        "LeftKnee" to JointPose(rx = deg(-42f)),
                        "RightHip" to JointPose(rx = deg(18f)),
                        "RightKnee" to JointPose(rx = deg(-22f)),
                    ),
                    rootOffsetY = 0.14f,
                ),
            ),
        )
    }
}

/**
 * Stateful Roblox `Animator`-compatible engine managing:
 * - Locomotion states (`IDLE`, `WALK`, `RUN`, `JUMP`, `FALL`) with crossfade blending & priority checks
 * - `loadAnimation(RbxKeyframeSequence)` -> [RobloxAnimationTrack]
 * - Priority/weight-blended action/emote tracks loaded from official or user `rbxassetid://` assets
 */
class AvatarAnimator(
    private var rigType: AvatarType = AvatarType.R15,
    initialState: AnimationState = AnimationState.IDLE,
) {
    private var currentClip: AnimationClip = RobloxAnimationLibrary.clipFor(rigType, initialState)
    private var previousClip: AnimationClip? = null
    private var currentTime: Float = 0f
    private var previousTime: Float = 0f
    private var blendElapsed: Float = 1f
    private var blendDuration: Float = 0.22f
    private var isPlaying: Boolean = true
    var speed: Float = 1.0f

    private val customStateSequences = mutableMapOf<AnimationState, RbxKeyframeSequence>()
    private var activeActionTrack: RobloxAnimationTrack? = null

    val activeState: AnimationState get() = currentClip.state
    val playing: Boolean get() = isPlaying

    val activeRbxAssetId: String?
        get() {
            val action = activeActionTrack
            if (action != null && action.isPlaying && action.currentBlendWeight > 0.05f) {
                return action.sequence.rbxAssetId
            }
            return customStateSequences[activeState]?.rbxAssetId
                ?: RobloxOfficialAnimations.officialIdForState(rigType, activeState)
        }

    fun loadAnimation(sequence: RbxKeyframeSequence): RobloxAnimationTrack =
        RobloxAnimationTrack(sequence)

    fun playActionSequence(
        sequence: RbxKeyframeSequence,
        fadeTimeSeconds: Float = 0.16f,
    ): RobloxAnimationTrack {
        val track = loadAnimation(sequence)
        activeActionTrack = track
        track.play(fadeTimeSeconds = fadeTimeSeconds, weight = 1.0f, playbackSpeed = 1.0f)
        isPlaying = true
        return track
    }

    fun stopAction(fadeTimeSeconds: Float = 0.18f) {
        activeActionTrack?.stop(fadeTimeSeconds)
    }

    fun setCustomStateSequence(state: AnimationState, sequence: RbxKeyframeSequence?) {
        if (sequence == null) customStateSequences.remove(state)
        else customStateSequences[state] = sequence
    }

    fun setRigType(newType: AvatarType) {
        if (newType == rigType) return
        rigType = newType
        val state = currentClip.state
        previousClip = null
        currentClip = RobloxAnimationLibrary.clipFor(newType, state)
        currentTime = 0f
        blendElapsed = blendDuration
        customStateSequences.clear()
        // If an official preset action was active, swap to its equivalent rig sequence cleanly
        val oldActionUri = activeActionTrack?.sequence?.rbxAssetId
        if (oldActionUri != null && activeActionTrack?.isPlaying == true) {
            val remapped = RobloxOfficialAnimations.resolveBuiltInByUri(oldActionUri, newType)
            if (remapped != null) {
                playActionSequence(remapped, 0.12f)
            } else {
                activeActionTrack = null
            }
        }
    }

    /** Plays [state] with smooth crossfade; respects [priority] when [force] is false. */
    fun play(
        state: AnimationState,
        blendTimeSeconds: Float = 0.22f,
        force: Boolean = true,
    ): Boolean {
        val next = RobloxAnimationLibrary.clipFor(rigType, state)
        if (!force && isPlaying && next.priority.level < currentClip.priority.level) {
            return false
        }
        if (next.state == currentClip.state && isPlaying) {
            return true
        }
        previousClip = if (isPlaying) currentClip else null
        previousTime = currentTime
        currentClip = next
        currentTime = 0f
        blendDuration = blendTimeSeconds.coerceAtLeast(0.01f)
        blendElapsed = if (previousClip == null) blendDuration else 0f
        isPlaying = true
        return true
    }

    fun pause() {
        isPlaying = false
    }

    fun resume() {
        isPlaying = true
    }

    /** Stops animation and resets all joints smoothly back to neutral bind pose. */
    fun stop() {
        isPlaying = false
        previousClip = null
        activeActionTrack = null
        currentTime = 0f
        blendElapsed = blendDuration
    }

    private fun sampleBaseState(clip: AnimationClip, t: Float): Triple<Map<String, RbxJointPose>, Float, Float> {
        val customSeq = customStateSequences[clip.state]
        if (customSeq != null && customSeq.rigType == rigType) {
            return customSeq.sample(t)
        }
        val (poses, rootPair) = clip.sample(t)
        val rbxPoses = HashMap<String, RbxJointPose>(poses.size)
        for ((joint, pose) in poses) {
            rbxPoses[joint] = RbxJointPose.fromEuler(
                jointName = joint,
                rx = pose.rx,
                ry = pose.ry,
                rz = pose.rz,
                tx = pose.tx,
                ty = pose.ty,
                tz = pose.tz,
            )
        }
        return Triple(rbxPoses, rootPair.first, rootPair.second)
    }

    fun update(dtSeconds: Float): AnimatorSnapshot {
        val safeDt = dtSeconds.coerceIn(0f, 0.1f) * abs(speed)
        if (!isPlaying) {
            return AnimatorSnapshot(
                jointTransforms = emptyMap(),
                rootTransform = Mat4.identity(),
                activeState = currentClip.state,
                activePriority = currentClip.priority,
                blendFactor = 0f,
                isPlaying = false,
                activeRbxAssetId = null,
                isActionPlaying = false,
            )
        }

        currentTime += safeDt
        if (previousClip != null) {
            previousTime += safeDt
            blendElapsed = (blendElapsed + safeDt).coerceAtMost(blendDuration)
        }

        val (curPoses, curRootY, curRootPitch) = sampleBaseState(currentClip, currentTime)
        val prev = previousClip
        val blendAlpha = if (prev != null) (blendElapsed / blendDuration).coerceIn(0f, 1f) else 1f

        val basePoses = HashMap<String, RbxJointPose>(curPoses.size + 4)
        var rootY: Float
        var rootPitch: Float

        if (prev != null && blendAlpha < 0.999f) {
            val (prevPoses, prevRootY, prevRootPitch) = sampleBaseState(prev, previousTime)
            val allJoints = HashSet<String>(curPoses.size + prevPoses.size)
            allJoints.addAll(curPoses.keys)
            allJoints.addAll(prevPoses.keys)
            for (j in allJoints) {
                val p0 = prevPoses[j] ?: RbxJointPose(jointName = j)
                val p1 = curPoses[j] ?: RbxJointPose(jointName = j)
                basePoses[j] = p0.interpolateTo(p1, blendAlpha)
            }
            rootY = prevRootY + (curRootY - prevRootY) * blendAlpha
            rootPitch = prevRootPitch + (curRootPitch - prevRootPitch) * blendAlpha
        } else {
            previousClip = null
            basePoses.putAll(curPoses)
            rootY = curRootY
            rootPitch = curRootPitch
        }

        var finalPriority = currentClip.priority
        var actionActive = false
        val action = activeActionTrack
        if (action != null) {
            val (actPoses, actRootY, actRootPitch) = action.step(safeDt)
            val trackW = action.currentBlendWeight.coerceIn(0f, 1f)
            if (trackW > 0.001f && actPoses.isNotEmpty()) {
                actionActive = action.isPlaying
                if (action.priority.level >= finalPriority.level) {
                    finalPriority = action.priority
                }
                for ((joint, actPose) in actPoses) {
                    val alpha = (trackW * actPose.weight).coerceIn(0f, 1f)
                    if (alpha <= 0.001f) continue
                    val existing = basePoses[joint] ?: RbxJointPose(jointName = joint)
                    basePoses[joint] = RbxJointPose(
                        jointName = joint,
                        quat = existing.quat.slerp(actPose.quat, alpha),
                        tx = existing.tx + (actPose.tx - existing.tx) * alpha,
                        ty = existing.ty + (actPose.ty - existing.ty) * alpha,
                        tz = existing.tz + (actPose.tz - existing.tz) * alpha,
                    )
                }
                rootY += (actRootY - rootY) * trackW
                rootPitch += (actRootPitch - rootPitch) * trackW
            } else if (!action.isPlaying) {
                activeActionTrack = null
            }
        }

        val transforms = HashMap<String, FloatArray>(basePoses.size)
        for ((joint, pose) in basePoses) {
            transforms[joint] = pose.toMatrix()
        }
        val rootMatrix = Mat4.fromTranslationEuler(ty = rootY, rx = rootPitch)

        return AnimatorSnapshot(
            jointTransforms = transforms,
            rootTransform = rootMatrix,
            activeState = currentClip.state,
            activePriority = finalPriority,
            blendFactor = blendAlpha,
            isPlaying = true,
            activeRbxAssetId = activeRbxAssetId,
            isActionPlaying = actionActive,
        )
    }
}
