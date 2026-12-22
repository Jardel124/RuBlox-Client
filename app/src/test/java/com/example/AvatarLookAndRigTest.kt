package com.example

import com.example.avatar3d.ObjMeshParser
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAccessoryMeta
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarAssetSlot
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarBodyColorsDto
import com.example.data.model.AvatarBodyColorsModelDto
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarScalesDto
import com.example.data.model.AvatarStateResponse
import com.example.data.model.AvatarType
import com.example.data.model.Vec3Data
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies all 10 mandatory avatar scenarios adapted from RuStudio's
 * AvatarLook / R6-R15 rig / avatar_apply architecture, plus OBJ/MTL parser edge cases.
 */
class AvatarLookAndRigTest {

    @Test
    fun `1 - classic R6 avatar builds core parts and face`() {
        val model = RobloxRigBuilder.buildRigModel(AvatarType.R6, AvatarBodyColors())
        assertFalse(model.isRealObjMesh)
        assertTrue(model.groups.isNotEmpty())
        assertTrue(model.groups.any { it.materialName == "head" })
        assertTrue(model.groups.any { it.materialName == "torso" })
        assertTrue(model.groups.any { it.materialName == "larm" && it.vertexCount > 0 })
        assertTrue(model.groups.any { it.materialName == "rleg" && it.vertexCount > 0 })
        assertTrue(model.groups.any { it.material.isProceduralFace })
        assertTrue(model.groups.any { it.materialName == "floor_shadow" })
        assertAllVerticesFinite(model.groups)
    }

    @Test
    fun `2 - R15 avatar builds articulated character geometry`() {
        val r15 = RobloxRigBuilder.buildRigModel(AvatarType.R15, AvatarBodyColors())
        val r6 = RobloxRigBuilder.buildRigModel(AvatarType.R6, AvatarBodyColors())
        assertTrue(r15.groups.any { it.material.isProceduralFace })
        assertAllVerticesFinite(r15.groups)
        // R15 articulated rig produces more vertices than classic 6-block R6
        val r15Verts = r15.groups.sumOf { it.vertexCount }
        val r6Verts = r6.groups.sumOf { it.vertexCount }
        assertTrue("Expected R15 ($r15Verts) to have more vertices than R6 ($r6Verts)", r15Verts > r6Verts)
    }

    @Test
    fun `3 - avatar with many accessories handles 12+ slots without crashing`() {
        val manyAssets = listOf(
            asset(1, "Hat 1", 8),
            asset(2, "Hat 2", 8),
            asset(3, "Hair 1", 41),
            asset(4, "Hair 2", 41),
            asset(5, "Glasses", 42),
            asset(6, "Scarf", 43),
            asset(7, "Shoulder Pet", 44),
            asset(8, "Tie", 45),
            asset(9, "Backpack", 46),
            asset(10, "Belt", 47),
            asset(11, "Wings", 46),
            asset(12, "Crown", 8),
            asset(13, "Headphones", 8),
        )
        val look = AvatarLook.fromConfig(
            AvatarConfig(avatarType = AvatarType.R15, wearingAssets = manyAssets)
        )
        assertTrue(look.totalAccessoriesCount >= 10)
        val model = RobloxRigBuilder.buildLookModel(look)
        assertTrue(model.groups.size > 12)
        assertAllVerticesFinite(model.groups)
    }

    @Test
    fun `4 - avatar with layered clothing adds garment shells`() {
        val base = RobloxRigBuilder.buildRigModel(AvatarType.R15, AvatarBodyColors())
        val layeredAssets = listOf(
            asset(101, "Denim Jacket", 67), // layered jacket
            asset(102, "Sweater", 68),      // layered sweater
            asset(103, "Cargo Pants", 66),  // layered pants
            asset(104, "Sneakers", 70),     // left shoe
        )
        val layeredLook = AvatarLook.fromConfig(
            AvatarConfig(avatarType = AvatarType.R15, wearingAssets = layeredAssets)
        )
        assertEquals(4, layeredLook.layeredClothing.size)
        val layeredModel = RobloxRigBuilder.buildLookModel(layeredLook)
        assertTrue(layeredModel.groups.sumOf { it.vertexCount } > base.groups.sumOf { it.vertexCount })
        assertAllVerticesFinite(layeredModel.groups)
    }

    @Test
    fun `5 - avatar scales clamp cleanly and change rendered geometry`() {
        val smallCfg = AvatarConfig(
            avatarType = AvatarType.R15,
            scales = AvatarScales(height = 0.50f, width = 0.50f, head = 0.80f, depth = 0.50f, proportion = -1f, bodyType = 2f),
        )
        val clamped = smallCfg.scales.clamped()
        assertEquals(0.85f, clamped.height, 0.001f)
        assertEquals(0.70f, clamped.width, 0.001f)
        assertEquals(0.80f, clamped.head, 0.001f)
        assertEquals(0.70f, clamped.depth, 0.001f)
        assertEquals(0.0f, clamped.proportion, 0.001f)
        assertEquals(1.0f, clamped.bodyType, 0.001f)

        val tallCfg = AvatarConfig(
            avatarType = AvatarType.R15,
            scales = AvatarScales(height = 1.05f, width = 1.00f, head = 1.00f, depth = 1.00f, proportion = 0.8f, bodyType = 0.9f),
        )
        val smallModel = RobloxRigBuilder.buildLookModel(smallCfg.toAvatarLook())
        val tallModel = RobloxRigBuilder.buildLookModel(tallCfg.toAvatarLook())
        assertAllVerticesFinite(smallModel.groups)
        assertAllVerticesFinite(tallModel.groups)
        assertTrue(tallModel.recommendedDistance >= smallModel.recommendedDistance)
    }

    @Test
    fun `6 - custom BrickColor and bodyColorsModel hex RGB are applied accurately`() {
        val dto = AvatarStateResponse(
            playerAvatarType = "R15",
            bodyColors = AvatarBodyColorsDto(headColorId = 24, torsoColorId = 23, leftArmColorId = 24, rightArmColorId = 24, leftLegColorId = 119, rightLegColorId = 119),
            bodyColorsModel = AvatarBodyColorsModelDto(
                headColor = "FF8800",
                torsoColor = "#112233",
                leftArmColor = "00AAFF",
                rightArmColor = "00FF88",
                leftLegColor = "333333",
                rightLegColor = "444444",
            ),
            scales = AvatarScalesDto(height = 1.02f, width = 0.95f, head = 1.0f, depth = 0.9f, proportion = 0.2f, bodyType = 0.3f),
        )
        val look = AvatarLook.fromDto(dto)
        val model = RobloxRigBuilder.buildLookModel(look)
        val head = model.groups.first { it.materialName == "head" }.material
        assertEquals(1.0f, head.diffuseR, 0.02f)
        assertTrue(head.diffuseG in 0.48f..0.58f)
        assertEquals(0.0f, head.diffuseB, 0.02f)
        assertEquals(0xFF112233.toInt(), look.bodyColorsRgb.torso)
    }

    @Test
    fun `7 - dynamic head asset type maps correctly and builds valid geometry`() {
        assertEquals(AvatarAssetSlot.DYNAMIC_HEAD, AvatarAssetSlot.fromAssetTypeId(79))
        val cfg = AvatarConfig(
            avatarType = AvatarType.R15,
            wearingAssets = listOf(asset(700, "Dynamic Smile Head", 79)),
        )
        val look = cfg.toAvatarLook()
        assertTrue(look.hasDynamicHead)
        val model = RobloxRigBuilder.buildLookModel(look)
        assertAllVerticesFinite(model.groups)
    }

    @Test
    fun `8 - adjusted accessories with meta offsets stay valid and finite`() {
        val adjustedHat = AvatarAssetItem(
            id = 900,
            name = "Adjusted Cap",
            assetTypeId = 8,
            assetTypeName = "Hat",
            isEquipped = true,
            meta = AvatarAccessoryMeta(
                order = 1,
                puffiness = 1.0f,
                position = Vec3Data(0.15f, 0.25f, -0.10f),
                rotation = Vec3Data(0f, 15f, 0f),
                scale = Vec3Data(1.1f, 1.1f, 1.1f),
            ),
        )
        val defaultHat = asset(901, "Default Cap", 8)
        val adjustedModel = RobloxRigBuilder.buildLookModel(AvatarConfig(wearingAssets = listOf(adjustedHat)).toAvatarLook())
        val defaultModel = RobloxRigBuilder.buildLookModel(AvatarConfig(wearingAssets = listOf(defaultHat)).toAvatarLook())
        assertAllVerticesFinite(adjustedModel.groups)
        assertAllVerticesFinite(defaultModel.groups)
        // Adjusted accessory vertices should differ from unadjusted hat vertices
        val adjVerts = adjustedModel.groups.filter { it.materialName.startsWith("hat_") }.flatMap { it.vertices.toList() }
        val defVerts = defaultModel.groups.filter { it.materialName.startsWith("hat_") }.flatMap { it.vertices.toList() }
        assertTrue(adjVerts.isNotEmpty() && adjVerts != defVerts)
    }

    @Test
    fun `9 - avatar with no accessories builds cleanly`() {
        val look = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6, wearingAssets = emptyList()))
        assertTrue(look.accessories.isEmpty())
        assertTrue(look.layeredClothing.isEmpty())
        val model = RobloxRigBuilder.buildLookModel(look)
        assertTrue(model.groups.isNotEmpty())
        assertAllVerticesFinite(model.groups)
    }

    @Test
    fun `10 - unavailable assets and malformed OBJ-MTL handled gracefully`() {
        val brokenAssets = listOf(
            AvatarAssetItem(id = 1, name = "Deleted Item", assetTypeId = 8, assetTypeName = "Hat", isUnavailable = true),
            AvatarAssetItem(id = 2, name = "Unknown Slot", assetTypeId = 9999, assetTypeName = "Mystery"),
        )
        val model = RobloxRigBuilder.buildLookModel(AvatarConfig(wearingAssets = brokenAssets).toAvatarLook())
        assertAllVerticesFinite(model.groups)

        // Empty / invalid OBJ returns null cleanly
        assertNull(ObjMeshParser.parseObj("", "", emptyMap()))
        assertNull(ObjMeshParser.parseObj("v 1 2\nf 99/1 100/1 101/1", "", emptyMap()))

        // Valid OBJ with MTL opacity (`Tr`), `map_d`, zero-length normal, NaN vertex, and camera yaw
        val mtl = """
            newmtl Glass
            Kd 0.5 0.7 1.0
            Tr 0.4
            map_Kd TexHash.png
            map_d AlphaMask.png
        """.trimIndent()
        val parsedMtl = ObjMeshParser.parseMtl(mtl)
        assertEquals(0.6f, parsedMtl["Glass"]!!.alpha, 0.01f)
        assertEquals("TexHash", parsedMtl["Glass"]!!.textureHash)
        assertEquals("AlphaMask", parsedMtl["Glass"]!!.alphaMaskHash)

        val obj = """
            v 0 0 0
            v 1 0 0
            v 0 2 0
            v NaN 1 0
            vn 0 0 0
            vt 0 0
            vt 1 0
            vt 0 1
            usemtl Glass
            f 1/1/1 2/2/1 3/3/1
        """.trimIndent()
        val parsedObj = ObjMeshParser.parseObj(
            objContent = obj,
            mtlContent = mtl,
            textureFiles = mapOf("texhash" to "/tmp/texhash.png"),
            cameraPosX = 0f,
            cameraPosZ = -10f,
            aabbCenterX = 0f,
            aabbCenterZ = 0f,
        )
        assertNotNull(parsedObj)
        assertTrue(parsedObj!!.isRealObjMesh)
        // Camera at -Z faces the model from behind +Z -> yaw ~180° (with 14° hero angle offset)
        assertEquals(180f, kotlin.math.abs(parsedObj.initialYawDegrees), 20f)
        assertAllVerticesFinite(parsedObj.groups)
    }

    private fun asset(id: Long, name: String, typeId: Int): AvatarAssetItem =
        AvatarAssetItem(id = id, name = name, assetTypeId = typeId, assetTypeName = "Type$typeId", isEquipped = true)

    private fun assertAllVerticesFinite(groups: List<com.example.avatar3d.MeshGroup>) {
        groups.forEach { g ->
            for (v in g.vertices) {
                assertTrue("Non-finite float in mesh group ${g.materialName}: $v", v.isFinite())
            }
        }
    }
}
