package com.example.avatar3d

import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarAssetSlot
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Articulated 3D Roblox character builder implementing distinct, authentic
 * R6 (6 body parts, 6 Motor6D joints) and R15 (15 body parts, 15 Motor6D joints) rigs
 * inspired by RuStudio's `rig.rs`, `avatar.rs`, and `avatar_apply.luau`.
 *
 * - Real `Motor6D` `C0` / `C1` joint offsets matching Roblox stud proportions.
 * - Real `*RigAttachment` anchor points so accessories (including real fetched
 *   `assets-thumbnail-3d` OBJ/MTL/texture meshes) inherit their parent limb's animation!
 * - Real high-res `FACE` and `CLASSIC_TSHIRT` textures when fetched from Roblox CDN.
 * - Applies all 6 Roblox `AvatarScales` (height, width, head, depth, proportion, bodyType) on R15.
 * - Supports accessory `meta` (position, rotation, scale) adjustments.
 */
object RobloxRigBuilder {

    const val PROCEDURAL_FACE_KEY = "proc://roblox_classic_face"
    const val REAL_FACE_TEXTURE_KEY = "asset://roblox_face_texture"
    const val REAL_TSHIRT_TEXTURE_KEY = "asset://roblox_tshirt_texture"
    const val COMPOSITE_TORSO_KEY = "asset://roblox_outfit_torso"
    const val COMPOSITE_LEFT_ARM_KEY = "asset://roblox_outfit_larm"
    const val COMPOSITE_RIGHT_ARM_KEY = "asset://roblox_outfit_rarm"
    const val COMPOSITE_LEFT_LEG_KEY = "asset://roblox_outfit_lleg"
    const val COMPOSITE_RIGHT_LEG_KEY = "asset://roblox_outfit_rleg"

    fun buildRigModel(
        avatarType: AvatarType,
        bodyColors: AvatarBodyColors,
    ): ParsedAvatarModel = buildLookModel(
        AvatarLook.fromConfig(AvatarConfig(avatarType = avatarType, bodyColors = bodyColors))
    )

    fun buildLookModel(
        look: AvatarLook,
        visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    ): ParsedAvatarModel {
        val rig = if (look.rigType == AvatarType.R6) {
            buildR6Rig(look, visualAssets)
        } else {
            buildR15Rig(look, visualAssets)
        }

        // Bake bind-pose snapshot into flat groups for compatibility / bounds checks
        val bindMatrices = RigSolver.solveWorldMatrices(rig, emptyMap())
        val baked = ArrayList<MeshGroup>(48)
        rig.parts.values.forEach { part ->
            val m = bindMatrices[part.name] ?: Mat4.identity()
            part.localGroups.forEach { g -> baked.add(transformGroup(g, m)) }
        }
        rig.accessories.forEach { acc ->
            val m = RigSolver.solveAccessoryWorldMatrix(acc, bindMatrices)
            acc.groups.forEach { g -> baked.add(transformGroup(g, m)) }
        }
        baked.add(floorShadowGroup(rig.floorY, 2.35f))

        return ParsedAvatarModel(
            groups = baked,
            textureFiles = rig.textureFiles,
            recommendedDistance = rig.recommendedDistance,
            initialYawDegrees = rig.initialYawDegrees,
            floorY = rig.floorY,
            isRealObjMesh = false,
            articulatedRig = rig,
        )
    }

    /**
     * Authentic Roblox R6 Rig:
     * 6 visible parts (`Head`, `Torso`, `Left Arm`, `Right Arm`, `Left Leg`, `Right Leg`)
     * + invisible `HumanoidRootPart`.
     * Exact stud sizes: Torso 2x2x1, Arms/Legs 1x2x1, Head ~1.2x1.2x1.2.
     */
    fun buildR6Rig(
        look: AvatarLook,
        visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    ): ArticulatedAvatarRig {
        val bc = look.bodyColorsRgb
        val s = look.scales.clamped()
        val textures = collectTextureMap(visualAssets)
        val hasShirtTex = !visualAssets.shirtTexturePath.isNullOrBlank()
        val hasPantsTex = !visualAssets.pantsTexturePath.isNullOrBlank()
        val hasTorsoTex = hasShirtTex || hasPantsTex

        val headMat = matFromArgb("head", bc.head)
        val torsoMat = if (hasTorsoTex) texturedOutfitMat("torso_mat", COMPOSITE_TORSO_KEY)
        else matFromArgb(
            "torso_mat",
            tintGarmentIfPlain(bc.torso, bc.head, look.classicShirt != null || look.defaultShirtApplied, true),
        )
        val lArmMat = if (hasShirtTex) texturedOutfitMat("larm", COMPOSITE_LEFT_ARM_KEY) else matFromArgb("larm", bc.leftArm)
        val rArmMat = if (hasShirtTex) texturedOutfitMat("rarm", COMPOSITE_RIGHT_ARM_KEY) else matFromArgb("rarm", bc.rightArm)

        val legPantsColorL = tintGarmentIfPlain(bc.leftLeg, bc.head, look.classicPants != null || look.defaultPantsApplied, false)
        val legPantsColorR = tintGarmentIfPlain(bc.rightLeg, bc.head, look.classicPants != null || look.defaultPantsApplied, false)
        val lLegMat = if (hasPantsTex) texturedOutfitMat("lleg_mat", COMPOSITE_LEFT_LEG_KEY) else matFromArgb("lleg_mat", legPantsColorL)
        val rLegMat = if (hasPantsTex) texturedOutfitMat("rleg_mat", COMPOSITE_RIGHT_LEG_KEY) else matFromArgb("rleg_mat", legPantsColorR)

        val hasJacket = hasLayeredJacket(look)
        val hasShoes = hasLayeredShoes(look)
        val torsoShirtColor = tintGarmentIfPlain(bc.torso, bc.head, look.classicShirt != null || look.defaultShirtApplied, true)

        val headScale = s.head.coerceIn(0.9f, 1.15f)
        val headR = 0.599f * headScale
        val headH = 1.202f * headScale
        val faceKey = if (visualAssets.faceTexturePath != null) REAL_FACE_TEXTURE_KEY else PROCEDURAL_FACE_KEY
        val isProcFace = visualAssets.faceTexturePath == null

        val r6Meshes = BundledCharacterModels.getR6Parts()
        fun r6PartMesh(
            objName: String,
            outName: String,
            mat: MaterialDef,
            sx: Float, sy: Float, sz: Float,
            uvLayout: BoxUvLayout?,
            scaleAll: Float = 1f,
        ): MeshGroup {
            val raw = r6Meshes[objName]
            if (raw != null) {
                return BundledCharacterModels.buildPartMeshGroup(
                    part = raw,
                    groupName = outName,
                    material = mat,
                    scaleX = scaleAll,
                    scaleY = scaleAll,
                    scaleZ = scaleAll,
                    uvLayout = uvLayout,
                )
            }
            return if (objName == "head") {
                robloxHeadGroup(outName, mat, 0f, 0f, 0f, headR, headH)
            } else {
                uvBeveledBoxGroup(outName, mat, 0f, 0f, 0f, sx, sy, sz, 0.08f, uvLayout = uvLayout)
            }
        }

        val torsoGroups = mutableListOf(
            r6PartMesh("torso", "torso", torsoMat, 2.0f, 2.0f, 1.0f, RobloxTemplateUvs.torsoFull())
        )
        if (look.classicTShirt != null) {
            val tMat = if (visualAssets.tShirtTexturePath != null) {
                MaterialDef("tshirt_print", 1f, 1f, 1f, 1f, textureHash = REAL_TSHIRT_TEXTURE_KEY)
            } else {
                matFromArgb("tshirt_print", 0xFFFF5500.toInt())
            }
            torsoGroups.add(frontQuadGroup("tshirt_print", tMat, 0f, 0.14f, 0.506f, 1.32f, 1.18f))
        }
        if (hasJacket) {
            torsoGroups.add(beveledBoxGroup("jacket_shell", matFromArgb("jacket", shadeColor(torsoShirtColor, 0.78f)), 0f, 0.03f, 0f, 2.12f, 1.88f, 1.12f, 0.10f))
        }

        val headGroups = mutableListOf(
            cylinderGroup("neck_collar", headMat, 0f, -0.58f * headScale, 0f, 0.28f * headScale, 0.22f * headScale, 12),
            r6PartMesh("head", "head", headMat, headR * 2f, headH, headR * 2f, null, scaleAll = headScale),
            curvedFaceDecalGroup(headScale = headScale, texKey = faceKey, isProcedural = isProcFace),
        )

        val lArmGroups = listOf(r6PartMesh("left_arm", "larm", lArmMat, 1f, 2f, 1f, RobloxTemplateUvs.leftLimbFull()))
        val rArmGroups = listOf(r6PartMesh("right_arm", "rarm", rArmMat, 1f, 2f, 1f, RobloxTemplateUvs.rightLimbFull()))
        val lLegGroups = mutableListOf(r6PartMesh("left_leg", "lleg", lLegMat, 1f, 2f, 1f, RobloxTemplateUvs.leftLimbFull()))
        val rLegGroups = mutableListOf(r6PartMesh("right_leg", "rleg", rLegMat, 1f, 2f, 1f, RobloxTemplateUvs.rightLimbFull()))
        if (hasShoes) {
            val shoeMat = matFromArgb("shoes", 0xFF23262C.toInt())
            lLegGroups.add(beveledBoxGroup("lshoe", shoeMat, 0f, -0.84f, 0.09f, 1.08f, 0.36f, 1.22f, 0.06f))
            rLegGroups.add(beveledBoxGroup("rshoe", shoeMat, 0f, -0.84f, 0.09f, 1.08f, 0.36f, 1.22f, 0.06f))
        }

        val headAtts = listOf(
            RigAttachment("HatAttachment", "Head", 0f, headH * 0.46f, 0f),
            RigAttachment("HairAttachment", "Head", 0f, headH * 0.39f, -0.02f),
            RigAttachment("FaceFrontAttachment", "Head", 0f, 0.05f * headScale, headR + 0.03f),
            RigAttachment("FaceCenterAttachment", "Head", 0f, 0f, 0f),
        )
        val torsoAtts = listOf(
            RigAttachment("NeckAttachment", "Torso", 0f, 1.0f, 0f),
            RigAttachment("BodyFrontAttachment", "Torso", 0f, 0.08f, 0.54f),
            RigAttachment("BodyBackAttachment", "Torso", 0f, 0.12f, -0.54f),
            RigAttachment("WaistCenterAttachment", "Torso", 0f, -0.92f, 0f),
            RigAttachment("LeftCollarAttachment", "Torso", -1.0f, 1.0f, 0f),
            RigAttachment("RightCollarAttachment", "Torso", 1.0f, 1.0f, 0f),
        )
        val lArmAtts = listOf(RigAttachment("LeftShoulderAttachment", "Left Arm", 0f, 0.96f, 0f))
        val rArmAtts = listOf(RigAttachment("RightShoulderAttachment", "Right Arm", 0f, 0.96f, 0f))

        val parts = linkedMapOf(
            ArticulatedAvatarRig.ROOT_PART_NAME to RigPartNode(
                name = ArticulatedAvatarRig.ROOT_PART_NAME,
                sizeX = 2f, sizeY = 2f, sizeZ = 1f, isBodyPart = false, localGroups = emptyList(),
            ),
            "Torso" to RigPartNode("Torso", 2f, 2f, 1f, true, torsoGroups, torsoAtts),
            "Head" to RigPartNode("Head", headR * 2f, headH, headR * 2f, true, headGroups, headAtts),
            "Left Arm" to RigPartNode("Left Arm", 1f, 2f, 1f, true, lArmGroups, lArmAtts),
            "Right Arm" to RigPartNode("Right Arm", 1f, 2f, 1f, true, rArmGroups, rArmAtts),
            "Left Leg" to RigPartNode("Left Leg", 1f, 2f, 1f, true, lLegGroups),
            "Right Leg" to RigPartNode("Right Leg", 1f, 2f, 1f, true, rLegGroups),
        )

        // Authentic Roblox R6 Motor6D C0 / C1 offsets (pivot at anatomical shoulders, hips & neck!)
        val joints = listOf(
            Motor6DJoint("RootJoint", ArticulatedAvatarRig.ROOT_PART_NAME, "Torso", Mat4.identity(), Mat4.identity()),
            Motor6DJoint("Neck", "Torso", "Head", Mat4.translation(0f, 1.0f, 0f), Mat4.translation(0f, -0.58f * headScale, 0f)),
            Motor6DJoint("Left Shoulder", "Torso", "Left Arm", Mat4.translation(-1.0f, 0.5f, 0f), Mat4.translation(0.5f, 0.5f, 0f)),
            Motor6DJoint("Right Shoulder", "Torso", "Right Arm", Mat4.translation(1.0f, 0.5f, 0f), Mat4.translation(-0.5f, 0.5f, 0f)),
            Motor6DJoint("Left Hip", "Torso", "Left Leg", Mat4.translation(-1.0f, -1.0f, 0f), Mat4.translation(-0.5f, 1.0f, 0f)),
            Motor6DJoint("Right Hip", "Torso", "Right Leg", Mat4.translation(1.0f, -1.0f, 0f), Mat4.translation(0.5f, 1.0f, 0f)),
        )

        val (accessories, realMeshIds) = attachLookAccessories(look, visualAssets, parts, headScale = s.head)

        return ArticulatedAvatarRig(
            rigType = AvatarType.R6,
            parts = parts,
            joints = joints,
            accessories = accessories,
            textureFiles = textures,
            faceTexturePath = visualAssets.faceTexturePath,
            tShirtTexturePath = visualAssets.tShirtTexturePath,
            shirtTexturePath = visualAssets.shirtTexturePath,
            pantsTexturePath = visualAssets.pantsTexturePath,
            skinColorsRgb = bc,
            unavailableAssetIds = visualAssets.unavailableAssetIds,
            realMeshAssetIds = realMeshIds,
            floorY = -3.02f,
            recommendedDistance = 8.4f,
            initialYawDegrees = 16f,
        )
    }

    /**
     * Authentic Roblox R15 Rig:
     * 15 visible parts (`Head`, `UpperTorso`, `LowerTorso`,
     *   `LeftUpperArm`, `LeftLowerArm`, `LeftHand`, `RightUpperArm`, `RightLowerArm`, `RightHand`,
     *   `LeftUpperLeg`, `LeftLowerLeg`, `LeftFoot`, `RightUpperLeg`, `RightLowerLeg`, `RightFoot`)
     * + `HumanoidRootPart`, connected by 15 hierarchical `Motor6D` joints scaled by all 6 `AvatarScales`.
     */
    fun buildR15Rig(
        look: AvatarLook,
        visualAssets: AvatarVisualAssets = AvatarVisualAssets(),
    ): ArticulatedAvatarRig {
        val bc = look.bodyColorsRgb
        val s = look.scales.clamped()
        val textures = collectTextureMap(visualAssets)
        val hasShirtTex = !visualAssets.shirtTexturePath.isNullOrBlank()
        val hasPantsTex = !visualAssets.pantsTexturePath.isNullOrBlank()
        val hasTorsoTex = hasShirtTex || hasPantsTex

        val taper = 1.0f - (s.proportion * 0.14f + s.bodyType * 0.10f)
        val wS = s.width
        val hS = s.height
        val dS = s.depth

        val headR = 0.59f * s.head
        val headH = 1.18f * s.head

        val utW = 1.94f * wS * (0.94f + s.bodyType * 0.08f)
        val utH = 1.34f * hS
        val utD = 0.98f * dS

        val ltW = 1.78f * wS * taper
        val ltH = 0.58f * hS
        val ltD = 0.90f * dS

        val uaW = 0.88f * wS * taper; val uaH = 0.86f * hS; val uaD = 0.88f * dS
        val laW = 0.82f * wS * taper; val laH = 0.82f * hS; val laD = 0.82f * dS
        val hdW = 0.76f * wS * taper; val hdH = 0.30f * hS; val hdD = 0.76f * dS

        val ulW = 0.88f * wS * taper; val ulH = 0.94f * hS; val ulD = 0.88f * dS
        val llW = 0.82f * wS * taper; val llH = 0.86f * hS; val llD = 0.82f * dS
        val ftW = 0.84f * wS * taper; val ftH = 0.28f * hS; val ftD = 1.06f * dS

        val hasJacket = hasLayeredJacket(look)
        val hasShoes = hasLayeredShoes(look)
        val shirtColor = tintGarmentIfPlain(bc.torso, bc.head, look.classicShirt != null || look.defaultShirtApplied, true)
        val pantsL = tintGarmentIfPlain(bc.leftLeg, bc.head, look.classicPants != null || look.defaultPantsApplied, false)
        val pantsR = tintGarmentIfPlain(bc.rightLeg, bc.head, look.classicPants != null || look.defaultPantsApplied, false)
        val faceKey = if (visualAssets.faceTexturePath != null) REAL_FACE_TEXTURE_KEY else PROCEDURAL_FACE_KEY
        val isProcFace = visualAssets.faceTexturePath == null

        val utMat = if (hasTorsoTex) texturedOutfitMat("ut", COMPOSITE_TORSO_KEY) else matFromArgb("ut", shirtColor)
        val ltMat = if (hasTorsoTex) texturedOutfitMat("lt", COMPOSITE_TORSO_KEY) else matFromArgb("lt", shadeColor(shirtColor, 0.90f))
        val luaMat = if (hasShirtTex) texturedOutfitMat("lua", COMPOSITE_LEFT_ARM_KEY) else matFromArgb("lua", bc.leftArm)
        val llaMat = if (hasShirtTex) texturedOutfitMat("lla", COMPOSITE_LEFT_ARM_KEY) else matFromArgb("lla", shadeColor(bc.leftArm, 0.96f))
        val lhMat = if (hasShirtTex) texturedOutfitMat("lh", COMPOSITE_LEFT_ARM_KEY) else matFromArgb("lh", bc.leftArm)
        val ruaMat = if (hasShirtTex) texturedOutfitMat("rua", COMPOSITE_RIGHT_ARM_KEY) else matFromArgb("rua", bc.rightArm)
        val rlaMat = if (hasShirtTex) texturedOutfitMat("rla", COMPOSITE_RIGHT_ARM_KEY) else matFromArgb("rla", shadeColor(bc.rightArm, 0.96f))
        val rhMat = if (hasShirtTex) texturedOutfitMat("rh", COMPOSITE_RIGHT_ARM_KEY) else matFromArgb("rh", bc.rightArm)
        val lulMat = if (hasPantsTex) texturedOutfitMat("lul", COMPOSITE_LEFT_LEG_KEY) else matFromArgb("lul", pantsL)
        val lllMat = if (hasPantsTex) texturedOutfitMat("lll", COMPOSITE_LEFT_LEG_KEY) else matFromArgb("lll", shadeColor(pantsL, 0.95f))
        val rulMat = if (hasPantsTex) texturedOutfitMat("rul", COMPOSITE_RIGHT_LEG_KEY) else matFromArgb("rul", pantsR)
        val rllMat = if (hasPantsTex) texturedOutfitMat("rll", COMPOSITE_RIGHT_LEG_KEY) else matFromArgb("rll", shadeColor(pantsR, 0.95f))

        val r15Meshes = BundledCharacterModels.getR15Parts()
        fun r15PartMesh(
            dummyName: String,
            outName: String,
            mat: MaterialDef,
            sx: Float, sy: Float, sz: Float,
            uvLayout: BoxUvLayout?,
            scaleX: Float = wS, scaleY: Float = hS, scaleZ: Float = dS,
        ): MeshGroup {
            val raw = r15Meshes[dummyName]
            if (raw != null) {
                return BundledCharacterModels.buildPartMeshGroup(
                    part = raw,
                    groupName = outName,
                    material = mat,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    scaleZ = scaleZ,
                    uvLayout = uvLayout,
                )
            }
            return uvBeveledBoxGroup(outName, mat, 0f, 0f, 0f, sx, sy, sz, 0.08f, uvLayout = uvLayout)
        }

        val headGroups = listOf(
            cylinderGroup("neck_collar", matFromArgb("head", bc.head), 0f, -headH * 0.48f, 0f, 0.26f * wS, 0.22f * hS, 12),
            r15PartMesh("Dummy1", "head", matFromArgb("head", bc.head), headR * 2f, headH, headR * 2f, null, scaleX = s.head, scaleY = s.head, scaleZ = s.head),
            curvedFaceDecalGroup(headScale = s.head, texKey = faceKey, isProcedural = isProcFace),
        )
        val utGroups = mutableListOf<MeshGroup>(
            r15PartMesh("Dummy9", "upper_torso", utMat, utW, utH, utD, RobloxTemplateUvs.torsoUpper(), scaleX = wS * (0.94f + s.bodyType * 0.08f), scaleY = hS, scaleZ = dS)
        )
        if (look.classicTShirt != null) {
            val tMat = if (visualAssets.tShirtTexturePath != null) {
                MaterialDef("tshirt_print", 1f, 1f, 1f, 1f, textureHash = REAL_TSHIRT_TEXTURE_KEY)
            } else {
                matFromArgb("tshirt_print", 0xFFFF5500.toInt())
            }
            utGroups.add(frontQuadGroup("tshirt_print", tMat, 0f, 0.04f, utD * 0.5f + 0.015f, utW * 0.62f, utH * 0.72f))
        }
        if (hasJacket) {
            utGroups.add(beveledBoxGroup("jacket_shell", matFromArgb("jacket", shadeColor(shirtColor, 0.78f)), 0f, 0f, 0f, utW + 0.12f, utH + 0.06f, utD + 0.12f, 0.12f))
        }

        val lfMat = when {
            hasShoes -> matFromArgb("lf", 0xFF23262C.toInt())
            hasPantsTex -> texturedOutfitMat("lf", COMPOSITE_LEFT_LEG_KEY)
            else -> matFromArgb("lf", bc.leftLeg)
        }
        val rfMat = when {
            hasShoes -> matFromArgb("rf", 0xFF23262C.toInt())
            hasPantsTex -> texturedOutfitMat("rf", COMPOSITE_RIGHT_LEG_KEY)
            else -> matFromArgb("rf", bc.rightLeg)
        }

        val headAtts = listOf(
            RigAttachment("HatAttachment", "Head", 0f, headH * 0.46f, 0f),
            RigAttachment("HairAttachment", "Head", 0f, headH * 0.40f, -0.02f),
            RigAttachment("FaceFrontAttachment", "Head", 0f, 0.05f, headR + 0.04f),
            RigAttachment("FaceCenterAttachment", "Head", 0f, 0f, 0f),
        )
        val utAtts = listOf(
            RigAttachment("NeckAttachment", "UpperTorso", 0f, utH * 0.5f, 0f),
            RigAttachment("BodyFrontAttachment", "UpperTorso", 0f, 0.05f, utD * 0.5f + 0.06f),
            RigAttachment("BodyBackAttachment", "UpperTorso", 0f, 0.08f, -utD * 0.5f - 0.08f),
        )
        val ltAtts = listOf(
            RigAttachment("WaistCenterAttachment", "LowerTorso", 0f, 0f, 0f),
        )
        val lUaAtts = listOf(RigAttachment("LeftShoulderAttachment", "LeftUpperArm", 0f, uaH * 0.45f, 0f))
        val rUaAtts = listOf(RigAttachment("RightShoulderAttachment", "RightUpperArm", 0f, uaH * 0.45f, 0f))

        val parts = linkedMapOf(
            ArticulatedAvatarRig.ROOT_PART_NAME to RigPartNode(
                ArticulatedAvatarRig.ROOT_PART_NAME, 2f, 2f, 1f, false, emptyList(),
            ),
            "LowerTorso" to RigPartNode("LowerTorso", ltW, ltH, ltD, true, listOf(r15PartMesh("Dummy2", "lt", ltMat, ltW, ltH, ltD, RobloxTemplateUvs.torsoLower(), scaleX = wS * taper, scaleY = hS, scaleZ = dS)), ltAtts),
            "UpperTorso" to RigPartNode("UpperTorso", utW, utH, utD, true, utGroups, utAtts),
            "Head" to RigPartNode("Head", headR * 2f, headH, headR * 2f, true, headGroups, headAtts),

            "LeftUpperArm" to RigPartNode("LeftUpperArm", uaW, uaH, uaD, true, listOf(r15PartMesh("Dummy10", "lua", luaMat, uaW, uaH, uaD, RobloxTemplateUvs.leftLimbSegment(0), scaleX = wS * taper, scaleY = hS, scaleZ = dS)), lUaAtts),
            "LeftLowerArm" to RigPartNode("LeftLowerArm", laW, laH, laD, true, listOf(r15PartMesh("Dummy11", "lla", llaMat, laW, laH, laD, RobloxTemplateUvs.leftLimbSegment(1), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "LeftHand" to RigPartNode("LeftHand", hdW, hdH, hdD, true, listOf(r15PartMesh("Dummy12", "lh", lhMat, hdW, hdH, hdD, RobloxTemplateUvs.leftLimbSegment(2), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),

            "RightUpperArm" to RigPartNode("RightUpperArm", uaW, uaH, uaD, true, listOf(r15PartMesh("Dummy13", "rua", ruaMat, uaW, uaH, uaD, RobloxTemplateUvs.rightLimbSegment(0), scaleX = wS * taper, scaleY = hS, scaleZ = dS)), rUaAtts),
            "RightLowerArm" to RigPartNode("RightLowerArm", laW, laH, laD, true, listOf(r15PartMesh("Dummy14", "rla", rlaMat, laW, laH, laD, RobloxTemplateUvs.rightLimbSegment(1), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "RightHand" to RigPartNode("RightHand", hdW, hdH, hdD, true, listOf(r15PartMesh("Dummy15", "rh", rhMat, hdW, hdH, hdD, RobloxTemplateUvs.rightLimbSegment(2), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),

            "LeftUpperLeg" to RigPartNode("LeftUpperLeg", ulW, ulH, ulD, true, listOf(r15PartMesh("Dummy3", "lul", lulMat, ulW, ulH, ulD, RobloxTemplateUvs.leftLimbSegment(0), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "LeftLowerLeg" to RigPartNode("LeftLowerLeg", llW, llH, llD, true, listOf(r15PartMesh("Dummy4", "lll", lllMat, llW, llH, llD, RobloxTemplateUvs.leftLimbSegment(1), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "LeftFoot" to RigPartNode("LeftFoot", ftW, ftH, ftD, true, listOf(r15PartMesh("Dummy5", "lf", lfMat, ftW, ftH, ftD, RobloxTemplateUvs.leftLimbSegment(2), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),

            "RightUpperLeg" to RigPartNode("RightUpperLeg", ulW, ulH, ulD, true, listOf(r15PartMesh("Dummy6", "rul", rulMat, ulW, ulH, ulD, RobloxTemplateUvs.rightLimbSegment(0), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "RightLowerLeg" to RigPartNode("RightLowerLeg", llW, llH, llD, true, listOf(r15PartMesh("Dummy7", "rll", rllMat, llW, llH, llD, RobloxTemplateUvs.rightLimbSegment(1), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
            "RightFoot" to RigPartNode("RightFoot", ftW, ftH, ftD, true, listOf(r15PartMesh("Dummy8", "rf", rfMat, ftW, ftH, ftD, RobloxTemplateUvs.rightLimbSegment(2), scaleX = wS * taper, scaleY = hS, scaleZ = dS))),
        )

        val hipX = ltW * 0.27f
        val shoulderX = utW * 0.5f + uaW * 0.5f + 0.01f
        val shoulderAttachY = utH * 0.36f

        // Authentic Roblox R15 hierarchical Motor6D joints (C0 / C1 aligned at RigAttachments!)
        val joints = listOf(
            Motor6DJoint("Root", ArticulatedAvatarRig.ROOT_PART_NAME, "LowerTorso", Mat4.translation(0f, -0.78f * hS, 0f), Mat4.identity()),
            Motor6DJoint("Waist", "LowerTorso", "UpperTorso", Mat4.translation(0f, ltH * 0.48f, 0f), Mat4.translation(0f, -utH * 0.49f, 0f)),
            Motor6DJoint("Neck", "UpperTorso", "Head", Mat4.translation(0f, utH * 0.5f, 0f), Mat4.translation(0f, -headH * 0.48f, 0f)),

            Motor6DJoint("LeftShoulder", "UpperTorso", "LeftUpperArm", Mat4.translation(-shoulderX, shoulderAttachY, 0f), Mat4.translation(0f, uaH * 0.38f, 0f)),
            Motor6DJoint("LeftElbow", "LeftUpperArm", "LeftLowerArm", Mat4.translation(0f, -uaH * 0.46f, 0f), Mat4.translation(0f, laH * 0.46f, 0f)),
            Motor6DJoint("LeftWrist", "LeftLowerArm", "LeftHand", Mat4.translation(0f, -laH * 0.47f, 0f), Mat4.translation(0f, hdH * 0.46f, 0f)),

            Motor6DJoint("RightShoulder", "UpperTorso", "RightUpperArm", Mat4.translation(shoulderX, shoulderAttachY, 0f), Mat4.translation(0f, uaH * 0.38f, 0f)),
            Motor6DJoint("RightElbow", "RightUpperArm", "RightLowerArm", Mat4.translation(0f, -uaH * 0.46f, 0f), Mat4.translation(0f, laH * 0.46f, 0f)),
            Motor6DJoint("RightWrist", "RightLowerArm", "RightHand", Mat4.translation(0f, -laH * 0.47f, 0f), Mat4.translation(0f, hdH * 0.46f, 0f)),

            Motor6DJoint("LeftHip", "LowerTorso", "LeftUpperLeg", Mat4.translation(-hipX, -ltH * 0.46f, 0f), Mat4.translation(0f, ulH * 0.46f, 0f)),
            Motor6DJoint("LeftKnee", "LeftUpperLeg", "LeftLowerLeg", Mat4.translation(0f, -ulH * 0.46f, 0f), Mat4.translation(0f, llH * 0.46f, 0f)),
            Motor6DJoint("LeftAnkle", "LeftLowerLeg", "LeftFoot", Mat4.translation(0f, -llH * 0.47f, 0f), Mat4.translation(0f, ftH * 0.46f, 0f)),

            Motor6DJoint("RightHip", "LowerTorso", "RightUpperLeg", Mat4.translation(hipX, -ltH * 0.46f, 0f), Mat4.translation(0f, ulH * 0.46f, 0f)),
            Motor6DJoint("RightKnee", "RightUpperLeg", "RightLowerLeg", Mat4.translation(0f, -ulH * 0.46f, 0f), Mat4.translation(0f, llH * 0.46f, 0f)),
            Motor6DJoint("RightAnkle", "RightLowerLeg", "RightFoot", Mat4.translation(0f, -llH * 0.47f, 0f), Mat4.translation(0f, ftH * 0.46f, 0f)),
        )

        val (accessories, realMeshIds) = attachLookAccessories(look, visualAssets, parts, headScale = s.head)
        val floorY = -0.78f * hS - ltH * 0.46f - ulH - llH - ftH

        return ArticulatedAvatarRig(
            rigType = AvatarType.R15,
            parts = parts,
            joints = joints,
            accessories = accessories,
            textureFiles = textures,
            faceTexturePath = visualAssets.faceTexturePath,
            tShirtTexturePath = visualAssets.tShirtTexturePath,
            shirtTexturePath = visualAssets.shirtTexturePath,
            pantsTexturePath = visualAssets.pantsTexturePath,
            skinColorsRgb = bc,
            unavailableAssetIds = visualAssets.unavailableAssetIds,
            realMeshAssetIds = realMeshIds,
            floorY = floorY,
            recommendedDistance = (8.2f + (s.height - 1f) * 1.4f + (s.width - 1f) * 1.2f).coerceIn(7.6f, 11.5f),
            initialYawDegrees = 16f,
        )
    }

    private fun attachLookAccessories(
        look: AvatarLook,
        visualAssets: AvatarVisualAssets,
        parts: Map<String, RigPartNode>,
        headScale: Float,
    ): Pair<List<AttachedAccessoryNode>, Set<Long>> {
        val result = ArrayList<AttachedAccessoryNode>(16)
        val realIds = mutableSetOf<Long>()

        fun canonicalAttachmentName(rawName: String): String = when (rawName.trim()) {
            "Hat", "HatAttachment" -> "HatAttachment"
            "Hair", "HairAttachment" -> "HairAttachment"
            "FaceFrontAttachment", "FaceAttachment" -> "FaceFrontAttachment"
            "FaceCenterAttachment" -> "FaceCenterAttachment"
            "NeckAttachment", "Neck" -> "NeckAttachment"
            "LeftCollarAttachment" -> "LeftCollarAttachment"
            "RightCollarAttachment" -> "RightCollarAttachment"
            "LeftShoulderAttachment" -> "LeftShoulderAttachment"
            "RightShoulderAttachment" -> "RightShoulderAttachment"
            "BodyFrontAttachment", "FrontAttachment" -> "BodyFrontAttachment"
            "BodyBackAttachment", "BackAttachment", "WingsAttachment" -> "BodyBackAttachment"
            "WaistCenterAttachment", "WaistBackAttachment", "WaistFrontAttachment", "WaistAttachment" -> "WaistCenterAttachment"
            else -> rawName.trim()
        }

        fun findAttachment(attachmentName: String): RigAttachment? {
            val canonical = canonicalAttachmentName(attachmentName)
            parts.values.forEach { p ->
                p.attachments.firstOrNull { it.name.equals(canonical, ignoreCase = true) }?.let { return it }
            }
            // Fall back across collar <-> shoulder aliases between R6 and R15
            if (canonical == "LeftCollarAttachment") {
                parts.values.forEach { p ->
                    p.attachments.firstOrNull { it.name == "LeftShoulderAttachment" }?.let { return it }
                }
            } else if (canonical == "RightCollarAttachment") {
                parts.values.forEach { p ->
                    p.attachments.firstOrNull { it.name == "RightShoulderAttachment" }?.let { return it }
                }
            }
            return null
        }

        fun buildAccessoryLocalMatrix(
            att: RigAttachment,
            item: AvatarAssetItem,
            xmlSpec: com.example.data.model.ParsedAccessorySpec?,
            extraY: Float = 0f,
            extraZ: Float = 0f,
        ): FloatArray {
            val meta = item.meta
            val xmlAx = (xmlSpec?.attachmentPos?.x ?: 0f).coerceIn(-0.85f, 0.85f)
            val xmlAy = (xmlSpec?.attachmentPos?.y ?: 0f).coerceIn(-0.85f, 0.85f)
            val xmlAz = (xmlSpec?.attachmentPos?.z ?: 0f).coerceIn(-0.85f, 0.85f)
            val px = att.localX - xmlAx * 0.45f + (meta?.position?.x ?: 0f)
            val py = att.localY - xmlAy * 0.45f + extraY + (meta?.position?.y ?: 0f)
            val pz = att.localZ - xmlAz * 0.45f + extraZ + (meta?.position?.z ?: 0f)
            val rx = Mat4.degreesToRadians(meta?.rotation?.x ?: 0f)
            val ry = Mat4.degreesToRadians(meta?.rotation?.y ?: 0f)
            val rz = Mat4.degreesToRadians(meta?.rotation?.z ?: 0f)
            val sx = (meta?.scale?.x ?: 1f).coerceIn(0.4f, 2.2f)
            val sy = (meta?.scale?.y ?: 1f).coerceIn(0.4f, 2.2f)
            val sz = (meta?.scale?.z ?: 1f).coerceIn(0.4f, 2.2f)
            val tr = Mat4.fromTranslationEuler(px, py, pz, rx, ry, rz)
            val rotMat = xmlSpec?.attachmentRot?.let { rm ->
                // Invert local attachment CFrame rotation when present and non-identity
                val q = Quat.fromRotationMatrix(rm.r00, rm.r01, rm.r02, rm.r10, rm.r11, rm.r12, rm.r20, rm.r21, rm.r22)
                Mat4.fromTranslationQuat(0f, 0f, 0f, Quat(-q.x, -q.y, -q.z, q.w))
            }
            val combined = if (rotMat != null) Mat4.multiply(tr, rotMat) else tr
            return Mat4.multiply(combined, Mat4.scale(sx, sy, sz))
        }

        fun addItem(item: AvatarAssetItem, slot: AvatarAssetSlot, stackIndex: Int) {
            val placement = when (slot) {
                AvatarAssetSlot.HAIR -> AccessoryPlacement("HairAttachment", 1.78f * headScale, false, 0.56f, -0.04f * headScale, -0.05f * headScale)
                AvatarAssetSlot.HAT -> AccessoryPlacement("HatAttachment", 1.66f * headScale, true, 0.20f, 0.01f + stackIndex * 0.20f, 0f)
                AvatarAssetSlot.FACE_ACCESSORY -> AccessoryPlacement("FaceFrontAttachment", 1.24f * headScale, false, 0.50f, 0.03f, 0.02f)
                AvatarAssetSlot.NECK_ACCESSORY -> AccessoryPlacement("NeckAttachment", 1.55f, false, 0.45f, -0.03f, 0.02f)
                AvatarAssetSlot.SHOULDER_ACCESSORY -> AccessoryPlacement(
                    if (stackIndex % 2 == 0) "LeftShoulderAttachment" else "RightShoulderAttachment",
                    0.88f, true, 0.15f, 0.02f, 0f,
                )
                AvatarAssetSlot.FRONT_ACCESSORY -> AccessoryPlacement("BodyFrontAttachment", 1.28f, false, 0.50f, 0f, 0.08f)
                AvatarAssetSlot.BACK_ACCESSORY -> AccessoryPlacement("BodyBackAttachment", 2.10f, false, 0.52f, 0.08f, -0.18f)
                AvatarAssetSlot.WAIST_ACCESSORY -> AccessoryPlacement("WaistCenterAttachment", 1.88f, false, 0.50f, 0f, 0f)
                AvatarAssetSlot.HEAD, AvatarAssetSlot.DYNAMIC_HEAD -> AccessoryPlacement("FaceCenterAttachment", 1.38f * headScale, false, 0.50f, 0f, 0f)
                else -> return
            }
            val xmlSpec = visualAssets.accessorySpecs[item.id]
            val att = xmlSpec?.attachmentName?.let { findAttachment(it) } ?: findAttachment(placement.attachmentName) ?: return

            // If Asset XML provides real Part Size or Mesh Scale, respect its physical proportions gently
            val specSizeSpan = xmlSpec?.partSize?.let { ps ->
                maxOf(ps.x, ps.y, ps.z).takeIf { it in 0.25f..6.5f }
            }
            val resolvedSpan = specSizeSpan?.let { (it * 0.92f).coerceIn(0.65f, 3.4f) } ?: placement.targetMaxDim

            val realAsset = visualAssets.asset3DMeshes[item.id]
            val parsedRealGroups = if (realAsset != null) {
                ObjMeshParser.parseAccessoryObj(
                    objContent = realAsset.objContent,
                    mtlContent = realAsset.mtlContent,
                    textureFiles = realAsset.textureFiles,
                    targetMaxDim = resolvedSpan,
                    alignBottomY = placement.alignBottom,
                    verticalPivotFraction = placement.pivotFraction,
                )
            } else emptyList()

            val groups: List<MeshGroup>
            val isReal: Boolean
            if (parsedRealGroups.isNotEmpty()) {
                groups = parsedRealGroups
                isReal = true
                realIds.add(item.id)
            } else {
                // Clean, proportioned fallback geometry anchored strictly to the real RigAttachment
                // (tracked transparently in unavailableAssetIds when network fetch wasn't available)
                groups = fallbackAccessoryGroups(item, slot, headScale)
                if (groups.isEmpty()) return
                isReal = false
            }

            result.add(
                AttachedAccessoryNode(
                    assetId = item.id,
                    name = item.name,
                    parentPartName = att.parentPartName,
                    attachmentName = att.name,
                    localOffset = buildAccessoryLocalMatrix(att, item, xmlSpec, placement.extraY, placement.extraZ),
                    groups = groups,
                    isRealAssetMesh = isReal,
                )
            )
        }

        look.hairAssets.take(3).forEachIndexed { idx, item -> addItem(item, AvatarAssetSlot.HAIR, idx) }
        look.hatAssets.take(4).forEachIndexed { idx, item -> addItem(item, AvatarAssetSlot.HAT, idx) }
        look.accessories.take(8).forEachIndexed { idx, item ->
            addItem(item, AvatarAssetSlot.fromAssetTypeId(item.assetTypeId), idx)
        }
        look.headAsset?.takeIf { it.id > 0L }?.let { headItem ->
            if (visualAssets.asset3DMeshes.containsKey(headItem.id)) {
                addItem(headItem, AvatarAssetSlot.fromAssetTypeId(headItem.assetTypeId), 0)
            }
        }

        return result to realIds
    }

    private data class AccessoryPlacement(
        val attachmentName: String,
        val targetMaxDim: Float,
        val alignBottom: Boolean,
        val pivotFraction: Float,
        val extraY: Float,
        val extraZ: Float,
    )

    private fun fallbackAccessoryGroups(item: AvatarAssetItem, slot: AvatarAssetSlot, headScale: Float): List<MeshGroup> {
        val color = deterministicAccentColor(item.id)
        val mat = matFromArgb("acc_${slot.name}_${item.id}", color)
        val accentDark = matFromArgb("acc_dark_${item.id}", shadeColor(color, 0.55f))
        return when (slot) {
            AvatarAssetSlot.HAIR -> listOf(
                cylinderGroup("hair_crown_${item.id}", mat, 0f, -0.02f * headScale, -0.02f, 0.72f * headScale, 0.56f * headScale, 16),
                beveledBoxGroup("hair_side_l_${item.id}", mat, -0.58f * headScale, -0.34f * headScale, -0.10f, 0.24f * headScale, 0.74f * headScale, 0.88f * headScale, 0.06f),
                beveledBoxGroup("hair_side_r_${item.id}", mat, 0.58f * headScale, -0.34f * headScale, -0.10f, 0.24f * headScale, 0.74f * headScale, 0.88f * headScale, 0.06f),
                beveledBoxGroup("hair_back_${item.id}", mat, 0f, -0.38f * headScale, -0.46f * headScale, 1.24f * headScale, 0.82f * headScale, 0.36f * headScale, 0.08f),
            )
            AvatarAssetSlot.HAT -> listOf(
                cylinderGroup("hat_brim_${item.id}", accentDark, 0f, 0.04f, 0.04f, 0.92f * headScale, 0.10f * headScale, 18),
                cylinderGroup("hat_crown_${item.id}", mat, 0f, 0.30f * headScale, 0f, 0.66f * headScale, 0.48f * headScale, 18),
            )
            AvatarAssetSlot.FACE_ACCESSORY -> {
                val frame = matFromArgb("glasses_${item.id}", 0xFF1F232A.toInt())
                listOf(
                    beveledBoxGroup("gl_l_${item.id}", frame, -0.25f * headScale, 0f, 0.04f, 0.38f * headScale, 0.22f * headScale, 0.08f, 0.02f),
                    beveledBoxGroup("gl_r_${item.id}", frame, 0.25f * headScale, 0f, 0.04f, 0.38f * headScale, 0.22f * headScale, 0.08f, 0.02f),
                    beveledBoxGroup("gl_b_${item.id}", frame, 0f, 0.02f, 0.04f, 0.16f * headScale, 0.06f * headScale, 0.06f, 0.01f),
                )
            }
            AvatarAssetSlot.NECK_ACCESSORY -> listOf(
                beveledBoxGroup("neck_${item.id}", mat, 0f, -0.05f, 0.04f, 1.18f, 0.22f, 0.88f, 0.06f),
            )
            AvatarAssetSlot.SHOULDER_ACCESSORY -> listOf(
                beveledBoxGroup("shoulder_${item.id}", mat, 0f, 0.18f, 0f, 0.44f, 0.36f, 0.44f, 0.07f),
            )
            AvatarAssetSlot.FRONT_ACCESSORY -> listOf(
                beveledBoxGroup("front_${item.id}", mat, 0f, 0f, 0.06f, 0.92f, 0.82f, 0.24f, 0.06f),
            )
            AvatarAssetSlot.BACK_ACCESSORY -> listOf(
                beveledBoxGroup("back_pack_${item.id}", mat, 0f, 0f, -0.08f, 1.16f, 1.24f, 0.42f, 0.08f),
                beveledBoxGroup("back_strap_${item.id}", accentDark, 0f, 0.28f, -0.18f, 1.56f, 0.22f, 0.18f, 0.04f),
            )
            AvatarAssetSlot.WAIST_ACCESSORY -> listOf(
                beveledBoxGroup("waist_${item.id}", mat, 0f, 0f, 0f, 1.88f, 0.24f, 1.04f, 0.05f),
            )
            else -> emptyList()
        }
    }

    private fun collectTextureMap(visualAssets: AvatarVisualAssets): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        visualAssets.asset3DMeshes.values.forEach { mesh ->
            mesh.textureFiles.forEach { (k, v) ->
                map[k] = v
                map[k.lowercase()] = v
                map[k.substringBefore(".").lowercase()] = v
            }
        }
        visualAssets.faceTexturePath?.let { map[REAL_FACE_TEXTURE_KEY] = it }
        visualAssets.tShirtTexturePath?.let { map[REAL_TSHIRT_TEXTURE_KEY] = it }
        return map
    }

    private fun hasLayeredJacket(look: AvatarLook): Boolean =
        look.layeredClothing.any {
            val sl = AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)
            sl == AvatarAssetSlot.LAYERED_JACKET || sl == AvatarAssetSlot.LAYERED_SWEATER
        }

    private fun hasLayeredShoes(look: AvatarLook): Boolean =
        look.layeredClothing.any {
            AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.LAYERED_SHOES
        }

    private fun tintGarmentIfPlain(partRgb: Int, headRgb: Int, hasGarment: Boolean, isUpper: Boolean): Int {
        if (!hasGarment || partRgb != headRgb) return partRgb
        return if (isUpper) shadeColor(partRgb, 0.80f) else shadeColor(partRgb, 0.65f)
    }

    private fun transformGroup(g: MeshGroup, matrix: FloatArray): MeshGroup {
        val src = g.vertices
        val dst = FloatArray(src.size)
        var i = 0
        while (i < src.size) {
            val x = src[i]; val y = src[i + 1]; val z = src[i + 2]
            val nx = src[i + 3]; val ny = src[i + 4]; val nz = src[i + 5]
            dst[i] = matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12]
            dst[i + 1] = matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13]
            dst[i + 2] = matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14]
            dst[i + 3] = matrix[0] * nx + matrix[4] * ny + matrix[8] * nz
            dst[i + 4] = matrix[1] * nx + matrix[5] * ny + matrix[9] * nz
            dst[i + 5] = matrix[2] * nx + matrix[6] * ny + matrix[10] * nz
            dst[i + 6] = src[i + 6]
            dst[i + 7] = src[i + 7]
            i += 8
        }
        return g.copy(vertices = dst)
    }

    private fun texturedOutfitMat(name: String, textureKey: String): MaterialDef = MaterialDef(
        name = name,
        diffuseR = 1f,
        diffuseG = 1f,
        diffuseB = 1f,
        alpha = 1f,
        textureHash = textureKey,
    )

    private fun matFromArgb(name: String, argb: Int): MaterialDef = MaterialDef(
        name = name,
        diffuseR = ((argb shr 16) and 0xFF) / 255f,
        diffuseG = ((argb shr 8) and 0xFF) / 255f,
        diffuseB = (argb and 0xFF) / 255f,
        alpha = 1.0f,
    )

    private fun shadeColor(argb: Int, factor: Float): Int {
        val r = (((argb shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((argb shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun deterministicAccentColor(id: Long): Int {
        val palette = intArrayOf(
            0xFF3A4454.toInt(), 0xFF6B3E26.toInt(), 0xFFD96B27.toInt(),
            0xFF2E6F8E.toInt(), 0xFF4F5D2F.toInt(), 0xFF5D3A6A.toInt(),
            0xFF8C3B3B.toInt(), 0xFF2B2E35.toInt(),
        )
        val idx = ((id xor (id ushr 16)).toInt() and Int.MAX_VALUE) % palette.size
        return palette[idx]
    }

    // --- Geometry Primitives ---

    /**
     * Generates a curved cylindrical face decal patch matching the exact profile of the bundled
     * Roblox Head (`Dummy1` / `head`: radius ~0.601 across `y = ±0.301`, tapering to 0.579 at `±0.415`).
     */
    private fun curvedFaceDecalGroup(headScale: Float, texKey: String, isProcedural: Boolean): MeshGroup {
        val mat = MaterialDef(
            name = "classic_face",
            diffuseR = 1f, diffuseG = 1f, diffuseB = 1f,
            alpha = 1f,
            textureHash = texKey,
            isProceduralFace = isProcedural,
        )
        val bands = listOf(
            -0.415f to 0.594f,
            -0.301f to 0.616f,
            0.000f to 0.616f,
            0.301f to 0.616f,
            0.415f to 0.594f,
        )
        val hCols = 8
        val maxTheta = (40.0 * PI / 180.0).toFloat()
        val buf = ArrayList<Float>((bands.size - 1) * hCols * 48)
        fun emit(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            buf.add(x); buf.add(y); buf.add(z)
            buf.add(nx); buf.add(ny); buf.add(nz)
            buf.add(u); buf.add(v)
        }
        for (bi in 0 until bands.size - 1) {
            val (y0f, r0f) = bands[bi]
            val (y1f, r1f) = bands[bi + 1]
            val y0 = y0f * headScale; val r0 = r0f * headScale
            val y1 = y1f * headScale; val r1 = r1f * headScale
            val v0 = 1f - bi.toFloat() / (bands.size - 1).toFloat()
            val v1 = 1f - (bi + 1).toFloat() / (bands.size - 1).toFloat()
            for (ci in 0 until hCols) {
                val u0 = ci.toFloat() / hCols.toFloat()
                val u1 = (ci + 1).toFloat() / hCols.toFloat()
                val a0 = -maxTheta + 2f * maxTheta * u0
                val a1 = -maxTheta + 2f * maxTheta * u1
                val s0 = sin(a0); val c0 = cos(a0)
                val s1 = sin(a1); val c1 = cos(a1)
                // CCW front-facing around +Z
                emit(s0 * r0, y0, c0 * r0, s0, 0f, c0, u0, v0)
                emit(s1 * r0, y0, c1 * r0, s1, 0f, c1, u1, v0)
                emit(s1 * r1, y1, c1 * r1, s1, 0f, c1, u1, v1)
                emit(s0 * r0, y0, c0 * r0, s0, 0f, c0, u0, v0)
                emit(s1 * r1, y1, c1 * r1, s1, 0f, c1, u1, v1)
                emit(s0 * r1, y1, c0 * r1, s0, 0f, c0, u0, v1)
            }
        }
        val arr = buf.toFloatArray()
        return MeshGroup("classic_face", mat, arr, arr.size / 8)
    }

    private fun frontQuadGroup(name: String, mat: MaterialDef, cx: Float, cy: Float, z: Float, w: Float, h: Float): MeshGroup {
        val hw = w * 0.5f; val hh = h * 0.5f
        val verts = floatArrayOf(
            cx - hw, cy - hh, z, 0f, 0f, 1f, 0f, 1f,
            cx + hw, cy - hh, z, 0f, 0f, 1f, 1f, 1f,
            cx + hw, cy + hh, z, 0f, 0f, 1f, 1f, 0f,
            cx - hw, cy - hh, z, 0f, 0f, 1f, 0f, 1f,
            cx + hw, cy + hh, z, 0f, 0f, 1f, 1f, 0f,
            cx - hw, cy + hh, z, 0f, 0f, 1f, 0f, 0f,
        )
        return MeshGroup(name, mat, verts, 6)
    }

    private fun floorShadowGroup(y: Float, radius: Float): MeshGroup {
        val mat = MaterialDef("floor_shadow", 0f, 0f, 0f, 0.28f)
        val r = radius
        val verts = floatArrayOf(
            -r, y, -r, 0f, 1f, 0f, 0f, 0f,
            -r, y, r, 0f, 1f, 0f, 0f, 1f,
            r, y, r, 0f, 1f, 0f, 1f, 1f,
            -r, y, -r, 0f, 1f, 0f, 0f, 0f,
            r, y, r, 0f, 1f, 0f, 1f, 1f,
            r, y, -r, 0f, 1f, 0f, 1f, 0f,
        )
        return MeshGroup("floor_shadow", mat, verts, 6)
    }

    private fun robloxHeadGroup(name: String, mat: MaterialDef, cx: Float, cy: Float, cz: Float, r: Float, h: Float): MeshGroup {
        val rings = listOf(
            Triple(-0.50f, 0.72f, -0.82f),
            Triple(-0.42f, 0.94f, -0.45f),
            Triple(-0.28f, 1.00f, -0.05f),
            Triple(0.28f, 1.00f, 0.05f),
            Triple(0.42f, 0.94f, 0.45f),
            Triple(0.50f, 0.72f, 0.82f),
        )
        val segs = 20
        val buf = ArrayList<Float>(segs * rings.size * 48)
        fun emit(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            buf.add(x); buf.add(y); buf.add(z); buf.add(nx); buf.add(ny); buf.add(nz); buf.add(0f); buf.add(0f)
        }
        for (ri in 0 until rings.size - 1) {
            val (y0f, r0f, ny0) = rings[ri]
            val (y1f, r1f, ny1) = rings[ri + 1]
            val y0 = cy + y0f * h; val r0 = r0f * r
            val y1 = cy + y1f * h; val r1 = r1f * r
            for (i in 0 until segs) {
                val a0 = (2.0 * PI * i / segs).toFloat()
                val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                emit(cx + c0 * r0, y0, cz + s0 * r0, c0, ny0, s0)
                emit(cx + c1 * r0, y0, cz + s1 * r0, c1, ny0, s1)
                emit(cx + c1 * r1, y1, cz + s1 * r1, c1, ny1, s1)
                emit(cx + c0 * r0, y0, cz + s0 * r0, c0, ny0, s0)
                emit(cx + c1 * r1, y1, cz + s1 * r1, c1, ny1, s1)
                emit(cx + c0 * r1, y1, cz + s0 * r1, c0, ny1, s0)
            }
        }
        // Caps
        val topY = cy + 0.50f * h; val topR = 0.72f * r
        val botY = cy - 0.50f * h; val botR = 0.72f * r
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            emit(cx, topY, cz, 0f, 1f, 0f)
            emit(cx + cos(a1) * topR, topY, cz + sin(a1) * topR, 0f, 1f, 0f)
            emit(cx + cos(a0) * topR, topY, cz + sin(a0) * topR, 0f, 1f, 0f)
            emit(cx, botY, cz, 0f, -1f, 0f)
            emit(cx + cos(a0) * botR, botY, cz + sin(a0) * botR, 0f, -1f, 0f)
            emit(cx + cos(a1) * botR, botY, cz + sin(a1) * botR, 0f, -1f, 0f)
        }
        val arr = buf.toFloatArray()
        return MeshGroup(name, mat, arr, arr.size / 8)
    }

    private fun cylinderGroup(name: String, mat: MaterialDef, cx: Float, cy: Float, cz: Float, r: Float, h: Float, segs: Int): MeshGroup {
        val hh = h * 0.5f
        val buf = ArrayList<Float>(segs * 96)
        fun emit(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            buf.add(x); buf.add(y); buf.add(z); buf.add(nx); buf.add(ny); buf.add(nz); buf.add(0f); buf.add(0f)
        }
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            emit(cx + c0 * r, cy - hh, cz + s0 * r, c0, 0f, s0)
            emit(cx + c1 * r, cy - hh, cz + s1 * r, c1, 0f, s1)
            emit(cx + c1 * r, cy + hh, cz + s1 * r, c1, 0f, s1)
            emit(cx + c0 * r, cy - hh, cz + s0 * r, c0, 0f, s0)
            emit(cx + c1 * r, cy + hh, cz + s1 * r, c1, 0f, s1)
            emit(cx + c0 * r, cy + hh, cz + s0 * r, c0, 0f, s0)
            emit(cx, cy + hh, cz, 0f, 1f, 0f)
            emit(cx + c1 * r, cy + hh, cz + s1 * r, 0f, 1f, 0f)
            emit(cx + c0 * r, cy + hh, cz + s0 * r, 0f, 1f, 0f)
            emit(cx, cy - hh, cz, 0f, -1f, 0f)
            emit(cx + c0 * r, cy - hh, cz + s0 * r, 0f, -1f, 0f)
            emit(cx + c1 * r, cy - hh, cz + s1 * r, 0f, -1f, 0f)
        }
        val arr = buf.toFloatArray()
        return MeshGroup(name, mat, arr, arr.size / 8)
    }

    private fun beveledBoxGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        bevel: Float,
    ): MeshGroup = uvBeveledBoxGroup(name, mat, cx, cy, cz, sx, sy, sz, bevel, null)

    /**
     * Generates a beveled Roblox body block with exact UV coordinates for all 6 faces mapped
     * onto the official 585x559 Shirt/Pants template sheet when [uvLayout] is supplied.
     */
    private fun uvBeveledBoxGroup(
        name: String,
        mat: MaterialDef,
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        bevel: Float,
        uvLayout: BoxUvLayout?,
    ): MeshGroup {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val b = bevel.coerceAtMost(minOf(hx, hy, hz) * 0.25f)
        val ix = hx - b; val iy = hy - b; val iz = hz - b
        val buf = ArrayList<Float>(36 * 8 * 2)

        fun emitQuad(
            ax: Float, ay: Float, az: Float, au: Float, av: Float,
            bx: Float, by: Float, bz: Float, bu: Float, bv: Float,
            cxp: Float, cyp: Float, czp: Float, cu: Float, cv: Float,
            dx: Float, dy: Float, dz: Float, du: Float, dv: Float,
            nx: Float, ny: Float, nz: Float,
        ) {
            fun v(x: Float, y: Float, z: Float, u: Float, vv: Float) {
                buf.add(cx + x); buf.add(cy + y); buf.add(cz + z)
                buf.add(nx); buf.add(ny); buf.add(nz)
                buf.add(u); buf.add(vv)
            }
            v(ax, ay, az, au, av); v(bx, by, bz, bu, bv); v(cxp, cyp, czp, cu, cv)
            v(ax, ay, az, au, av); v(cxp, cyp, czp, cu, cv); v(dx, dy, dz, du, dv)
        }

        val uvFront = uvLayout?.front ?: UvRect.ZERO
        val uvBack = uvLayout?.back ?: UvRect.ZERO
        val uvPosX = uvLayout?.posX ?: UvRect.ZERO
        val uvNegX = uvLayout?.negX ?: UvRect.ZERO
        val uvTop = uvLayout?.top ?: UvRect.ZERO
        val uvBottom = uvLayout?.bottom ?: UvRect.ZERO

        // Front (+Z): BL(-ix,-iy,hz) BR(ix,-iy,hz) TR(ix,iy,hz) TL(-ix,iy,hz)
        emitQuad(
            -ix, -iy, hz, uvFront.u0, uvFront.v1,
            ix, -iy, hz, uvFront.u1, uvFront.v1,
            ix, iy, hz, uvFront.u1, uvFront.v0,
            -ix, iy, hz, uvFront.u0, uvFront.v0,
            0f, 0f, 1f,
        )
        // Back (-Z): BL(ix,-iy,-hz) BR(-ix,-iy,-hz) TR(-ix,iy,-hz) TL(ix,iy,-hz)
        emitQuad(
            ix, -iy, -hz, uvBack.u0, uvBack.v1,
            -ix, -iy, -hz, uvBack.u1, uvBack.v1,
            -ix, iy, -hz, uvBack.u1, uvBack.v0,
            ix, iy, -hz, uvBack.u0, uvBack.v0,
            0f, 0f, -1f,
        )
        // Right side (+X): BL(hx,-iy,iz) BR(hx,-iy,-iz) TR(hx,iy,-iz) TL(hx,iy,iz)
        emitQuad(
            hx, -iy, iz, uvPosX.u0, uvPosX.v1,
            hx, -iy, -iz, uvPosX.u1, uvPosX.v1,
            hx, iy, -iz, uvPosX.u1, uvPosX.v0,
            hx, iy, iz, uvPosX.u0, uvPosX.v0,
            1f, 0f, 0f,
        )
        // Left side (-X): BL(-hx,-iy,-iz) BR(-hx,-iy,iz) TR(-hx,iy,iz) TL(-hx,iy,-iz)
        emitQuad(
            -hx, -iy, -iz, uvNegX.u0, uvNegX.v1,
            -hx, -iy, iz, uvNegX.u1, uvNegX.v1,
            -hx, iy, iz, uvNegX.u1, uvNegX.v0,
            -hx, iy, -iz, uvNegX.u0, uvNegX.v0,
            -1f, 0f, 0f,
        )
        // Top (+Y): BL(-ix,hy,iz) BR(ix,hy,iz) TR(ix,hy,-iz) TL(-ix,hy,-iz)
        emitQuad(
            -ix, hy, iz, uvTop.u0, uvTop.v1,
            ix, hy, iz, uvTop.u1, uvTop.v1,
            ix, hy, -iz, uvTop.u1, uvTop.v0,
            -ix, hy, -iz, uvTop.u0, uvTop.v0,
            0f, 1f, 0f,
        )
        // Bottom (-Y): BL(-ix,-hy,-iz) BR(ix,-hy,-iz) TR(ix,-hy,iz) TL(-ix,-hy,iz)
        emitQuad(
            -ix, -hy, -iz, uvBottom.u0, uvBottom.v1,
            ix, -hy, -iz, uvBottom.u1, uvBottom.v1,
            ix, -hy, iz, uvBottom.u1, uvBottom.v0,
            -ix, -hy, iz, uvBottom.u0, uvBottom.v0,
            0f, -1f, 0f,
        )

        // 12 beveled edges clamp smoothly along the adjacent face border UV to avoid seams
        val n = 0.7071f
        emitQuad(-ix, iy, hz, uvFront.u0, uvFront.v0, ix, iy, hz, uvFront.u1, uvFront.v0, ix, hy, iz, uvTop.u1, uvTop.v1, -ix, hy, iz, uvTop.u0, uvTop.v1, 0f, n, n)
        emitQuad(ix, iy, -hz, uvBack.u0, uvBack.v0, -ix, iy, -hz, uvBack.u1, uvBack.v0, -ix, hy, -iz, uvTop.u0, uvTop.v0, ix, hy, -iz, uvTop.u1, uvTop.v0, 0f, n, -n)
        emitQuad(-ix, -hy, iz, uvBottom.u0, uvBottom.v1, ix, -hy, iz, uvBottom.u1, uvBottom.v1, ix, -iy, hz, uvFront.u1, uvFront.v1, -ix, -iy, hz, uvFront.u0, uvFront.v1, 0f, -n, n)
        emitQuad(ix, -hy, -iz, uvBottom.u1, uvBottom.v0, -ix, -hy, -iz, uvBottom.u0, uvBottom.v0, -ix, -iy, -hz, uvBack.u1, uvBack.v1, ix, -iy, -hz, uvBack.u0, uvBack.v1, 0f, -n, -n)

        emitQuad(ix, -iy, hz, uvFront.u1, uvFront.v1, hx, -iy, iz, uvPosX.u0, uvPosX.v1, hx, iy, iz, uvPosX.u0, uvPosX.v0, ix, iy, hz, uvFront.u1, uvFront.v0, n, 0f, n)
        emitQuad(-hx, -iy, iz, uvNegX.u1, uvNegX.v1, -ix, -iy, hz, uvFront.u0, uvFront.v1, -ix, iy, hz, uvFront.u0, uvFront.v0, -hx, iy, iz, uvNegX.u1, uvNegX.v0, -n, 0f, n)
        emitQuad(hx, -iy, -iz, uvPosX.u1, uvPosX.v1, ix, -iy, -hz, uvBack.u0, uvBack.v1, ix, iy, -hz, uvBack.u0, uvBack.v0, hx, iy, -iz, uvPosX.u1, uvPosX.v0, n, 0f, -n)
        emitQuad(-ix, -iy, -hz, uvBack.u1, uvBack.v1, -hx, -iy, -iz, uvNegX.u0, uvNegX.v1, -hx, iy, -iz, uvNegX.u0, uvNegX.v0, -ix, iy, -hz, uvBack.u1, uvBack.v0, -n, 0f, -n)

        emitQuad(ix, hy, iz, uvTop.u1, uvTop.v1, hx, iy, iz, uvPosX.u0, uvPosX.v0, hx, iy, -iz, uvPosX.u1, uvPosX.v0, ix, hy, -iz, uvTop.u1, uvTop.v0, n, n, 0f)
        emitQuad(-hx, iy, iz, uvNegX.u1, uvNegX.v0, -ix, hy, iz, uvTop.u0, uvTop.v1, -ix, hy, -iz, uvTop.u0, uvTop.v0, -hx, iy, -iz, uvNegX.u0, uvNegX.v0, -n, n, 0f)
        emitQuad(ix, -hy, -iz, uvBottom.u1, uvBottom.v0, hx, -iy, -iz, uvPosX.u1, uvPosX.v1, hx, -iy, iz, uvPosX.u0, uvPosX.v1, ix, -hy, iz, uvBottom.u1, uvBottom.v1, n, -n, 0f)
        emitQuad(-hx, -iy, -iz, uvNegX.u0, uvNegX.v1, -ix, -hy, -iz, uvBottom.u0, uvBottom.v0, -ix, -hy, iz, uvBottom.u0, uvBottom.v1, -hx, -iy, iz, uvNegX.u1, uvNegX.v1, -n, -n, 0f)

        val arr = buf.toFloatArray()
        return MeshGroup(name, mat, arr, arr.size / 8)
    }

    internal data class UvRect(val u0: Float, val v0: Float, val u1: Float, val v1: Float) {
        fun sliceVertical(startFrac: Float, endFrac: Float): UvRect {
            val h = v1 - v0
            return UvRect(u0, v0 + h * startFrac, u1, v0 + h * endFrac)
        }

        companion object {
            val ZERO = UvRect(0f, 0f, 0f, 0f)
            private const val W = 585f
            private const val H = 559f

            fun px(x: Int, y: Int, w: Int, h: Int): UvRect = UvRect(
                u0 = x / W,
                v0 = y / H,
                u1 = (x + w) / W,
                v1 = (y + h) / H,
            )
        }
    }

    internal data class BoxUvLayout(
        val front: UvRect,
        val back: UvRect,
        val posX: UvRect,
        val negX: UvRect,
        val top: UvRect,
        val bottom: UvRect,
    ) {
        fun sliceVertical(startFrac: Float, endFrac: Float, includeTop: Boolean, includeBottom: Boolean): BoxUvLayout =
            BoxUvLayout(
                front = front.sliceVertical(startFrac, endFrac),
                back = back.sliceVertical(startFrac, endFrac),
                posX = posX.sliceVertical(startFrac, endFrac),
                negX = negX.sliceVertical(startFrac, endFrac),
                top = if (includeTop) top else front.sliceVertical(startFrac, (startFrac + 0.04f).coerceAtMost(1f)),
                bottom = if (includeBottom) bottom else front.sliceVertical((endFrac - 0.04f).coerceAtLeast(0f), endFrac),
            )
    }

    /** Official Roblox 585x559 Classic Shirt / Pants UV coordinates. */
    internal object RobloxTemplateUvs {
        fun torsoFull(): BoxUvLayout = BoxUvLayout(
            front = UvRect.px(231, 74, 128, 128),
            back = UvRect.px(427, 74, 128, 128),
            negX = UvRect.px(165, 74, 64, 128),
            posX = UvRect.px(361, 74, 64, 128),
            top = UvRect.px(231, 8, 128, 64),
            bottom = UvRect.px(231, 204, 128, 64),
        )

        fun torsoUpper(): BoxUvLayout = torsoFull().sliceVertical(0.0f, 0.69f, includeTop = true, includeBottom = false)
        fun torsoLower(): BoxUvLayout = torsoFull().sliceVertical(0.69f, 1.0f, includeTop = false, includeBottom = true)

        // Left limb block on rig (-X side) maps to Roblox's left template strips (19..281)
        fun leftLimbFull(): BoxUvLayout = BoxUvLayout(
            front = UvRect.px(217, 355, 64, 128),
            back = UvRect.px(85, 355, 64, 128),
            negX = UvRect.px(19, 355, 64, 128),
            posX = UvRect.px(151, 355, 64, 128),
            top = UvRect.px(217, 289, 64, 64),
            bottom = UvRect.px(217, 485, 64, 64),
        )

        // Right limb block on rig (+X side) maps to Roblox's right template strips (308..570)
        fun rightLimbFull(): BoxUvLayout = BoxUvLayout(
            front = UvRect.px(308, 355, 64, 128),
            back = UvRect.px(440, 355, 64, 128),
            posX = UvRect.px(374, 355, 64, 128),
            negX = UvRect.px(506, 355, 64, 128),
            top = UvRect.px(308, 289, 64, 64),
            bottom = UvRect.px(308, 485, 64, 64),
        )

        fun leftLimbSegment(segment: Int): BoxUvLayout = when (segment) {
            0 -> leftLimbFull().sliceVertical(0.0f, 0.44f, includeTop = true, includeBottom = false)
            1 -> leftLimbFull().sliceVertical(0.44f, 0.85f, includeTop = false, includeBottom = false)
            else -> leftLimbFull().sliceVertical(0.85f, 1.0f, includeTop = false, includeBottom = true)
        }

        fun rightLimbSegment(segment: Int): BoxUvLayout = when (segment) {
            0 -> rightLimbFull().sliceVertical(0.0f, 0.44f, includeTop = true, includeBottom = false)
            1 -> rightLimbFull().sliceVertical(0.44f, 0.85f, includeTop = false, includeBottom = false)
            else -> rightLimbFull().sliceVertical(0.85f, 1.0f, includeTop = false, includeBottom = true)
        }
    }
}
