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
