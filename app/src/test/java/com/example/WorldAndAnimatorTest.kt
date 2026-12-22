package com.example

import com.example.avatar3d.AnimationPriority
import com.example.avatar3d.AnimationState
import com.example.avatar3d.AvatarAnimator
import com.example.avatar3d.KeyframeSequenceParser
import com.example.avatar3d.RbxAssetUri
import com.example.avatar3d.RobloxAssetXmlParser
import com.example.avatar3d.RobloxFileMeshParser
import com.example.avatar3d.RobloxOfficialAnimations
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAccessoryMeta
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.Mat3Data
import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.RobloxGame
import com.example.data.model.Vec3Data
import com.example.world3d.RobloxPlaceParser
import com.example.world3d.RuBloxWorldEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WorldAndAnimatorTest {

    @Test
    fun `filemesh v4_00 parses bone-weighted accessory cleanly without flipping Z`() {
        val headerLine = "version 4.00\n".toByteArray(Charsets.US_ASCII)
        val numVerts = 3
        val numFaces = 1
        val numBones = 1
        val headerBytes = 24
        val vertStride = 40
        val boneWeightBytes = numVerts * 8
        val faceStride = 12
        val total = headerLine.size + headerBytes + numVerts * vertStride + boneWeightBytes + numFaces * faceStride
        val buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(headerLine)

        // FileMeshHeader v4 (24 bytes)
        buf.putShort(24)              // sizeof_MeshHeader
        buf.putShort(0)               // lodType
        buf.putInt(numVerts)          // numVerts
        buf.putInt(numFaces)          // numFaces
        buf.putShort(0)               // numLodOffsets
        buf.putShort(numBones.toShort()) // numBones
        buf.putInt(0)                 // sizeof_boneNamesBuffer
        buf.putShort(0)               // numSubsets
        buf.put(0.toByte())           // numHighQualityLODs
        buf.put(0.toByte())           // padding

        fun writeV4Vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            buf.putFloat(x); buf.putFloat(y); buf.putFloat(z)
            buf.putFloat(nx); buf.putFloat(ny); buf.putFloat(nz)
            buf.putFloat(u); buf.putFloat(v)
            buf.putInt(0) // tangent packed
            buf.putInt(-1) // rgba
        }

        writeV4Vert(-1f, 0f, 1.5f, 0f, 0f, 1f, 0f, 0f)
        writeV4Vert(1f, 0f, 1.5f, 0f, 0f, 1f, 1f, 0f)
        writeV4Vert(0f, 2f, -0.5f, 0f, 0f, 1f, 0.5f, 1f)

        // Bone weights (3 * 8B)
        repeat(boneWeightBytes) { buf.put(0) }

        // 1 triangle face
        buf.putInt(0); buf.putInt(1); buf.putInt(2)

        val bytes = buf.array()
        assertTrue(RobloxFileMeshParser.isRobloxFileMesh(bytes))
        val groups = RobloxFileMeshParser.parseToNormalizedGroups(bytes, materialName = "v4_hat", targetMaxDim = 2.0f)
        assertEquals(1, groups.size)
        val g = groups[0]
        assertEquals(3, g.vertexCount)
        // Vertex 0 originally had pz=1.5 (> cz=0.5), so normalized Z must remain positive (not inverted)
        assertTrue("Expected positive Z without coordinate flip, got ${g.vertices[2]}", g.vertices[2] > 0f)
        // Normal Z must stay +1.0
        assertEquals(1f, g.vertices[5], 0.001f)
    }

    @Test
    fun `xml parser extracts MeshPart TextureID, SurfaceAppearance ColorMap, Size, and AttachmentPoint rotation`() {
        val xml = """
            <roblox version="4">
              <Item class="Accessory">
                <Properties>
                  <CoordinateFrame name="AttachmentPoint">
                    <X>0.1</X><Y>0.2</Y><Z>-0.3</Z>
                    <R00>0</R00><R01>-1</R01><R02>0</R02>
                    <R10>1</R10><R11>0</R11><R12>0</R12>
                    <R20>0</R20><R21>0</R21><R22>1</R22>
                  </CoordinateFrame>
                </Properties>
                <Item class="MeshPart">
                  <Properties>
                    <string name="Name">Handle</string>
                    <Vector3 name="Size"><X>2.2</X><Y>1.4</Y><Z>1.8</Z></Vector3>
                    <Content name="MeshID"><url>rbxassetid://55667788</url></Content>
                    <Content name="TextureID"><url>rbxassetid://99887766</url></Content>
                  </Properties>
                  <Item class="Attachment">
                    <Properties><string name="Name">LeftCollarAttachment</string></Properties>
                  </Item>
                  <Item class="SurfaceAppearance">
                    <Properties>
                      <Content name="ColorMap"><url>rbxassetid://11223344</url></Content>
                    </Properties>
                  </Item>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val spec = RobloxAssetXmlParser.parseAccessorySpec(4321L, xml)
        assertEquals("LeftCollarAttachment", spec.attachmentName)
        assertEquals(55667788L, spec.meshId)
        assertEquals(99887766L, spec.textureId)
        val partSize = spec.partSize
        assertNotNull(partSize)
        assertEquals(2.2f, partSize!!.x, 0.001f)
        assertEquals(1.4f, partSize.y, 0.001f)
        val rot = spec.attachmentRot
        assertNotNull(rot)
        assertEquals(-1f, rot!!.r01, 0.001f)
        assertEquals(1f, rot.r10, 0.001f)

        // Verify R6 fallback routes LeftCollarAttachment cleanly onto Torso via Neck/Shoulder mount
        val collarItem = AvatarAssetItem(
            id = 4321L,
            name = "Cape",
            assetTypeId = 45,
            assetTypeName = "FrontAccessory",
            meta = AvatarAccessoryMeta(),
        )
        val rig = RobloxRigBuilder.buildR6Rig(
            look = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6, wearingAssets = listOf(collarItem))),
            visualAssets = AvatarVisualAssets(
                accessorySpecs = mapOf(
                    4321L to ParsedAccessorySpec(
                        assetId = 4321L,
                        attachmentName = "LeftCollarAttachment",
                        attachmentPos = Vec3Data(0f, 0f, 0f),
                        attachmentRot = Mat3Data(r00 = 0f, r01 = -1f, r10 = 1f, r11 = 0f),
                    )
                )
            ),
        )
        val acc = rig.accessories.first { it.assetId == 4321L }
        assertEquals("Torso", acc.parentPartName)
    }

    @Test
    fun `rbxassetid URI parser and XML KeyframeSequenceParser drive AvatarAnimator tracks`() {
        assertEquals("rbxassetid://507771019", RbxAssetUri.parse("507771019")?.canonicalUri)
        assertEquals("rbxassetid://507771019", RbxAssetUri.parse("https://assetdelivery.roblox.com/v1/asset/?id=507771019")?.canonicalUri)

        val wrapperXml = """
            <roblox version="4">
              <Item class="Animation">
                <Properties>
                  <Content name="AnimationId"><url>rbxassetid://507770239</url></Content>
                </Properties>
              </Item>
            </roblox>
        """.trimIndent()
        assertEquals("rbxassetid://507770239", KeyframeSequenceParser.extractTargetAnimationIdFromXml(wrapperXml)?.canonicalUri)

        val seqXml = """
            <roblox version="4">
              <Item class="KeyframeSequence">
                <Properties>
                  <string name="Name">CustomSalute</string>
                  <bool name="Loop">false</bool>
                  <token name="Priority">3</token>
                </Properties>
                <Item class="Keyframe">
                  <Properties><float name="Time">0.0</float></Properties>
                  <Item class="Pose">
                    <Properties>
                      <string name="Name">UpperTorso</string>
                      <float name="Weight">1</float>
                      <CoordinateFrame name="CFrame">
                        <X>0</X><Y>0</Y><Z>0</Z>
                        <R00>1</R00><R01>0</R01><R02>0</R02>
                        <R10>0</R10><R11>1</R11><R12>0</R12>
                        <R20>0</R20><R21>0</R21><R22>1</R22>
                      </CoordinateFrame>
                    </Properties>
                    <Item class="Pose">
                      <Properties>
                        <string name="Name">RightUpperArm</string>
                        <float name="Weight">1</float>
                        <CoordinateFrame name="CFrame">
                          <X>0</X><Y>0.1</Y><Z>0</Z>
                          <R00>1</R00><R01>0</R01><R02>0</R02>
                          <R10>0</R10><R11>0</R11><R12>-1</R12>
                          <R20>0</R20><R21>1</R21><R22>0</R22>
                        </CoordinateFrame>
                      </Properties>
                    </Item>
                  </Item>
                </Item>
                <Item class="Keyframe">
                  <Properties><float name="Time">0.8</float></Properties>
                  <Item class="Pose">
                    <Properties>
                      <string name="Name">RightUpperArm</string>
                      <float name="Weight">1</float>
                      <CoordinateFrame name="CFrame">
                        <X>0</X><Y>0.2</Y><Z>0</Z>
                        <R00>1</R00><R01>0</R01><R02>0</R02>
                        <R10>0</R10><R11>1</R11><R12>0</R12>
                        <R20>0</R20><R21>0</R21><R22>1</R22>
                      </CoordinateFrame>
                    </Properties>
                  </Item>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val seq = KeyframeSequenceParser.parseKeyframeSequenceXml(seqXml, rbxAssetId = "rbxassetid://999888777")
        assertNotNull(seq)
        assertEquals(AvatarType.R15, seq!!.rigType)
        assertEquals(AnimationPriority.ACTION, seq.priority)
        assertEquals(2, seq.keyframes.size)
        assertNotNull(seq.keyframes[0].poses["RightShoulder"])

        val animator = AvatarAnimator(rigType = AvatarType.R15)
        animator.playActionSequence(seq, fadeTimeSeconds = 0.05f)
        val snap = animator.update(0.10f)
        assertTrue(snap.isActionPlaying)
        assertEquals("rbxassetid://999888777", snap.activeRbxAssetId)
        assertEquals(AnimationPriority.ACTION, snap.activePriority)

        // Built-in official preset resolution
        val builtInDance = RobloxOfficialAnimations.resolveBuiltInByUri(RobloxOfficialAnimations.R15_DANCE_ID, AvatarType.R15)
        assertNotNull(builtInDance)
        assertTrue(builtInDance!!.looped)
    }

    @Test
    fun `RuBlox place parser and 3D world physics engine handle movement, jump, and void respawn`() {
        val samplePlaceXml = """
            <roblox version="4">
              <Item class="Workspace">
                <Item class="SpawnLocation">
                  <Properties>
                    <string name="Name">MainSpawn</string>
                    <CoordinateFrame name="CFrame"><X>0</X><Y>2</Y><Z>0</Z></CoordinateFrame>
                    <Vector3 name="Size"><X>10</X><Y>1</Y><Z>10</Z></Vector3>
                  </Properties>
                </Item>
                <Item class="Part">
                  <Properties>
                    <string name="Name">Baseplate</string>
                    <CoordinateFrame name="CFrame"><X>0</X><Y>-1</Y><Z>0</Z></CoordinateFrame>
                    <Vector3 name="Size"><X>120</X><Y>2</Y><Z>120</Z></Vector3>
                    <int name="BrickColor">194</int>
                  </Properties>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val parsed = RobloxPlaceParser.parseRbxlx("Test World", 1818L, samplePlaceXml)
        assertNotNull(parsed)
        assertTrue(parsed!!.loadedFromPlaceXml)
        assertEquals(2, parsed.parts.size)
        assertEquals(0f, parsed.spawnX, 0.01f)
        assertEquals(2.75f, parsed.spawnY, 0.01f)

        val themed = RobloxPlaceParser.generateThemedScene(
            RobloxGame(
                universeId = 100L,
                rootPlaceId = 1818L,
                name = "Super Obby",
                description = "",
                creatorName = "Builder",
                creatorId = 1L,
                creatorType = "User",
                creatorVerified = false,
                playing = 50L,
                visits = 1000L,
                favorites = 10L,
                genre = "Obby",
                iconUrl = null,
                thumbnailUrl = null,
            )
        )
        assertTrue(themed.parts.size >= 15)

        val engine = RuBloxWorldEngine(themed, initialRigType = AvatarType.R15)
        // Walk forward past SpawnLocation onto Baseplate -> avatar advances along -Z and settles in grounded RUN
        var snap = engine.step(0.03f, 0f, 1f, 0f, false)
        repeat(24) {
            snap = engine.step(0.03f, 0f, 1f, 0f, false)
        }
        assertTrue("Avatar should advance along -Z, got z=${snap.avatarZ}", snap.avatarZ < -5.0f)
        assertTrue("Avatar should be grounded on Baseplate, got feetY=${snap.feetY}", snap.isGrounded)
        assertEquals(AnimationState.RUN, snap.activeState)
        assertEquals(RobloxOfficialAnimations.R15_RUN_ID, snap.activeRbxAssetId)

        // Trigger jump -> leaves ground and enters JUMP animation
        snap = engine.step(0.03f, 0f, 0f, 0f, true)
        assertTrue(!snap.isGrounded)
        assertEquals(AnimationState.JUMP, snap.activeState)
        assertEquals(RobloxOfficialAnimations.R15_JUMP_ID, snap.activeRbxAssetId)

        // Respawn returns avatar cleanly back to SpawnLocation
        engine.respawn()
        snap = engine.step(0.02f, 0f, 0f, 0f, false)
        assertEquals(themed.spawnX, snap.avatarX, 0.01f)
        assertEquals(themed.spawnZ, snap.avatarZ, 0.01f)
    }
}
