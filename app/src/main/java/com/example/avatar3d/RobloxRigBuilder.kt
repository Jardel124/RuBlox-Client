package com.example.avatar3d

import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarType
import com.example.data.model.RobloxBrickColorPalette

/**
 * Generates real 3D articulated R6 and R15 Roblox character geometry colored
 * directly with the player's authentic BrickColor body tone IDs.
 * Used for real-time Avatar Editor preview and when Roblox's avatar-3d endpoint is auth-restricted.
 */
object RobloxRigBuilder {

    fun buildRigModel(
        avatarType: AvatarType,
        bodyColors: AvatarBodyColors,
    ): ParsedAvatarModel {
        val groups = if (avatarType == AvatarType.R6) {
            buildR6Groups(bodyColors)
        } else {
            buildR15Groups(bodyColors)
        }
        return ParsedAvatarModel(
            groups = groups,
            recommendedDistance = 8.8f,
            isRealObjMesh = false,
        )
    }

    private fun buildR6Groups(bc: AvatarBodyColors): List<MeshGroup> {
        val head = colorOf(bc.headColorId, "head")
        val torso = colorOf(bc.torsoColorId, "torso")
        val lArm = colorOf(bc.leftArmColorId, "larm")
        val rArm = colorOf(bc.rightArmColorId, "rarm")
        val lLeg = colorOf(bc.leftLegColorId, "lleg")
        val rLeg = colorOf(bc.rightLegColorId, "rleg")

        return listOf(
            boxGroup("head", head, 0f, 1.55f, 0f, 1.15f, 1.15f, 1.15f),
            boxGroup("torso", torso, 0f, 0.05f, 0f, 1.95f, 1.85f, 0.96f),
            boxGroup("larm", lArm, -1.48f, 0.05f, 0f, 0.94f, 1.85f, 0.94f),
            boxGroup("rarm", rArm, 1.48f, 0.05f, 0f, 0.94f, 1.85f, 0.94f),
            boxGroup("lleg", lLeg, -0.50f, -1.80f, 0f, 0.94f, 1.82f, 0.94f),
            boxGroup("rleg", rLeg, 0.50f, -1.80f, 0f, 0.94f, 1.82f, 0.94f),
        )
    }

    private fun buildR15Groups(bc: AvatarBodyColors): List<MeshGroup> {
        val head = colorOf(bc.headColorId, "head")
        val torso = colorOf(bc.torsoColorId, "torso")
        val lArm = colorOf(bc.leftArmColorId, "larm")
        val rArm = colorOf(bc.rightArmColorId, "rarm")
        val lLeg = colorOf(bc.leftLegColorId, "lleg")
        val rLeg = colorOf(bc.rightLegColorId, "rleg")

        return listOf(
            // Head
            boxGroup("head", head, 0f, 1.62f, 0f, 1.08f, 1.08f, 1.08f),
            // Upper & Lower Torso (subtle waist articulation)
            boxGroup("upper_torso", torso, 0f, 0.42f, 0f, 1.92f, 1.15f, 0.96f),
            boxGroup("lower_torso", torso, 0f, -0.46f, 0f, 1.68f, 0.55f, 0.88f),
            // Left Arm (3 segments)
            boxGroup("l_upper_arm", lArm, -1.42f, 0.52f, 0f, 0.82f, 0.82f, 0.82f),
            boxGroup("l_lower_arm", lArm, -1.44f, -0.34f, 0f, 0.78f, 0.82f, 0.78f),
            boxGroup("l_hand", lArm, -1.45f, -0.92f, 0f, 0.74f, 0.28f, 0.74f),
            // Right Arm (3 segments)
            boxGroup("r_upper_arm", rArm, 1.42f, 0.52f, 0f, 0.82f, 0.82f, 0.82f),
            boxGroup("r_lower_arm", rArm, 1.44f, -0.34f, 0f, 0.78f, 0.82f, 0.78f),
            boxGroup("r_hand", rArm, 1.45f, -0.92f, 0f, 0.74f, 0.28f, 0.74f),
            // Left Leg (3 segments)
            boxGroup("l_upper_leg", lLeg, -0.48f, -1.24f, 0f, 0.82f, 0.90f, 0.84f),
            boxGroup("l_lower_leg", lLeg, -0.48f, -2.12f, 0f, 0.76f, 0.78f, 0.78f),
            boxGroup("l_foot", lLeg, -0.48f, -2.66f, 0.08f, 0.78f, 0.26f, 0.92f),
            // Right Leg (3 segments)
            boxGroup("r_upper_leg", rLeg, 0.48f, -1.24f, 0f, 0.82f, 0.90f, 0.84f),
            boxGroup("r_lower_leg", rLeg, 0.48f, -2.12f, 0f, 0.76f, 0.78f, 0.78f),
            boxGroup("r_foot", rLeg, 0.48f, -2.66f, 0.08f, 0.78f, 0.26f, 0.92f),
        )
    }

    private fun colorOf(brickColorId: Int, name: String): MaterialDef {
        val hex = RobloxBrickColorPalette.colorHexForId(brickColorId)
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val b = (hex and 0xFF) / 255f
        return MaterialDef(name, r, g, b, textureHash = null)
    }

    private fun boxGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        w: Float,
        h: Float,
        d: Float,
    ): MeshGroup {
        val hx = w * 0.5f
        val hy = h * 0.5f
        val hz = d * 0.5f
        val out = ArrayList<Float>(36 * 8)

        fun face(
            nx: Float, ny: Float, nz: Float,
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
        ) {
            fun add(p: FloatArray, u: Float, v: Float) {
                out.add(p[0]); out.add(p[1]); out.add(p[2])
                out.add(nx); out.add(ny); out.add(nz)
                out.add(u); out.add(v)
            }
            add(p0, 0f, 1f); add(p1, 1f, 1f); add(p2, 1f, 0f)
            add(p0, 0f, 1f); add(p2, 1f, 0f); add(p3, 0f, 0f)
        }

        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // Front (+Z)
        face(0f, 0f, 1f, floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1))
        // Back (-Z)
        face(0f, 0f, -1f, floatArrayOf(x1, y0, z0), floatArrayOf(x0, y0, z0), floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0))
        // Right (+X)
        face(1f, 0f, 0f, floatArrayOf(x1, y0, z1), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1))
        // Left (-X)
        face(-1f, 0f, 0f, floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0))
        // Top (+Y)
        face(0f, 1f, 0f, floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0), floatArrayOf(x0, y1, z0))
        // Bottom (-Y)
        face(0f, -1f, 0f, floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1))

        return MeshGroup(name, mat, out.toFloatArray(), 36)
    }
}
