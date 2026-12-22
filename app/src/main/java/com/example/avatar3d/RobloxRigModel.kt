package com.example.avatar3d

import com.example.data.model.AvatarType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin 3D math and Roblox Motor6D rig hierarchy,
 * conceptually matching RuStudio's `rig.rs` and official Roblox R6 / R15 specifications:
 *
 *   Part1.World = Part0.World * C0 * Transform * inverse(C1)
 *
 * Pure Kotlin (no android.opengl.Matrix dependency) so the entire solver,
 * R6/R15 hierarchy, attachments, and animation engine are directly JVM-testable.
 */
object Mat4 {
    fun identity(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f,
    )

    fun translation(x: Float, y: Float, z: Float): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        x, y, z, 1f,
    )

    fun scale(sx: Float, sy: Float, sz: Float): FloatArray = floatArrayOf(
        sx, 0f, 0f, 0f,
        0f, sy, 0f, 0f,
        0f, 0f, sz, 0f,
        0f, 0f, 0f, 1f,
    )

    /** Builds a rigid transform from Euler XYZ angles (radians) + translation. */
    fun fromTranslationEuler(
        tx: Float = 0f,
        ty: Float = 0f,
        tz: Float = 0f,
        rx: Float = 0f,
        ry: Float = 0f,
        rz: Float = 0f,
    ): FloatArray {
        val cx = cos(rx); val sx = sin(rx)
        val cy = cos(ry); val sy = sin(ry)
        val cz = cos(rz); val sz = sin(rz)
        // R = Ry * Rx * Rz (smooth yaw-pitch-roll character joint order)
        val m00 = cy * cz + sy * sx * sz
        val m01 = -cy * sz + sy * sx * cz
        val m02 = sy * cx
        val m10 = cx * sz
        val m11 = cx * cz
        val m12 = -sx
        val m20 = -sy * cz + cy * sx * sz
        val m21 = sy * sz + cy * sx * cz
        val m22 = cy * cx
        // Column-major layout for OpenGL ES
        return floatArrayOf(
            m00, m10, m20, 0f,
            m01, m11, m21, 0f,
            m02, m12, m22, 0f,
            tx, ty, tz, 1f,
        )
    }

    /**
     * Builds a column-major 4x4 transform directly from a Roblox 3x3 rotation matrix
     * (`R00..R22` row-major in Roblox XML) and translation (`tx, ty, tz`).
     */
    fun fromCFrame(
        tx: Float = 0f,
        ty: Float = 0f,
        tz: Float = 0f,
        r00: Float = 1f, r01: Float = 0f, r02: Float = 0f,
        r10: Float = 0f, r11: Float = 1f, r12: Float = 0f,
        r20: Float = 0f, r21: Float = 0f, r22: Float = 1f,
    ): FloatArray = floatArrayOf(
        r00, r10, r20, 0f,
        r01, r11, r21, 0f,
        r02, r12, r22, 0f,
        tx, ty, tz, 1f,
    )

    fun fromTranslationQuat(tx: Float, ty: Float, tz: Float, q: Quat): FloatArray {
        val qn = q.normalized()
        val xx = qn.x * qn.x
        val yy = qn.y * qn.y
        val zz = qn.z * qn.z
        val xy = qn.x * qn.y
        val xz = qn.x * qn.z
        val yz = qn.y * qn.z
        val wx = qn.w * qn.x
        val wy = qn.w * qn.y
        val wz = qn.w * qn.z

        val m00 = 1f - 2f * (yy + zz)
        val m01 = 2f * (xy - wz)
        val m02 = 2f * (xz + wy)
        val m10 = 2f * (xy + wz)
        val m11 = 1f - 2f * (xx + zz)
        val m12 = 2f * (yz - wx)
        val m20 = 2f * (xz - wy)
        val m21 = 2f * (yz + wx)
        val m22 = 1f - 2f * (xx + yy)

        return floatArrayOf(
            m00, m10, m20, 0f,
            m01, m11, m21, 0f,
            m02, m12, m22, 0f,
            tx, ty, tz, 1f,
        )
    }

    /** Multiplies column-major 4x4 matrices: out = a * b. */
    fun multiply(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val a00 = a[0]; val a10 = a[1]; val a20 = a[2]; val a30 = a[3]
        val a01 = a[4]; val a11 = a[5]; val a21 = a[6]; val a31 = a[7]
        val a02 = a[8]; val a12 = a[9]; val a22 = a[10]; val a32 = a[11]
        val a03 = a[12]; val a13 = a[13]; val a23 = a[14]; val a33 = a[15]

        for (col in 0..3) {
            val idx = col * 4
            val b0 = b[idx]; val b1 = b[idx + 1]; val b2 = b[idx + 2]; val b3 = b[idx + 3]
            out[idx] = a00 * b0 + a01 * b1 + a02 * b2 + a03 * b3
            out[idx + 1] = a10 * b0 + a11 * b1 + a12 * b2 + a13 * b3
            out[idx + 2] = a20 * b0 + a21 * b1 + a22 * b2 + a23 * b3
            out[idx + 3] = a30 * b0 + a31 * b1 + a32 * b2 + a33 * b3
        }
        return out
    }

    /** Exact inverse for rigid (orthonormal rotation + translation) transforms. */
    fun invertRigid(m: FloatArray): FloatArray {
        val r00 = m[0]; val r10 = m[1]; val r20 = m[2]
        val r01 = m[4]; val r11 = m[5]; val r21 = m[6]
        val r02 = m[8]; val r12 = m[9]; val r22 = m[10]
        val tx = m[12]; val ty = m[13]; val tz = m[14]

        val itx = -(r00 * tx + r10 * ty + r20 * tz)
        val ity = -(r01 * tx + r11 * ty + r21 * tz)
        val itz = -(r02 * tx + r12 * ty + r22 * tz)

        return floatArrayOf(
            r00, r01, r02, 0f,
            r10, r11, r12, 0f,
            r20, r21, r22, 0f,
            itx, ity, itz, 1f,
        )
    }

    fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float): FloatArray = floatArrayOf(
        m[0] * x + m[4] * y + m[8] * z + m[12],
        m[1] * x + m[5] * y + m[9] * z + m[13],
        m[2] * x + m[6] * y + m[10] * z + m[14],
    )

    fun degreesToRadians(deg: Float): Float = (deg * PI / 180.0).toFloat()
}

/** Pure-Kotlin unit quaternion for Roblox CFrame Pose interpolation (SLERP). */
data class Quat(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val w: Float = 1f,
) {
    fun normalized(): Quat {
        val len = kotlin.math.sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-6f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    fun slerp(target: Quat, alpha: Float): Quat {
        val t = alpha.coerceIn(0f, 1f)
        var q1 = this.normalized()
        var q2 = target.normalized()
        var dot = q1.x * q2.x + q1.y * q2.y + q1.z * q2.z + q1.w * q2.w
        if (dot < 0f) {
            q2 = Quat(-q2.x, -q2.y, -q2.z, -q2.w)
            dot = -dot
        }
        if (dot > 0.9995f) {
            return Quat(
                x = q1.x + (q2.x - q1.x) * t,
                y = q1.y + (q2.y - q1.y) * t,
                z = q1.z + (q2.z - q1.z) * t,
                w = q1.w + (q2.w - q1.w) * t,
            ).normalized()
        }
        val theta0 = kotlin.math.acos(dot.coerceIn(-1f, 1f))
        val theta = theta0 * t
        val sinTheta = kotlin.math.sin(theta)
        val sinTheta0 = kotlin.math.sin(theta0)
        val s0 = cos(theta) - dot * sinTheta / sinTheta0
        val s1 = sinTheta / sinTheta0
        return Quat(
            x = q1.x * s0 + q2.x * s1,
            y = q1.y * s0 + q2.y * s1,
            z = q1.z * s0 + q2.z * s1,
            w = q1.w * s0 + q2.w * s1,
        ).normalized()
    }

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        fun fromEuler(rx: Float = 0f, ry: Float = 0f, rz: Float = 0f): Quat {
            // Matching Mat4.fromTranslationEuler order R = Ry * Rx * Rz
            val cx = cos(rx * 0.5f); val sx = sin(rx * 0.5f)
            val cy = cos(ry * 0.5f); val sy = sin(ry * 0.5f)
            val cz = cos(rz * 0.5f); val sz = sin(rz * 0.5f)
            return Quat(
                x = cy * sx * cz + sy * cx * sz,
                y = sy * cx * cz - cy * sx * sz,
                z = cy * cx * sz - sy * sx * cz,
                w = cy * cx * cz + sy * sx * sz,
            ).normalized()
        }

        /** Converts a Roblox 3x3 rotation matrix (`R00..R22`) into a normalized quaternion. */
        fun fromRotationMatrix(
            r00: Float, r01: Float, r02: Float,
            r10: Float, r11: Float, r12: Float,
            r20: Float, r21: Float, r22: Float,
        ): Quat {
            val trace = r00 + r11 + r22
            return when {
                trace > 0f -> {
                    val s = kotlin.math.sqrt(trace + 1f) * 2f
                    Quat((r21 - r12) / s, (r02 - r20) / s, (r10 - r01) / s, 0.25f * s)
                }
                r00 > r11 && r00 > r22 -> {
                    val s = kotlin.math.sqrt((1f + r00 - r11 - r22).coerceAtLeast(1e-6f)) * 2f
                    Quat(0.25f * s, (r01 + r10) / s, (r02 + r20) / s, (r21 - r12) / s)
                }
                r11 > r22 -> {
                    val s = kotlin.math.sqrt((1f + r11 - r00 - r22).coerceAtLeast(1e-6f)) * 2f
                    Quat((r01 + r10) / s, 0.25f * s, (r12 + r21) / s, (r02 - r20) / s)
                }
                else -> {
                    val s = kotlin.math.sqrt((1f + r22 - r00 - r11).coerceAtLeast(1e-6f)) * 2f
                    Quat((r02 + r20) / s, (r12 + r21) / s, 0.25f * s, (r10 - r01) / s)
                }
            }.normalized()
        }
    }
}

data class RigAttachment(
    val name: String,
    val parentPartName: String,
    val localX: Float,
    val localY: Float,
    val localZ: Float,
)

/**
 * Roblox Motor6D joint connecting [part0Name] (parent) to [part1Name] (child).
 * `c0` is the joint frame in Part0 local space.
 * `c1` is the joint frame in Part1 local space.
 */
data class Motor6DJoint(
    val name: String,
    val part0Name: String,
    val part1Name: String,
    val c0: FloatArray,
    val c1: FloatArray,
) {
    val c1Inverse: FloatArray = Mat4.invertRigid(c1)

    override fun equals(other: Any?): Boolean =
        other is Motor6DJoint && name == other.name && part0Name == other.part0Name && part1Name == other.part1Name

    override fun hashCode(): Int = name.hashCode() * 31 + part1Name.hashCode()
}

data class RigPartNode(
    val name: String,
    val sizeX: Float,
    val sizeY: Float,
    val sizeZ: Float,
    val isBodyPart: Boolean,
    val localGroups: List<MeshGroup>,
    val attachments: List<RigAttachment> = emptyList(),
)

data class AttachedAccessoryNode(
    val assetId: Long,
    val name: String,
    val parentPartName: String,
    val attachmentName: String,
    val localOffset: FloatArray, // transform in parentPartName local space (includes meta pos/rot/scale)
    val groups: List<MeshGroup>,
    val isRealAssetMesh: Boolean,
)

data class ArticulatedAvatarRig(
    val rigType: AvatarType,
    val rootPartName: String = ROOT_PART_NAME,
    val parts: Map<String, RigPartNode>,
    val joints: List<Motor6DJoint>,
    val accessories: List<AttachedAccessoryNode> = emptyList(),
    val textureFiles: Map<String, String> = emptyMap(),
    val faceTexturePath: String? = null,
    val tShirtTexturePath: String? = null,
    val shirtTexturePath: String? = null,
    val pantsTexturePath: String? = null,
    val skinColorsRgb: com.example.data.model.ResolvedBodyColorsRgb = com.example.data.model.ResolvedBodyColorsRgb(),
    val unavailableAssetIds: Set<Long> = emptySet(),
    val realMeshAssetIds: Set<Long> = emptySet(),
    val floorY: Float = -3.0f,
    val recommendedDistance: Float = 8.4f,
    val initialYawDegrees: Float = 16f,
) {
    /** Official Roblox visible character body parts (excludes HumanoidRootPart). */
    val bodyPartNames: Set<String>
        get() = parts.values.filter { it.isBodyPart }.map { it.name }.toSet()

    val rootPart: RigPartNode?
        get() = parts[ROOT_PART_NAME]

    val hasRootPart: Boolean
        get() = parts.containsKey(ROOT_PART_NAME)

    val jointsByName: Map<String, Motor6DJoint>
        get() = joints.associateBy { it.name }

    companion object {
        const val ROOT_PART_NAME = "HumanoidRootPart"

        val R6_PART_NAMES = setOf(
            "Head", "Torso", "Left Arm", "Right Arm", "Left Leg", "Right Leg"
        )
        val R6_JOINT_NAMES = setOf(
            "RootJoint", "Neck", "Left Shoulder", "Right Shoulder", "Left Hip", "Right Hip"
        )

        val R15_PART_NAMES = setOf(
            "Head", "UpperTorso", "LowerTorso",
            "LeftUpperArm", "LeftLowerArm", "LeftHand",
            "RightUpperArm", "RightLowerArm", "RightHand",
            "LeftUpperLeg", "LeftLowerLeg", "LeftFoot",
            "RightUpperLeg", "RightLowerLeg", "RightFoot",
        )
        val R15_JOINT_NAMES = setOf(
            "Root", "Waist", "Neck",
            "LeftShoulder", "LeftElbow", "LeftWrist",
            "RightShoulder", "RightElbow", "RightWrist",
            "LeftHip", "LeftKnee", "LeftAnkle",
            "RightHip", "RightKnee", "RightAnkle",
        )
    }
}

/**
 * Solves forward kinematics for an [ArticulatedAvatarRig] given per-joint `Motor6D.Transform` matrices.
 * Output maps every part name to its 4x4 column-major world matrix relative to the rig root.
 */
object RigSolver {

    fun solveWorldMatrices(
        rig: ArticulatedAvatarRig,
        jointTransforms: Map<String, FloatArray>,
        rootTransform: FloatArray = Mat4.identity(),
    ): Map<String, FloatArray> {
        val world = HashMap<String, FloatArray>(rig.parts.size + 1)
        world[rig.rootPartName] = rootTransform

        val step1 = FloatArray(16)
        val step2 = FloatArray(16)

        // Iterate up to rig depth (max ~5 levels for R15) so joint order never breaks hierarchy
        var remaining = rig.joints.toMutableList()
        var guard = 0
        while (remaining.isNotEmpty() && guard < 12) {
            guard++
            val next = mutableListOf<Motor6DJoint>()
            var progressed = false
            for (joint in remaining) {
                val parentWorld = world[joint.part0Name]
                if (parentWorld == null) {
                    next.add(joint)
                    continue
                }
                val animTransform = jointTransforms[joint.name] ?: Mat4.identity()
                // Part1.World = Part0.World * C0 * Transform * inverse(C1)
                Mat4.multiply(parentWorld, joint.c0, step1)
                Mat4.multiply(step1, animTransform, step2)
                val childWorld = Mat4.multiply(step2, joint.c1Inverse, FloatArray(16))
                world[joint.part1Name] = childWorld
                progressed = true
            }
            remaining = next
            if (!progressed) break
        }
        return world
    }

    /** Computes the world matrix of an attached accessory by inheriting its parent RigPart transform. */
    fun solveAccessoryWorldMatrix(
        accessory: AttachedAccessoryNode,
        partWorldMatrices: Map<String, FloatArray>,
    ): FloatArray {
        val parentWorld = partWorldMatrices[accessory.parentPartName] ?: Mat4.identity()
        return Mat4.multiply(parentWorld, accessory.localOffset, FloatArray(16))
    }
}
