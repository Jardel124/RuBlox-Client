package com.example.avatar3d

import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarAssetSlot
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarType
import com.example.data.model.RobloxBrickColorPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-fidelity articulated 3D Roblox character builder, inspired by RuStudio's
 * `rig.rs`, `avatar.rs` (`AvatarLook`), and `avatar_apply.luau`:
 *
 * - Smooth cylindrical Roblox head with dome bevels and a UV-mapped classic/dynamic face plane.
 * - Beveled/chamfered limbs & torso (eliminating harsh flat Minecraft-like boxes and gaps).
 * - Full R6 (6 core parts) & R15 (15 articulated parts) separation.
 * - Applies all 6 Roblox `AvatarScales` (height, width, head, depth, proportion, bodyType).
 * - Renders clothing layers (classic shirt/pants/t-shirt + layered jackets/sweaters/shoes)
 *   and stylized 3D accessories (hair, hats, glasses, neck, shoulder, back, waist) with
 *   exact `meta` position/rotation/scale adjustments when available.
 */
object RobloxRigBuilder {

    const val PROCEDURAL_FACE_KEY = "proc://roblox_classic_face"

    fun buildRigModel(
        avatarType: AvatarType,
        bodyColors: AvatarBodyColors,
    ): ParsedAvatarModel = buildLookModel(
        AvatarLook.fromConfig(
            AvatarConfig(avatarType = avatarType, bodyColors = bodyColors)
        )
    )

    fun buildLookModel(look: AvatarLook): ParsedAvatarModel {
        val groups = ArrayList<MeshGroup>(32)
        val bc = look.bodyColorsRgb
        val s = look.scales.clamped()

        val headMat = matFromArgb("head", bc.head)
        val torsoMat = matFromArgb("torso", bc.torso)
        val lArmMat = matFromArgb("larm", bc.leftArm)
        val rArmMat = matFromArgb("rarm", bc.rightArm)
        val lLegMat = matFromArgb("lleg", bc.leftLeg)
        val rLegMat = matFromArgb("rleg", bc.rightLeg)

        // Check clothing/layered state for subtle authentic garment shading
        val hasShirt = look.classicShirt != null || look.defaultShirtApplied ||
            look.layeredClothing.any {
                val sl = AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)
                sl == AvatarAssetSlot.LAYERED_SHIRT || sl == AvatarAssetSlot.LAYERED_SWEATER ||
                    sl == AvatarAssetSlot.LAYERED_JACKET || sl == AvatarAssetSlot.LAYERED_DRESS
            }
        val hasPants = look.classicPants != null || look.defaultPantsApplied ||
            look.layeredClothing.any {
                val sl = AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)
                sl == AvatarAssetSlot.LAYERED_PANTS || sl == AvatarAssetSlot.LAYERED_SHORTS ||
                    sl == AvatarAssetSlot.LAYERED_DRESS
            }
        val hasJacket = look.layeredClothing.any {
            val sl = AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)
            sl == AvatarAssetSlot.LAYERED_JACKET || sl == AvatarAssetSlot.LAYERED_SWEATER
        }
        val hasShoes = look.layeredClothing.any {
            AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.LAYERED_SHOES
        }

        // Classic subtle fabric tinting if player wears default/classic clothing on a plain torso/leg
        val shirtColor = tintGarmentColor(bc.torso, hasShirt, isUpper = true)
        val pantsColor = tintGarmentColor(bc.leftLeg, hasPants, isUpper = false)
        val jacketMat = matFromArgb("layered_jacket", shadeColor(bc.torso, 0.78f))
        val shoeMat = matFromArgb("shoes", 0xFF23262C.toInt())

        val headCenterY: Float
        val torsoTopY: Float
        val waistY: Float
        val shoulderX: Float
        val hipY: Float
        val floorY: Float

        if (look.rigType == AvatarType.R6) {
            val w = 1.0f
            val h = 1.0f
            val d = 1.0f
            val headR = 0.62f * s.head.coerceIn(0.9f, 1.15f)
            val headH = 1.18f * s.head.coerceIn(0.9f, 1.15f)

            val torsoW = 2.0f * w
            val torsoH = 2.0f * h
            val torsoD = 1.0f * d
            val limbW = 0.98f * w
            val limbH = 2.0f * h
            val limbD = 0.98f * d

            torsoTopY = 1.0f
            waistY = -1.0f
            hipY = -1.0f
            headCenterY = torsoTopY + headH * 0.50f + 0.04f
            shoulderX = torsoW * 0.5f + limbW * 0.5f + 0.01f
            floorY = -3.02f

            // Neck joint cylinder
            groups.add(cylinderGroup("neck", headMat, 0f, torsoTopY + 0.06f, 0f, 0.28f, 0.24f, 12))
            // Smooth cylindrical Roblox Head + face decal quad
            groups.add(robloxHeadGroup("head", headMat, 0f, headCenterY, 0f, headR, headH))
            groups.add(faceQuadGroup(0f, headCenterY, headR + 0.012f, headR * 1.48f, headH * 0.78f))

            // Torso (with classic shirt/jacket accent if worn)
            val effectiveTorsoMat = if (look.classicShirt != null && bc.torso == bc.head) {
                matFromArgb("torso_shirt", shirtColor)
            } else torsoMat
            groups.add(beveledBoxGroup("torso", effectiveTorsoMat, 0f, 0f, 0f, torsoW, torsoH, torsoD, 0.08f))
            if (look.classicTShirt != null) {
                groups.add(frontBadgeGroup("tshirt_print", matFromArgb("tshirt_mat", 0xFFFF5500.toInt()), 0f, 0.14f, torsoD * 0.5f + 0.012f, torsoW * 0.62f, torsoH * 0.52f))
            }
            if (hasJacket) {
                groups.add(beveledBoxGroup("jacket_shell", jacketMat, 0f, 0.04f, 0f, torsoW + 0.12f, torsoH * 0.92f, torsoD + 0.12f, 0.10f))
            }

            // Arms joined tightly to shoulders
            groups.add(beveledBoxGroup("larm", lArmMat, -shoulderX, 0f, 0f, limbW, limbH, limbD, 0.08f))
            groups.add(beveledBoxGroup("rarm", rArmMat, shoulderX, 0f, 0f, limbW, limbH, limbD, 0.08f))

            // Legs joined tightly to hips
            val effectiveLegMatL = if (look.classicPants != null && bc.leftLeg == bc.head) matFromArgb("lleg_p", pantsColor) else lLegMat
            val effectiveLegMatR = if (look.classicPants != null && bc.rightLeg == bc.head) matFromArgb("rleg_p", pantsColor) else rLegMat
            groups.add(beveledBoxGroup("lleg", effectiveLegMatL, -0.50f, -2.0f, 0f, limbW, limbH, limbD, 0.08f))
            groups.add(beveledBoxGroup("rleg", effectiveLegMatR, 0.50f, -2.0f, 0f, limbW, limbH, limbD, 0.08f))
            if (hasShoes) {
                groups.add(beveledBoxGroup("lshoe", shoeMat, -0.50f, -2.84f, 0.08f, limbW + 0.08f, 0.36f, limbD + 0.20f, 0.06f))
                groups.add(beveledBoxGroup("rshoe", shoeMat, 0.50f, -2.84f, 0.08f, limbW + 0.08f, 0.36f, limbD + 0.20f, 0.06f))
            }
        } else {
            // R15 with authentic Roblox scale transforms (RuStudio `rig.rs`)
            val taper = 1.0f - (s.proportion * 0.16f + s.bodyType * 0.12f)
            val wScale = s.width
            val hScale = s.height
            val dScale = s.depth

            val upperTorsoW = 1.94f * wScale * (0.94f + s.bodyType * 0.08f)
            val upperTorsoH = 1.32f * hScale
            val upperTorsoD = 0.96f * dScale

            val lowerTorsoW = 1.72f * wScale * taper
            val lowerTorsoH = 0.56f * hScale
            val lowerTorsoD = 0.88f * dScale

            val upperArmW = 0.84f * wScale * taper
            val upperArmH = 0.86f * hScale
            val lowerArmW = 0.78f * wScale * taper
            val lowerArmH = 0.82f * hScale
            val handW = 0.72f * wScale * taper
            val handH = 0.30f * hScale

            val upperLegW = 0.84f * wScale * taper
            val upperLegH = 0.96f * hScale
            val lowerLegW = 0.76f * wScale * taper
            val lowerLegH = 0.86f * hScale
            val footH = 0.28f * hScale

            val headR = 0.59f * s.head
            val headH = 1.12f * s.head

            val upperTorsoCenterY = 0.44f * hScale
            val lowerTorsoCenterY = upperTorsoCenterY - (upperTorsoH + lowerTorsoH) * 0.5f + 0.06f
            torsoTopY = upperTorsoCenterY + upperTorsoH * 0.5f
            waistY = lowerTorsoCenterY
            hipY = lowerTorsoCenterY - lowerTorsoH * 0.5f
            headCenterY = torsoTopY + headH * 0.5f + 0.03f
            shoulderX = upperTorsoW * 0.5f + upperArmW * 0.5f - 0.04f

            // Neck joint
            groups.add(cylinderGroup("neck", headMat, 0f, torsoTopY + 0.05f, 0f, 0.26f * wScale, 0.22f * hScale, 12))
            // Smooth cylindrical Roblox Head + face quad (DynamicHead gets slightly sleeker bevel)
            val headRad = if (look.hasDynamicHead) headR * 0.97f else headR
            groups.add(robloxHeadGroup("head", headMat, 0f, headCenterY, 0f, headRad, headH))
            groups.add(faceQuadGroup(0f, headCenterY, headRad + 0.014f, headRad * 1.46f, headH * 0.76f))

            // Upper & Lower Torso with slight rounded taper
            val effectiveTorsoMat = if (look.classicShirt != null && bc.torso == bc.head) matFromArgb("torso_shirt", shirtColor) else torsoMat
            groups.add(beveledBoxGroup("upper_torso", effectiveTorsoMat, 0f, upperTorsoCenterY, 0f, upperTorsoW, upperTorsoH, upperTorsoD, 0.11f))
            groups.add(beveledBoxGroup("lower_torso", effectiveTorsoMat, 0f, lowerTorsoCenterY, 0f, lowerTorsoW, lowerTorsoH, lowerTorsoD, 0.09f))
            if (look.classicTShirt != null) {
                groups.add(frontBadgeGroup("tshirt_print", matFromArgb("tshirt_mat", 0xFFFF5500.toInt()), 0f, upperTorsoCenterY, upperTorsoD * 0.5f + 0.014f, upperTorsoW * 0.58f, upperTorsoH * 0.68f))
            }
            if (hasJacket) {
                groups.add(beveledBoxGroup("layered_jacket", jacketMat, 0f, (upperTorsoCenterY + lowerTorsoCenterY) * 0.5f + 0.06f, 0f, upperTorsoW + 0.14f, upperTorsoH + lowerTorsoH * 0.85f, upperTorsoD + 0.14f, 0.12f))
            }

            // Left & Right Arms (3 articulated segments each, tightly coupled)
            val uArmY = upperTorsoCenterY + 0.18f * hScale
            val lArmY = uArmY - (upperArmH + lowerArmH) * 0.5f + 0.08f
            val handY = lArmY - (lowerArmH + handH) * 0.5f + 0.05f
            val armZ = 0.0f

            // Left arm
            groups.add(beveledBoxGroup("l_upper_arm", lArmMat, -shoulderX, uArmY, armZ, upperArmW, upperArmH, upperArmW * dScale, 0.10f))
            groups.add(beveledBoxGroup("l_lower_arm", lArmMat, -shoulderX * 1.01f, lArmY, armZ + 0.02f, lowerArmW, lowerArmH, lowerArmW * dScale, 0.09f))
            groups.add(beveledBoxGroup("l_hand", lArmMat, -shoulderX * 1.01f, handY, armZ + 0.03f, handW, handH, handW * dScale, 0.07f))
            // Right arm
            groups.add(beveledBoxGroup("r_upper_arm", rArmMat, shoulderX, uArmY, armZ, upperArmW, upperArmH, upperArmW * dScale, 0.10f))
            groups.add(beveledBoxGroup("r_lower_arm", rArmMat, shoulderX * 1.01f, lArmY, armZ + 0.02f, lowerArmW, lowerArmH, lowerArmW * dScale, 0.09f))
            groups.add(beveledBoxGroup("r_hand", rArmMat, shoulderX * 1.01f, handY, armZ + 0.03f, handW, handH, handW * dScale, 0.07f))

            if (hasJacket) {
                groups.add(beveledBoxGroup("l_sleeve", jacketMat, -shoulderX, uArmY, armZ, upperArmW + 0.10f, upperArmH + 0.06f, upperArmW * dScale + 0.10f, 0.10f))
                groups.add(beveledBoxGroup("r_sleeve", jacketMat, shoulderX, uArmY, armZ, upperArmW + 0.10f, upperArmH + 0.06f, upperArmW * dScale + 0.10f, 0.10f))
            }

            // Left & Right Legs (3 articulated segments each, tightly coupled)
            val legOffsetX = lowerTorsoW * 0.27f
            val uLegY = hipY - upperLegH * 0.5f + 0.05f
            val lLegY = uLegY - (upperLegH + lowerLegH) * 0.5f + 0.07f
            val footY = lLegY - (lowerLegH + footH) * 0.5f + 0.04f
            floorY = footY - footH * 0.5f - 0.02f

            val lLegResolved = if (look.classicPants != null && bc.leftLeg == bc.head) matFromArgb("lleg_p", pantsColor) else lLegMat
            val rLegResolved = if (look.classicPants != null && bc.rightLeg == bc.head) matFromArgb("rleg_p", pantsColor) else rLegMat

            groups.add(beveledBoxGroup("l_upper_leg", lLegResolved, -legOffsetX, uLegY, 0f, upperLegW, upperLegH, upperLegW * dScale, 0.10f))
            groups.add(beveledBoxGroup("l_lower_leg", lLegResolved, -legOffsetX, lLegY, 0f, lowerLegW, lowerLegH, lowerLegW * dScale, 0.08f))
            groups.add(beveledBoxGroup("l_foot", if (hasShoes) shoeMat else lLegResolved, -legOffsetX, footY, 0.09f * dScale, lowerLegW + (if (hasShoes) 0.08f else 0.02f), footH + (if (hasShoes) 0.06f else 0f), lowerLegW * dScale + (if (hasShoes) 0.26f else 0.16f), 0.06f))

            groups.add(beveledBoxGroup("r_upper_leg", rLegResolved, legOffsetX, uLegY, 0f, upperLegW, upperLegH, upperLegW * dScale, 0.10f))
            groups.add(beveledBoxGroup("r_lower_leg", rLegResolved, legOffsetX, lLegY, 0f, lowerLegW, lowerLegH, lowerLegW * dScale, 0.08f))
            groups.add(beveledBoxGroup("r_foot", if (hasShoes) shoeMat else rLegResolved, legOffsetX, footY, 0.09f * dScale, lowerLegW + (if (hasShoes) 0.08f else 0.02f), footH + (if (hasShoes) 0.06f else 0f), lowerLegW * dScale + (if (hasShoes) 0.26f else 0.16f), 0.06f))
        }

        // --- Stylized 3D Accessories honoring Roblox `meta` position/rotation/scale ---
        addStylizedAccessories(groups, look, headCenterY, torsoTopY, waistY, shoulderX, s.head)

        // --- Soft contact shadow disc resting cleanly beneath feet ---
        groups.add(shadowDiscGroup(floorY, 1.55f * s.width.coerceIn(0.85f, 1.25f)))

        val dist = (8.3f * maxOf(s.height, s.width, 0.9f)).coerceIn(7.4f, 10.2f)
        return ParsedAvatarModel(
            groups = groups,
            recommendedDistance = dist,
            initialYawDegrees = 16f,
            floorY = floorY,
            isRealObjMesh = false,
        )
    }

    private fun addStylizedAccessories(
        groups: MutableList<MeshGroup>,
        look: AvatarLook,
        headCenterY: Float,
        torsoTopY: Float,
        waistY: Float,
        shoulderX: Float,
        headScale: Float,
    ) {
        val hScale = headScale.coerceIn(0.85f, 1.2f)

        // Hair accessories (first 2 layered nicely around head)
        look.hairAssets.take(2).forEachIndexed { idx, item ->
            val m = item.meta
            val ox = (m?.position?.x ?: 0f).coerceIn(-0.4f, 0.4f)
            val oy = (m?.position?.y ?: 0f).coerceIn(-0.4f, 0.4f)
            val oz = (m?.position?.z ?: 0f).coerceIn(-0.4f, 0.4f)
            val sx = (m?.scale?.x ?: 1f).coerceIn(0.7f, 1.35f) * hScale
            val sy = (m?.scale?.y ?: 1f).coerceIn(0.7f, 1.35f) * hScale
            val sz = (m?.scale?.z ?: 1f).coerceIn(0.7f, 1.35f) * hScale

            val hairColor = deterministicAccentColor(item.id, palette = HAIR_PALETTE)
            val hairMat = matFromArgb("hair_${item.id}", hairColor)
            val crownY = headCenterY + 0.42f * hScale + oy + idx * 0.05f
            groups.add(beveledBoxGroup("hair_crown_${item.id}", hairMat, ox, crownY, -0.04f + oz, 1.34f * sx, 0.56f * sy, 1.34f * sz, 0.16f))
            // Back volume
            groups.add(beveledBoxGroup("hair_back_${item.id}", hairMat, ox, headCenterY + 0.02f + oy, -0.44f * hScale + oz, 1.26f * sx, 0.96f * sy, 0.50f * sz, 0.14f))
            // Side bangs framing head
            groups.add(beveledBoxGroup("hair_side_l_${item.id}", hairMat, -0.60f * hScale + ox, headCenterY + 0.12f + oy, 0.12f * hScale + oz, 0.24f * sx, 0.62f * sy, 0.66f * sz, 0.07f))
            groups.add(beveledBoxGroup("hair_side_r_${item.id}", hairMat, 0.60f * hScale + ox, headCenterY + 0.12f + oy, 0.12f * hScale + oz, 0.24f * sx, 0.62f * sy, 0.66f * sz, 0.07f))
        }

        // Hats (up to 3 stacked with meta offset)
        look.hatAssets.take(3).forEachIndexed { idx, item ->
            val m = item.meta
            val ox = (m?.position?.x ?: 0f).coerceIn(-0.4f, 0.4f)
            val oy = (m?.position?.y ?: 0f).coerceIn(-0.4f, 0.4f)
            val oz = (m?.position?.z ?: 0f).coerceIn(-0.4f, 0.4f)
            val sc = ((m?.scale?.x ?: 1f) + (m?.scale?.y ?: 1f)) * 0.5f
            val hatScale = sc.coerceIn(0.75f, 1.35f) * hScale
            val hatColor = deterministicAccentColor(item.id, palette = HAT_PALETTE)
            val hatMat = matFromArgb("hat_${item.id}", hatColor)
            val brimY = headCenterY + 0.56f * hScale + oy + idx * 0.16f
            groups.add(cylinderGroup("hat_brim_${item.id}", hatMat, ox, brimY, oz, 0.86f * hatScale, 0.12f * hatScale, 16))
            groups.add(cylinderGroup("hat_top_${item.id}", matFromArgb("hat_top_${item.id}", shadeColor(hatColor, 1.08f)), ox, brimY + 0.34f * hatScale, oz, 0.58f * hatScale, 0.58f * hatScale, 16))
        }

        // Other typed accessories (Face, Neck, Shoulder, Back, Waist)
        val limitedAccessories = look.accessories.take(10)
        limitedAccessories.forEach { item ->
            val slot = AvatarAssetSlot.fromAssetTypeId(item.assetTypeId)
            val m = item.meta
            val ox = (m?.position?.x ?: 0f).coerceIn(-0.4f, 0.4f)
            val oy = (m?.position?.y ?: 0f).coerceIn(-0.4f, 0.4f)
            val oz = (m?.position?.z ?: 0f).coerceIn(-0.4f, 0.4f)
            val color = deterministicAccentColor(item.id, palette = ACCESSORY_PALETTE)
            val mat = matFromArgb("acc_${item.id}", color)

            when (slot) {
                AvatarAssetSlot.FACE_ACCESSORY -> {
                    // Glasses / shades across eyes
                    val y = headCenterY + 0.10f * hScale + oy
                    val z = 0.62f * hScale + oz
                    groups.add(beveledBoxGroup("glasses_l_${item.id}", matFromArgb("lens_l", 0xFF1A1D24.toInt()), -0.24f * hScale + ox, y, z, 0.36f * hScale, 0.20f * hScale, 0.08f, 0.03f))
                    groups.add(beveledBoxGroup("glasses_r_${item.id}", matFromArgb("lens_r", 0xFF1A1D24.toInt()), 0.24f * hScale + ox, y, z, 0.36f * hScale, 0.20f * hScale, 0.08f, 0.03f))
                    groups.add(beveledBoxGroup("glasses_bridge_${item.id}", mat, ox, y + 0.02f, z, 0.18f * hScale, 0.05f, 0.06f, 0.01f))
                }
                AvatarAssetSlot.NECK_ACCESSORY -> {
                    groups.add(cylinderGroup("neck_acc_${item.id}", mat, ox, torsoTopY + 0.08f + oy, oz, 0.56f * hScale, 0.20f, 14))
                }
                AvatarAssetSlot.SHOULDER_ACCESSORY -> {
                    groups.add(beveledBoxGroup("shoulder_acc_${item.id}", mat, shoulderX * 0.96f + ox, torsoTopY + 0.16f + oy, oz, 0.44f, 0.42f, 0.44f, 0.08f))
                }
                AvatarAssetSlot.BACK_ACCESSORY -> {
                    groups.add(beveledBoxGroup("back_acc_${item.id}", mat, ox, torsoTopY - 0.68f + oy, -0.74f + oz, 1.32f, 1.24f, 0.42f, 0.10f))
                }
                AvatarAssetSlot.WAIST_ACCESSORY -> {
                    groups.add(beveledBoxGroup("waist_acc_${item.id}", mat, ox, waistY + oy, oz, 1.84f, 0.24f, 1.02f, 0.06f))
                }
                AvatarAssetSlot.FRONT_ACCESSORY -> {
                    groups.add(beveledBoxGroup("front_acc_${item.id}", mat, ox, torsoTopY - 0.55f + oy, 0.56f + oz, 0.62f, 0.48f, 0.22f, 0.06f))
                }
                else -> Unit
            }
        }
    }

    private fun matFromArgb(name: String, argb: Int, alpha: Float = 1f): MaterialDef {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return MaterialDef(name, r, g, b, alpha = alpha, textureHash = null)
    }

    private fun shadeColor(argb: Int, factor: Float): Int {
        val r = (((argb shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((argb shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun tintGarmentColor(argb: Int, hasGarment: Boolean, isUpper: Boolean): Int {
        if (!hasGarment) return argb
        return if (isUpper) 0xFF2B2F38.toInt() else 0xFF232B3A.toInt()
    }

    private fun deterministicAccentColor(assetId: Long, palette: List<Int>): Int {
        val idx = ((assetId and 0x7FFFFFFFL) % palette.size).toInt()
        return palette[idx]
    }

    private val HAIR_PALETTE = listOf(
        0xFF3A2A20.toInt(),
        0xFF211C1A.toInt(),
        0xFF6B4226.toInt(),
        0xFFB58148.toInt(),
        0xFF4A3122.toInt(),
        0xFF1F242C.toInt(),
    )

    private val HAT_PALETTE = listOf(
        0xFF1E2229.toInt(),
        0xFFFF5500.toInt(),
        0xFF2E4D78.toInt(),
        0xFF8C2F39.toInt(),
        0xFF2F5E4E.toInt(),
    )

    private val ACCESSORY_PALETTE = listOf(
        0xFFFF5500.toInt(),
        0xFF2C3440.toInt(),
        0xFFD9B44A.toInt(),
        0xFF3C6E91.toInt(),
        0xFF7B3F61.toInt(),
    )

    // --- Geometry Primitives ---

    /** Classic rounded Roblox head (smooth cylinder with top/bottom domed bevels). */
    private fun robloxHeadGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        height: Float,
        segments: Int = 18,
    ): MeshGroup {
        val out = ArrayList<Float>(segments * 24 * 8)
        val halfH = height * 0.5f
        val bevel = (radius * 0.24f).coerceAtMost(halfH * 0.42f)

        // Vertical profile rings: bottom center -> bottom bevel -> straight sides -> top bevel -> top center
        val rings = listOf(
            floatArrayOf(0f, -halfH, 0f, -1f),
            floatArrayOf(radius * 0.72f, -halfH, 0.3f, -0.95f),
            floatArrayOf(radius * 0.94f, -halfH + bevel * 0.5f, 0.78f, -0.62f),
            floatArrayOf(radius, -halfH + bevel, 1f, 0f),
            floatArrayOf(radius, halfH - bevel, 1f, 0f),
            floatArrayOf(radius * 0.94f, halfH - bevel * 0.5f, 0.78f, 0.62f),
            floatArrayOf(radius * 0.72f, halfH, 0.3f, 0.95f),
            floatArrayOf(0f, halfH, 0f, 1f),
        )

        for (ri in 0 until rings.size - 1) {
            val r0 = rings[ri]
            val r1 = rings[ri + 1]
            for (si in 0 until segments) {
                val a0 = (2.0 * PI * si / segments).toFloat()
                val a1 = (2.0 * PI * (si + 1) / segments).toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                fun push(ring: FloatArray, c: Float, s: Float, u: Float, v: Float) {
                    out.add(cx + ring[0] * s)
                    out.add(cy + ring[1])
                    out.add(cz + ring[0] * c)
                    out.add(ring[2] * s)
                    out.add(ring[3])
                    out.add(ring[2] * c)
                    out.add(u)
                    out.add(v)
                }

                val u0 = si.toFloat() / segments
                val u1 = (si + 1).toFloat() / segments
                val v0 = ri.toFloat() / (rings.size - 1)
                val v1 = (ri + 1).toFloat() / (rings.size - 1)

                push(r0, c0, s0, u0, v0)
                push(r0, c1, s1, u1, v0)
                push(r1, c1, s1, u1, v1)

                push(r0, c0, s0, u0, v0)
                push(r1, c1, s1, u1, v1)
                push(r1, c0, s0, u0, v1)
            }
        }
        return MeshGroup(name, mat, out.toFloatArray(), out.size / 8)
    }

    /** Gently curved front face quad mapped to the procedural Roblox face texture. */
    private fun faceQuadGroup(
        cx: Float,
        cy: Float,
        cz: Float,
        width: Float,
        height: Float,
    ): MeshGroup {
        val cols = 6
        val hw = width * 0.5f
        val hh = height * 0.5f
        val out = ArrayList<Float>(cols * 6 * 8)
        for (i in 0 until cols) {
            val t0 = i.toFloat() / cols
            val t1 = (i + 1).toFloat() / cols
            val x0 = cx - hw + width * t0
            val x1 = cx - hw + width * t1
            // Slight cylindrical wrap curve around the front of the head
            val zOff0 = -((t0 - 0.5f) * (t0 - 0.5f)) * width * 0.30f
            val zOff1 = -((t1 - 0.5f) * (t1 - 0.5f)) * width * 0.30f
            val y0 = cy - hh
            val y1 = cy + hh

            fun push(x: Float, y: Float, z: Float, u: Float, v: Float) {
                out.add(x); out.add(y); out.add(z)
                out.add(0f); out.add(0f); out.add(1f)
                out.add(u); out.add(v)
            }
            push(x0, y0, cz + zOff0, t0, 1f)
            push(x1, y0, cz + zOff1, t1, 1f)
            push(x1, y1, cz + zOff1, t1, 0f)
            push(x0, y0, cz + zOff0, t0, 1f)
            push(x1, y1, cz + zOff1, t1, 0f)
            push(x0, y1, cz + zOff0, t0, 0f)
        }
        val faceMat = MaterialDef(
            name = "classic_face",
            diffuseR = 1f,
            diffuseG = 1f,
            diffuseB = 1f,
            alpha = 1f,
            textureHash = PROCEDURAL_FACE_KEY,
            isProceduralFace = true,
        )
        return MeshGroup("face_decal", faceMat, out.toFloatArray(), out.size / 8)
    }

    private fun frontBadgeGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        w: Float,
        h: Float,
    ): MeshGroup {
        val hw = w * 0.5f; val hh = h * 0.5f
        val x0 = cx - hw; val x1 = cx + hw
        val y0 = cy - hh; val y1 = cy + hh
        val out = floatArrayOf(
            x0, y0, cz, 0f, 0f, 1f, 0f, 1f,
            x1, y0, cz, 0f, 0f, 1f, 1f, 1f,
            x1, y1, cz, 0f, 0f, 1f, 1f, 0f,
            x0, y0, cz, 0f, 0f, 1f, 0f, 1f,
            x1, y1, cz, 0f, 0f, 1f, 1f, 0f,
            x0, y1, cz, 0f, 0f, 1f, 0f, 0f,
        )
        return MeshGroup(name, mat, out, 6)
    }

    private fun cylinderGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        height: Float,
        segments: Int = 14,
    ): MeshGroup {
        val out = ArrayList<Float>(segments * 12 * 8)
        val hh = height * 0.5f
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
                out.add(cx + x); out.add(cy + y); out.add(cz + z)
                out.add(nx); out.add(ny); out.add(nz)
                out.add(0f); out.add(0f)
            }
            // Side
            push(radius * s0, -hh, radius * c0, s0, 0f, c0)
            push(radius * s1, -hh, radius * c1, s1, 0f, c1)
            push(radius * s1, hh, radius * c1, s1, 0f, c1)
            push(radius * s0, -hh, radius * c0, s0, 0f, c0)
            push(radius * s1, hh, radius * c1, s1, 0f, c1)
            push(radius * s0, hh, radius * c0, s0, 0f, c0)
            // Top cap
            push(0f, hh, 0f, 0f, 1f, 0f)
            push(radius * s0, hh, radius * c0, 0f, 1f, 0f)
            push(radius * s1, hh, radius * c1, 0f, 1f, 0f)
            // Bottom cap
            push(0f, -hh, 0f, 0f, -1f, 0f)
            push(radius * s1, -hh, radius * c1, 0f, -1f, 0f)
            push(radius * s0, -hh, radius * c0, 0f, -1f, 0f)
        }
        return MeshGroup(name, mat, out.toFloatArray(), out.size / 8)
    }

    /** Soft semi-transparent ground shadow disc beneath avatar feet. */
    private fun shadowDiscGroup(y: Float, radius: Float, segments: Int = 20): MeshGroup {
        val out = ArrayList<Float>(segments * 3 * 8)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            out.add(0f); out.add(y); out.add(0f)
            out.add(0f); out.add(1f); out.add(0f)
            out.add(0.5f); out.add(0.5f)
            out.add(radius * sin(a0)); out.add(y); out.add(radius * cos(a0))
            out.add(0f); out.add(1f); out.add(0f)
            out.add(0.5f + 0.5f * sin(a0)); out.add(0.5f + 0.5f * cos(a0))
            out.add(radius * sin(a1)); out.add(y); out.add(radius * cos(a1))
            out.add(0f); out.add(1f); out.add(0f)
            out.add(0.5f + 0.5f * sin(a1)); out.add(0.5f + 0.5f * cos(a1))
        }
        return MeshGroup(
            materialName = "floor_shadow",
            material = MaterialDef("floor_shadow", 0f, 0f, 0f, alpha = 0.22f),
            vertices = out.toFloatArray(),
            vertexCount = segments * 3,
        )
    }

    /**
     * Beveled/chamfered rounded box for authentic Roblox plastic parts (catches light smoothly
     * on edges instead of rendering flat sharp cubes).
     */
    private fun beveledBoxGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        w: Float,
        h: Float,
        d: Float,
        bevelRaw: Float,
    ): MeshGroup {
        val hx = w * 0.5f
        val hy = h * 0.5f
        val hz = d * 0.5f
        val b = bevelRaw.coerceIn(0.01f, minOf(hx, hy, hz) * 0.40f)
        val ix = hx - b
        val iy = hy - b
        val iz = hz - b
        val out = ArrayList<Float>(108 * 8)

        fun tri(
            p0: FloatArray, p1: FloatArray, p2: FloatArray,
            n0: FloatArray, n1: FloatArray, n2: FloatArray,
        ) {
            fun add(p: FloatArray, n: FloatArray) {
                out.add(cx + p[0]); out.add(cy + p[1]); out.add(cz + p[2])
                out.add(n[0]); out.add(n[1]); out.add(n[2])
                out.add(0f); out.add(0f)
            }
            add(p0, n0); add(p1, n1); add(p2, n2)
        }

        fun quad(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            n: FloatArray,
        ) {
            tri(p0, p1, p2, n, n, n)
            tri(p0, p2, p3, n, n, n)
        }

        fun chamferQuad(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            n0: FloatArray, n1: FloatArray,
        ) {
            tri(p0, p1, p2, n0, n0, n1)
            tri(p0, p2, p3, n0, n1, n1)
        }

        val nXp = floatArrayOf(1f, 0f, 0f)
        val nXn = floatArrayOf(-1f, 0f, 0f)
        val nYp = floatArrayOf(0f, 1f, 0f)
        val nYn = floatArrayOf(0f, -1f, 0f)
        val nZp = floatArrayOf(0f, 0f, 1f)
        val nZn = floatArrayOf(0f, 0f, -1f)

        // 6 main inner faces
        quad(floatArrayOf(-ix, -iy, hz), floatArrayOf(ix, -iy, hz), floatArrayOf(ix, iy, hz), floatArrayOf(-ix, iy, hz), nZp)
        quad(floatArrayOf(ix, -iy, -hz), floatArrayOf(-ix, -iy, -hz), floatArrayOf(-ix, iy, -hz), floatArrayOf(ix, iy, -hz), nZn)
        quad(floatArrayOf(hx, -iy, iz), floatArrayOf(hx, -iy, -iz), floatArrayOf(hx, iy, -iz), floatArrayOf(hx, iy, iz), nXp)
        quad(floatArrayOf(-hx, -iy, -iz), floatArrayOf(-hx, -iy, iz), floatArrayOf(-hx, iy, iz), floatArrayOf(-hx, iy, -iz), nXn)
        quad(floatArrayOf(-ix, hy, iz), floatArrayOf(ix, hy, iz), floatArrayOf(ix, hy, -iz), floatArrayOf(-ix, hy, -iz), nYp)
        quad(floatArrayOf(-ix, -hy, -iz), floatArrayOf(ix, -hy, -iz), floatArrayOf(ix, -hy, iz), floatArrayOf(-ix, -hy, iz), nYn)

        // 12 beveled edges (smooth normal interpolation for crisp specular highlights)
        // Front top/bottom/left/right
        chamferQuad(floatArrayOf(-ix, iy, hz), floatArrayOf(ix, iy, hz), floatArrayOf(ix, hy, iz), floatArrayOf(-ix, hy, iz), nZp, nYp)
        chamferQuad(floatArrayOf(-ix, -hy, iz), floatArrayOf(ix, -hy, iz), floatArrayOf(ix, -iy, hz), floatArrayOf(-ix, -iy, hz), nYn, nZp)
        chamferQuad(floatArrayOf(-hx, -iy, iz), floatArrayOf(-ix, -iy, hz), floatArrayOf(-ix, iy, hz), floatArrayOf(-hx, iy, iz), nXn, nZp)
        chamferQuad(floatArrayOf(ix, -iy, hz), floatArrayOf(hx, -iy, iz), floatArrayOf(hx, iy, iz), floatArrayOf(ix, iy, hz), nZp, nXp)

        // Back top/bottom/left/right
        chamferQuad(floatArrayOf(ix, iy, -hz), floatArrayOf(-ix, iy, -hz), floatArrayOf(-ix, hy, -iz), floatArrayOf(ix, hy, -iz), nZn, nYp)
        chamferQuad(floatArrayOf(ix, -hy, -iz), floatArrayOf(-ix, -hy, -iz), floatArrayOf(-ix, -iy, -hz), floatArrayOf(ix, -iy, -hz), nYn, nZn)
        chamferQuad(floatArrayOf(hx, -iy, -iz), floatArrayOf(ix, -iy, -hz), floatArrayOf(ix, iy, -hz), floatArrayOf(hx, iy, -iz), nXp, nZn)
        chamferQuad(floatArrayOf(-ix, -iy, -hz), floatArrayOf(-hx, -iy, -iz), floatArrayOf(-hx, iy, -iz), floatArrayOf(-ix, iy, -hz), nZn, nXn)

        // Side top/bottom
        chamferQuad(floatArrayOf(hx, iy, iz), floatArrayOf(hx, iy, -iz), floatArrayOf(ix, hy, -iz), floatArrayOf(ix, hy, iz), nXp, nYp)
        chamferQuad(floatArrayOf(hx, -iy, -iz), floatArrayOf(hx, -iy, iz), floatArrayOf(ix, -hy, iz), floatArrayOf(ix, -hy, -iz), nXp, nYn)
        chamferQuad(floatArrayOf(-hx, iy, -iz), floatArrayOf(-hx, iy, iz), floatArrayOf(-ix, hy, iz), floatArrayOf(-ix, hy, -iz), nXn, nYp)
        chamferQuad(floatArrayOf(-hx, -iy, iz), floatArrayOf(-hx, -iy, -iz), floatArrayOf(-ix, -hy, -iz), floatArrayOf(-ix, -hy, iz), nXn, nYn)

        // 8 corner triangles
        fun corner(sx: Float, sy: Float, sz: Float) {
            val px = floatArrayOf(sx * hx, sy * iy, sz * iz)
            val py = floatArrayOf(sx * ix, sy * hy, sz * iz)
            val pz = floatArrayOf(sx * ix, sy * iy, sz * hz)
            val n = floatArrayOf(sx * 0.577f, sy * 0.577f, sz * 0.577f)
            if (sx * sy * sz > 0f) {
                tri(px, py, pz, n, n, n)
            } else {
                tri(px, pz, py, n, n, n)
            }
        }
        for (sx in listOf(-1f, 1f)) {
            for (sy in listOf(-1f, 1f)) {
                for (sz in listOf(-1f, 1f)) {
                    corner(sx, sy, sz)
                }
            }
        }

        return MeshGroup(name, mat, out.toFloatArray(), out.size / 8)
    }
}
